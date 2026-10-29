import { useCallback, useEffect, useRef, useState, type RefObject } from 'react'
import { FilesetResolver, HandLandmarker, PoseLandmarker } from '@mediapipe/tasks-vision'
import {
  createLandmarkers,
  createLandmarkStream,
  startWebcam,
  stopWebcam,
  type FrameSample,
  type LandmarkStream,
} from '@shared/landmarks'
import { useVslWorker } from './useVslWorker'
import { NUM_FRAMES_IN } from '../types/landmarks'
import { postAttempt, type Verdict } from '../services/learningService'

// EARS[FR-008-10..17, FR-008-25..27] — Máy trạng thái màn luyện tập: đếm ngược
// 3s → ghi → chấm điểm một lần → gửi backend (không chặn hiển thị điểm).
//
// Toàn bộ logic CHẤM ĐIỂM và PHÁT HIỆN TAY tách thành hàm THUẦN (chamDiem,
// coThayTay) để test được mà không cần webcam thật — xem usePracticeScorer.test.ts.

const COUNTDOWN_SEC = 3

/**
 * Thời lượng ghi DANH NGHĨA (FR-008-11) — chỉ báo đang ghi hiện trong khoảng
 * này ở fps bình thường.
 *
 * KHÔNG phải mốc cắt cứng: xem `duKhung` bên dưới — cùng lý do
 * `useRingBuffer.ts` có sàn cứng theo số khung thay vì chỉ theo thời gian.
 */
const RECORD_MS = 3000

/**
 * Trần thời gian ghi tuyệt đối, phòng khi camera/fps quá tệ để không bao giờ
 * chạm NUM_FRAMES_IN — tránh treo màn ghi vô thời hạn.
 *
 * fps thật đo từ 6 clip mẫu trong repo: 10,5 · 15,2 · 16,3 · 17,2 · 26,2 ·
 * 26,6 (không clip nào đạt 30, xem useRingBuffer.ts). Ở 10,5fps cần ~5,7s để
 * có đủ 60 khung; 8000ms chừa dư cho fps còn thấp hơn quan sát được.
 */
const MAX_RECORD_MS = 8000

const PASS_THRESHOLD = 70
const NEAR_THRESHOLD = 40

// ---------------------------------------------------------------------------
// Hàm thuần — không đụng React, không đụng webcam
// ---------------------------------------------------------------------------

export interface ChamDiemResult {
  /** 0..100, đã làm tròn. */
  score: number
  verdict: Verdict
  /** true khi nhãn top-1 là 'idle' — điểm số vô nghĩa, KHÔNG gửi lượt này (FR-008-15). */
  khongPhatHien: boolean
}

/**
 * Chấm điểm một lượt luyện từ vector xác suất ĐÃ softmax của worker.
 *
 * QUAN TRỌNG: `probs` đã được `vslWorker` áp softmax đúng một lần (FR-008-12).
 * Hàm này chỉ đọc `probs[labelIndex]` — KHÔNG áp softmax lần nữa, KHÔNG dùng
 * `confidence` (xác suất của nhãn top-1, khác hẳn nhãn đang luyện).
 */
export function chamDiem(
  probs: Float32Array,
  labelIndex: number,
  topLabel: string,
): ChamDiemResult {
  const raw = probs[labelIndex] ?? 0
  // Epsilon nhỏ bù sai số làm tròn float32: probs đến từ Float32Array (output
  // thật của worker), nên một giá trị "toán học" đúng 0.825 có thể lưu thành
  // 0.824999988... — Math.round thường sẽ cho 82 thay vì 83 như ý đồ làm
  // tròn nửa-lên-trên. 1e-4 đủ lớn để bù sai số lượng tử hoá float32 (~1e-6
  // sau khi nhân 100) nhưng nhỏ hơn 0.5 rất nhiều nên không lật kết quả của
  // bất kỳ trường hợp không nằm sát ranh giới nào.
  const score = Math.round(raw * 100 + 1e-4)
  const verdict: Verdict =
    score >= PASS_THRESHOLD ? 'PASS' : score >= NEAR_THRESHOLD ? 'NEAR' : 'FAIL'
  return { score, verdict, khongPhatHien: topLabel === 'idle' }
}

/** true nếu có ÍT NHẤT MỘT khung thấy tay trái hoặc tay phải (FR-008-26). */
export function coThayTay(frames: FrameSample[]): boolean {
  return frames.some((f) => f.mask[1] === 1 || f.mask[2] === 1)
}

// ---------------------------------------------------------------------------
// Hook — máy trạng thái + tác dụng phụ (webcam, worker, backend)
// ---------------------------------------------------------------------------

