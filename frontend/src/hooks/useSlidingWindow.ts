import { useRef, useCallback } from 'react'
import { NUM_FRAMES_IN, type FrameSample } from '../types/landmarks'

// EARS[FR-A02] — Sliding window: mỗi 6 frame mới, cắt 60 frame gần nhất gửi infer
// WINDOW_SIZE khớp NUM_FRAMES_IN của hợp đồng ONNX (FR-008-P07) — chốt ở
// frontend/tests/onnxContract.test.ts (AC-18).

const STEP_SIZE = 6        // cứ mỗi 6 frame thì slide
/** Suy ra từ hợp đồng ONNX, không viết lại số — xem types/landmarks.ts. */
export const WINDOW_SIZE = NUM_FRAMES_IN

interface UseSlidingWindowOptions {
  /** Callback được gọi mỗi khi đủ STEP_SIZE frame mới, nhận WINDOW_SIZE frames để infer */
  onWindow: (frames: FrameSample[]) => void
}

interface UseSlidingWindowReturn {
  /** Thêm frame mới. Khi đủ STEP_SIZE, gọi onWindow tự động. */
  addFrame: (frame: FrameSample, allFrames: FrameSample[]) => void
  /** Reset counter */
  reset: () => void
}

/** true nếu khung thấy tay trái hoặc tay phải (mask[1] hoặc mask[2]). */
function handSeen(frame: FrameSample): boolean {
  return frame.mask[1] === 1 || frame.mask[2] === 1
}

export function useSlidingWindow({ onWindow }: UseSlidingWindowOptions): UseSlidingWindowReturn {
  const countRef = useRef(0)

  const addFrame = useCallback(
    (frame: FrameSample, allFrames: FrameSample[]) => {
      // Chỉ slide khi thấy tay (tránh gửi toàn bộ idle frames)
      if (!handSeen(frame)) {
        countRef.current = 0
        return
      }

      countRef.current += 1
      if (countRef.current >= STEP_SIZE) {
        countRef.current = 0
        // Lấy WINDOW_SIZE frame gần nhất từ ring buffer
        const window = allFrames.slice(-WINDOW_SIZE)
        if (window.length >= WINDOW_SIZE) {
          onWindow(window)
        }
      }
    },
    [onWindow],
  )

  const reset = useCallback(() => {
    countRef.current = 0
  }, [])

  return { addFrame, reset }
}
