import { useEffect, useRef, useState } from 'react'
import { useParams } from 'react-router-dom'
import { AppShell } from '../components/layout/AppShell'
import { Button } from '../components/ui/Button'
import { Badge } from '../components/ui/Badge'
import { Spinner } from '../components/ui/Spinner'
import { getSignDetail, type SignDetail, type Verdict } from '../services/learningService'
import { getActiveModelUrl } from '../services/modelService'
import { usePracticeScorer, type PracticeResult } from '../hooks/usePracticeScorer'
import './PracticePage.css'

// EARS[FR-008-10..17, FR-008-23..27] — Màn luyện tập: đếm ngược → ghi → chấm
// điểm client-side → gửi backend. Toàn bộ máy trạng thái nằm ở
// usePracticeScorer; trang này chỉ hiển thị theo `phase`/`result` của hook.

export default function PracticePage() {
  const { code } = useParams<{ code: string }>()

  const [sign, setSign] = useState<SignDetail | null>(null)
  const [signLoading, setSignLoading] = useState(true)
  const [signError, setSignError] = useState<string | null>(null)

  // FR-008-23/24: URL model lấy từ registry, không phải hằng số cứng. Lỗi/chưa
  // có bản active thì vô hiệu nút luyện — không bao giờ rơi về model cứng.
  const [modelUrl, setModelUrl] = useState<string | null>(null)
  const [modelError, setModelError] = useState<string | null>(null)

  useEffect(() => {
    if (!code) return
    let huy = false
    setSignLoading(true)
    setSignError(null)
    getSignDetail(code)
      .then((detail) => {
        if (!huy) setSign(detail)
      })
      .catch(() => {
        if (!huy) setSignError('Không tìm thấy ký hiệu')
      })
      .finally(() => {
        if (!huy) setSignLoading(false)
      })
    return () => {
      huy = true
    }
  }, [code])

  useEffect(() => {
    let huy = false
    getActiveModelUrl()
      .then((url) => {
        if (!huy) setModelUrl(url)
      })
      .catch(() => {
        if (!huy) setModelError('Chưa có model khả dụng')
      })
    return () => {
      huy = true
    }
  }, [])

  if (signLoading) {
    return (
      <AppShell>
        <div style={{ display: 'flex', justifyContent: 'center', padding: '80px 16px' }}>
          <Spinner />
        </div>
      </AppShell>
    )
  }

  if (signError || !sign) {
    return (
      <AppShell>
        <div style={{ padding: '24px', textAlign: 'center', color: '#888' }}>
          Không tìm thấy ký hiệu
        </div>
      </AppShell>
    )
  }

  return <PracticeSession sign={sign} modelUrl={modelUrl} modelError={modelError} />
}

function verdictText(v: Verdict): string {
  switch (v) {
    case 'PASS':
      return '✓ Đạt'
    case 'NEAR':
      return '~ Gần đúng'
    case 'FAIL':
      return '✗ Chưa đúng'
    default:
      return v
  }
}

function badgeVariant(v: Verdict): 'success' | 'warning' | 'error' {
  if (v === 'PASS') return 'success'
  if (v === 'NEAR') return 'warning'
  return 'error'
}