export type PracticePhase =
  | 'init' // đang xin quyền webcam + tải MediaPipe + nạp model
  | 'camera-error' // từ chối quyền / lỗi webcam — KHÔNG bao giờ vào countdown
  | 'ready' // camera + model sẵn sàng, chờ bấm "Bắt đầu luyện"
  | 'countdown'
  | 'recording'
  | 'scoring'
  | 'result'

export interface PracticeResult {
  score: number
  verdict: Verdict
  /** Top-1 là 'idle' → hiện "Chưa phát hiện được ký hiệu nào" (FR-008-15, AC-06). */
  khongPhatHien: boolean
  /** Không khung nào thấy tay suốt 3s ghi → hiện "Không thấy tay..." (FR-008-26, AC-12). */
  khongThayTay: boolean
  /** Non-null khi postAttempt thất bại — vẫn hiện điểm, chỉ báo thêm dòng này (FR-008-27). */
  saveError: string | null
}

export interface UsePracticeScorerOptions {
  videoRef: RefObject<HTMLVideoElement>
  signCode: string
  labelIndex: number
  /** URL model ONNX đang active, lấy qua modelService.getActiveModelUrl(). null = chưa có/lỗi. */
  modelUrl: string | null
}

export interface UsePracticeScorerReturn {
  phase: PracticePhase
  /** 3, 2, 1 trong lúc đếm ngược; null ngoài giai đoạn đó. */
  countdown: number | null
  result: PracticeResult | null
  /** Hướng dẫn bật lại quyền camera (FR-008-25); null khi không có lỗi. */
  cameraError: string | null
  /** true khi camera + model đều sẵn sàng — điều kiện để bấm "Bắt đầu luyện". */
  canStart: boolean
  start: () => void
  /** Về lại 'ready' để luyện lượt tiếp theo, không khởi động lại webcam. */
  reset: () => void
}

