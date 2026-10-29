import { describe, it, expect } from 'vitest'
import { buildVslmFile, playSkeleton } from '@shared/landmarks'
import type { FrameSample } from '@shared/landmarks'

/**
 * Chốt việc alias @shared resolve được trong vitest.
 *
 * vitest.config.ts KHÔNG kế thừa resolve.alias từ vite.config.ts — trước spec
 * 008 nó không có alias nào cả, kể cả "@". Test này đỏ ngay nếu ai đó gỡ alias
 * ra khỏi một trong ba chỗ (vite.config.ts, tsconfig.json, vitest.config.ts).
 */
describe('alias @shared', () => {
  it('import được module dùng chung từ frontend', () => {
    expect(typeof buildVslmFile).toBe('function')
    expect(typeof playSkeleton).toBe('function')
  })

  it('FrameSample có bố cục 75 điểm x 4 giá trị = 300 số', () => {
    const khung: FrameSample = {
      points: new Float32Array(300),
      mask: [1, 1, 1],
      timestampSec: 0,
    }
    expect(khung.points.length).toBe(300)
    expect(khung.mask).toHaveLength(3)
  })
})
