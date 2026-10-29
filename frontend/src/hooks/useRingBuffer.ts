import { useRef, useCallback } from 'react'
import { NUM_FRAMES_IN, type FrameSample } from '../types/landmarks'

// EARS[FR-A02] — Ring buffer giữ landmark frames gần nhất để nuôi cửa sổ suy luận.
// Dùng FrameSample từ @shared/landmarks (hợp đồng thật, FR-008-P07) —
// timestampSec tính bằng giây, tương đối so với khung đầu tiên của lần ghi.

/** Cửa sổ mục tiêu theo thời gian: 2 giây, khớp ý đồ ban đầu của chế độ Dịch. */
const RING_DURATION_SEC = 2

/**
 * Sàn cứng: buffer KHÔNG BAO GIỜ được tụt dưới số khung một lần suy luận cần.
 *
 * Vì sao cần sàn này: cắt thuần theo thời gian chỉ đủ 60 khung khi webcam
 * chạy đúng 30fps. fps thật đo từ 6 clip mẫu trong repo là 10,5 · 15,2 ·
 * 16,3 · 17,2 · 26,2 · 26,6 — KHÔNG clip nào đạt 30. Ở 26,6fps hai giây chỉ
 * được ~53 khung; ở 10,5fps chỉ được ~21.
 *
 * useSlidingWindow chỉ gọi onWindow khi buffer có đủ NUM_FRAMES_IN khung, nên
 * thiếu sàn này thì suy luận IM LẶNG không bao giờ chạy: không lỗi, không cảnh
 * báo, chỉ là không có dự đoán nào. Xem tests/ringBufferDuNguon.test.ts.
 *
 * Giữ 60 khung ở fps thấp nghĩa là cửa sổ trải dài hơn 2 giây. Chấp nhận
 * được: model nhận cả tensor `timestamps` nên biết khoảng cách thật giữa các
 * khung, không giả định fps cố định.
 */
const MIN_FRAMES = NUM_FRAMES_IN

/** Trần để buffer không phình vô hạn khi quay lâu ở fps thấp. */
const MAX_FRAMES = NUM_FRAMES_IN * 4

interface UseRingBufferReturn {
  /** Thêm một frame mới. Tự xóa frame cũ, nhưng luôn giữ ít nhất MIN_FRAMES. */
  push: (frame: FrameSample) => void
  /** Trả về slice của buffer hiện tại (copy) */
  getFrames: () => FrameSample[]
  /** Xóa toàn bộ buffer */
  clear: () => void
}

/**
 * Ring buffer cắt theo thời gian, có sàn theo số khung.
 * Không gây re-render — dùng ref.
 */
export function useRingBuffer(): UseRingBufferReturn {
  const bufferRef = useRef<FrameSample[]>([])

  const push = useCallback((frame: FrameSample) => {
    const buf = bufferRef.current
    buf.push(frame)

    // Cắt khung cũ hơn RING_DURATION_SEC, nhưng dừng lại khi chạm sàn.
    const cutoff = frame.timestampSec - RING_DURATION_SEC
    let boCat = 0
    while (
      boCat < buf.length &&
      buf[boCat].timestampSec < cutoff &&
      buf.length - boCat > MIN_FRAMES
    ) {
      boCat++
    }
    if (boCat > 0) buf.splice(0, boCat)

    // Trần cứng: ở fps rất thấp, sàn MIN_FRAMES có thể giữ khung rất cũ.
    if (buf.length > MAX_FRAMES) {
      buf.splice(0, buf.length - MAX_FRAMES)
    }
  }, [])

  const getFrames = useCallback((): FrameSample[] => {
    return [...bufferRef.current]
  }, [])

  const clear = useCallback(() => {
    bufferRef.current = []
  }, [])

  return { push, getFrames, clear }
}