export function usePracticeScorer({
  videoRef,
  signCode,
  labelIndex,
  modelUrl,
}: UsePracticeScorerOptions): UsePracticeScorerReturn {
  const { status: workerStatus, probs, topLabel, confidence, infer, loadModel } = useVslWorker()

  const [phase, setPhase] = useState<PracticePhase>('init')
  const [countdown, setCountdown] = useState<number | null>(null)
  const [result, setResult] = useState<PracticeResult | null>(null)
  const [cameraError, setCameraError] = useState<string | null>(null)
  const [cameraReady, setCameraReady] = useState(false)

  const streamRef = useRef<LandmarkStream | null>(null)
  const framesRef = useRef<FrameSample[]>([])
  const recordingActiveRef = useRef(false)
  // true chỉ trong khoảng từ lúc gọi infer() tới lúc đã tiêu thụ RESULT tương
  // ứng. Bảo vệ chống việc luyện LẦN THỨ HAI trở đi: hiệu ứng chấm điểm phụ
  // thuộc `[phase, probs, ...]`, nên riêng `phase` đổi sang 'scoring' cũng đủ
  // khiến effect chạy lại — nếu không có cờ này, nó sẽ chấm bằng `probs` CŨ
  // của lượt trước (worker chưa kịp trả RESULT mới), có thể gửi nhầm một
  // postAttempt với dữ liệu sai trước khi kết quả thật tới.
  const dangChoKetQuaRef = useRef(false)

  // ---- Khởi tạo webcam + MediaPipe một lần khi trang mở (FR-008-25) --------
  useEffect(() => {
    let cancelled = false
    const video = videoRef.current
    if (!video) return

    void (async () => {
      try {
        await startWebcam(video)
        const landmarkers = await createLandmarkers({ FilesetResolver, HandLandmarker, PoseLandmarker })
        if (cancelled) return

        const stream = createLandmarkStream({
          video,
          handLandmarker: landmarkers.handLandmarker,
          poseLandmarker: landmarkers.poseLandmarker,
          onFrame: (sample) => {
            if (recordingActiveRef.current) {
              framesRef.current.push(sample)
            }
          },
        })
        streamRef.current = stream
        stream.start()
        setCameraReady(true)
      } catch (err) {
        if (!cancelled) setCameraError(mapCameraError(err))
      }
    })()

    return () => {
      cancelled = true
      streamRef.current?.stop()
      streamRef.current = null
      stopWebcam(video)
    }
    // Chỉ chạy một lần khi mount — videoRef là ref ổn định, không cần trong deps.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // ---- Nạp model vào worker ngay khi có URL hợp lệ -------------------------
  useEffect(() => {
    if (modelUrl && workerStatus === 'idle') {
      loadModel(modelUrl)
    }
  }, [modelUrl, workerStatus, loadModel])

  // ---- Camera + model sẵn sàng → chuyển sang 'ready' -----------------------
  useEffect(() => {
    if (phase === 'init' && cameraReady && workerStatus === 'ready') {
      setPhase('ready')
    }
  }, [phase, cameraReady, workerStatus])

  useEffect(() => {
    if (cameraError) setPhase('camera-error')
  }, [cameraError])

  // ---- Đếm ngược 3 giây (FR-008-10) -----------------------------------------
  useEffect(() => {
    if (phase !== 'countdown') return
    setCountdown(COUNTDOWN_SEC)
    let remaining = COUNTDOWN_SEC
    const id = setInterval(() => {
      remaining -= 1
      if (remaining <= 0) {
        clearInterval(id)
        setCountdown(null)
        framesRef.current = []
        recordingActiveRef.current = true
        setPhase('recording')
      } else {
        setCountdown(remaining)
      }
    }, 1000)
    return () => clearInterval(id)
  }, [phase])

  // ---- Ghi ~3 giây, có sàn cứng NUM_FRAMES_IN khung (FR-008-11) ------------
  //
  // Không dừng ghi bằng MỘT setTimeout cố định: ở fps thật thấp (xem
  // MAX_RECORD_MS ở trên), 3000ms có thể chỉ cho ~31 khung — dưới
  // NUM_FRAMES_IN. worker có pad (lặp khung đầu) nên không văng lỗi, nhưng
  // lặp gần nửa cửa sổ bằng một khung đứng yên sẽ làm sai lệch suy luận. Poll
  // mỗi 100ms, dừng khi ĐỦ CẢ HAI: đã qua RECORD_MS và đã có đủ
  // NUM_FRAMES_IN khung thật — hoặc chạm trần MAX_RECORD_MS.
  useEffect(() => {
    if (phase !== 'recording') return
    const startedAt = Date.now()

    const finishRecording = () => {
      recordingActiveRef.current = false
      const frames = framesRef.current

      if (!coThayTay(frames)) {
        setResult({
          score: 0,
          verdict: 'FAIL',
          khongPhatHien: false,
          khongThayTay: true,
          saveError: null,
        })
        setPhase('result')
        return
      }

      const windowFrames = frames.slice(-NUM_FRAMES_IN)
      dangChoKetQuaRef.current = true
      infer(windowFrames)
      setPhase('scoring')
    }

    const id = setInterval(() => {
      const elapsedMs = Date.now() - startedAt
      const duKhung = framesRef.current.length >= NUM_FRAMES_IN
      if ((elapsedMs >= RECORD_MS && duKhung) || elapsedMs >= MAX_RECORD_MS) {
        clearInterval(id)
        finishRecording()
      }
    }, 100)
    return () => clearInterval(id)
  }, [phase, infer])

  // ---- Nhận kết quả suy luận → chấm điểm một lần (FR-008-12..15) -----------
  useEffect(() => {
    if (phase !== 'scoring' || !probs || !dangChoKetQuaRef.current) return
    dangChoKetQuaRef.current = false

    const scored = chamDiem(probs, labelIndex, topLabel)
    setResult({ ...scored, khongThayTay: false, saveError: null })
    setPhase('result')

    // FR-008-15 / AC-06: top-1 idle → không ghi lượt này về backend.
    if (scored.khongPhatHien) return

    // FR-008-27: POST lỗi vẫn giữ nguyên điểm đã hiện, chỉ báo thêm.
    postAttempt({
      signCode,
      score: scored.score,
      predictedLabel: topLabel,
      confidence,
    }).catch(() => {
      setResult((prev) => (prev ? { ...prev, saveError: 'Chưa lưu được tiến độ' } : prev))
    })
  }, [phase, probs, topLabel, confidence, labelIndex, signCode])

  const start = useCallback(() => {
    if (phase !== 'ready') return
    setResult(null)
    setPhase('countdown')
  }, [phase])

  const reset = useCallback(() => {
    setResult(null)
    setCountdown(null)
    if (cameraReady && workerStatus === 'ready') setPhase('ready')
  }, [cameraReady, workerStatus])

  return {
    phase,
    countdown,
    result,
    cameraError,
    canStart: phase === 'ready',
    start,
    reset,
  }
}

/** Thông báo hướng dẫn bật lại quyền camera — không bao giờ để countdown treo (FR-008-25). */
function mapCameraError(err: unknown): string {
  if (err instanceof DOMException && err.name === 'NotAllowedError') {
    return 'Bạn đã từ chối quyền camera. Hãy vào cài đặt trình duyệt, bật lại quyền camera cho trang này rồi tải lại trang.'
  }
  const detail = err instanceof Error ? err.message : String(err)
  return `Không mở được camera: ${detail}. Hãy kiểm tra quyền camera trong cài đặt trình duyệt rồi tải lại trang.`
}