function PracticeSession({
  sign,
  modelUrl,
  modelError,
}: {
  sign: SignDetail
  modelUrl: string | null
  modelError: string | null
}) {
  const videoRef = useRef<HTMLVideoElement>(null)
  const scorer = usePracticeScorer({
    videoRef,
    signCode: sign.code,
    labelIndex: sign.labelIndex,
    modelUrl,
  })

  // FR-008-24: model lỗi/chưa có PHẢI vô hiệu nút, bất kể camera đã sẵn sàng
  // hay chưa — kiểm tra riêng ở đây, không chỉ dựa vào scorer.canStart.
  const nutBiVoHieu = Boolean(modelError) || !scorer.canStart

  const nhanNut =
    scorer.phase === 'scoring' ? 'Đang chấm điểm…' : 'Bắt đầu luyện'

  return (
    <AppShell>
      <div className="practice-page">
        <h1 className="practice-title">Luyện tập: {sign.displayNameVi}</h1>

        {/* FR-008-17 — hiển thị thường trực, SRS §L-7 */}
        <div className="practice-disclaimer">
          Ứng dụng dạy ký hiệu ở dạng từ điển. Để giao tiếp tự nhiên, hãy học
          thêm trực tiếp từ người khiếm thính hoặc giáo viên VSL.
        </div>

        <div className="practice-privacy">
          🔒&nbsp;<strong>Video không rời khỏi máy bạn.</strong>&nbsp;Điểm số
          được tính ngay trên trình duyệt, chỉ điểm số được gửi lên máy chủ.
        </div>

        <div className="practice-camera">
          {/* Video PHẢI luôn có mặt trong cây DOM để usePracticeScorer bám
              được ref ngay từ lần mount đầu tiên — không ẩn sau điều kiện. */}
          <video ref={videoRef} muted playsInline className="practice-video" />

          {scorer.phase === 'countdown' && scorer.countdown !== null && (
            <div className="practice-countdown">{scorer.countdown}</div>
          )}

          {scorer.phase === 'recording' && (
            <div className="practice-recording-badge">
              <span className="practice-recording-dot" />
              Đang ghi…
            </div>
          )}

          {scorer.phase === 'init' && !scorer.cameraError && (
            <div className="practice-camera-overlay">
              <Spinner size={28} color="#fff" />
              <span>Đang chuẩn bị camera…</span>
            </div>
          )}
        </div>

        {scorer.cameraError && (
          <div className="practice-error" role="alert">
            {scorer.cameraError}
          </div>
        )}

        {modelError && (
          <div className="practice-error" role="alert">
            {modelError}
          </div>
        )}

        <div className="practice-actions">
          <Button
            variant="primary"
            size="lg"
            disabled={nutBiVoHieu}
            onClick={scorer.start}
          >
            {nhanNut}
          </Button>
        </div>

        {scorer.phase === 'result' && scorer.result && (
          <ResultPanel result={scorer.result} onRetry={scorer.reset} />
        )}
      </div>
    </AppShell>
  )
}

function ResultPanel({
  result,
  onRetry,
}: {
  result: PracticeResult
  onRetry: () => void
}) {
  // FR-008-15 / AC-06: top-1 là 'idle' — điểm vô nghĩa, không gửi lượt này.
  if (result.khongPhatHien) {
    return (
      <div className="practice-result practice-result--warn">
        <p>
          Chưa phát hiện được ký hiệu nào. Hãy thử lại, thực hiện ký hiệu rõ
          ràng hơn trước camera.
        </p>
        <Button variant="secondary" onClick={onRetry}>
          Luyện lại
        </Button>
      </div>
    )
  }

  // FR-008-26 / AC-12: không khung nào thấy tay suốt lượt ghi.
  if (result.khongThayTay) {
    return (
      <div className="practice-result practice-result--warn">
        <p>
          Không thấy tay trong khung hình. Hãy đảm bảo tay của bạn nằm trong
          khung hình rồi thử lại.
        </p>
        <Button variant="secondary" onClick={onRetry}>
          Luyện lại
        </Button>
      </div>
    )
  }

  return (
    <div className="practice-result">
      <div className="practice-score">{result.score}</div>
      <Badge variant={badgeVariant(result.verdict)}>
        {verdictText(result.verdict)}
      </Badge>

      {/* FR-008-27: POST lỗi vẫn hiện điểm, chỉ báo thêm dòng này. */}
      {result.saveError && (
        <p className="practice-save-error" role="alert">
          {result.saveError}
        </p>
      )}

      <Button variant="secondary" onClick={onRetry}>
        Luyện lại
      </Button>
    </div>
  )
}
