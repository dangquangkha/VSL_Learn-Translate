import { useRef, useCallback } from 'react'
import type { FrameSample } from '../types/landmarks'

// EARS[FR-A02] — Ring buffer 2 giây giữ landmark frames gần nhất
// Dùng FrameSample từ @shared/landmarks (hợp đồng thật, FR-008-P07) —
// timestampSec tính bằng giây, tương đối so với khung đầu tiên của lần ghi.

const RING_DURATION_SEC = 2

interface UseRingBufferReturn {
  /** Thêm một frame mới. Tự xóa frame cũ hơn RING_DURATION_SEC. */
  push: (frame: FrameSample) => void
  /** Trả về slice của buffer hiện tại (copy) */
  getFrames: () => FrameSample[]
  /** Xóa toàn bộ buffer */
  clear: () => void
}

/**
 * Ring buffer based on timestamp.
 * Giữ tất cả frames trong RING_DURATION_SEC gần nhất.
 * Không gây re-render — dùng ref.
 */
export function useRingBuffer(): UseRingBufferReturn {
  const bufferRef = useRef<FrameSample[]>([])

  const push = useCallback((frame: FrameSample) => {
    const buf = bufferRef.current
    buf.push(frame)

    // Prune frames older than RING_DURATION_SEC
    const cutoff = frame.timestampSec - RING_DURATION_SEC
    let i = 0
    while (i < buf.length && buf[i].timestampSec < cutoff) i++
    if (i > 0) buf.splice(0, i)
  }, [])

  const getFrames = useCallback((): FrameSample[] => {
    return [...bufferRef.current]
  }, [])

  const clear = useCallback(() => {
    bufferRef.current = []
  }, [])

  return { push, getFrames, clear }
}
