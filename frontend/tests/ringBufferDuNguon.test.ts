import { describe, it, expect } from 'vitest'
import { renderHook, act } from '@testing-library/react'
import { useRingBuffer } from '../src/hooks/useRingBuffer'
import { WINDOW_SIZE } from '../src/hooks/useSlidingWindow'
import type { FrameSample } from '../src/types/landmarks'

/**
 * Ring buffer phải luôn nuôi đủ một cửa sổ suy luận.
 *
 * useSlidingWindow chỉ gọi onWindow khi `allFrames.length >= WINDOW_SIZE`.
 * Nếu ring buffer cắt theo THỜI GIAN mà webcam chạy dưới 30fps thì nó không
 * bao giờ giữ nổi WINDOW_SIZE khung, và suy luận IM LẶNG không bao giờ chạy —
 * không lỗi, không cảnh báo, chỉ là không có dự đoán nào.
 *
 * fps thật đo từ 6 clip mẫu trong repo: 10,5 · 15,2 · 16,3 · 17,2 · 26,2 ·
 * 26,6. KHÔNG clip nào đạt 30fps. Ở 26,6fps thì 2 giây chỉ được ~53 khung,
 * ở 10,5fps chỉ được ~21. Cả hai đều dưới 60.
 */

function khung(timestampSec: number): FrameSample {
  return {
    points: new Float32Array(300),
    mask: [1, 1, 1],
    timestampSec,
  }
}

describe('useRingBuffer nuôi đủ cửa sổ suy luận', () => {
  it.each([
    ['fps thấp nhất đo được', 10.5],
    ['fps điển hình', 16.3],
    ['fps cao nhất đo được', 26.6],
    ['fps lý tưởng', 30],
  ])('giữ đủ %s khung ở %s', (_ten, fps) => {
    const { result } = renderHook(() => useRingBuffer())

    // Đẩy 10 giây khung liên tục ở fps đã cho — quá dư so với mọi cửa sổ.
    const soKhung = Math.round(fps * 10)
    act(() => {
      for (let i = 0; i < soKhung; i++) {
        result.current.push(khung(i / fps))
      }
    })

    expect(result.current.getFrames().length).toBeGreaterThanOrEqual(WINDOW_SIZE)
  })

  it('không phình vô hạn khi quay lâu', () => {
    const { result } = renderHook(() => useRingBuffer())

    act(() => {
      for (let i = 0; i < 3000; i++) {
        result.current.push(khung(i / 30))
      }
    })

    // Giữ đủ để suy luận nhưng không ôm cả trăm giây dữ liệu.
    const n = result.current.getFrames().length
    expect(n).toBeGreaterThanOrEqual(WINDOW_SIZE)
    expect(n).toBeLessThanOrEqual(WINDOW_SIZE * 4)
  })

  it('giữ đúng các khung MỚI NHẤT, không phải khung cũ', () => {
    const { result } = renderHook(() => useRingBuffer())

    act(() => {
      for (let i = 0; i < 500; i++) {
        result.current.push(khung(i / 30))
      }
    })

    const frames = result.current.getFrames()
    const cuoi = frames[frames.length - 1]
    expect(cuoi.timestampSec).toBeCloseTo(499 / 30, 5)
  })
})
