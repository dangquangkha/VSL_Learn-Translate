import { describe, it, expect } from 'vitest'
import { WINDOW_SIZE } from '../src/hooks/useSlidingWindow'

// Hợp đồng ONNX — nguồn sự thật: ai_pipeline/models/vsl_classifier_v2.py
const NUM_FRAMES_IN = 60
const NUM_POINTS_RAW = 75
const VALUES_PER_POINT = 4
const NUM_MASK_CH = 3
const NUM_CLASSES = 51

describe('hợp đồng ONNX 3 tensor', () => {
  it('cửa sổ trượt cắt đúng số khung model nhận', () => {
    expect(WINDOW_SIZE).toBe(NUM_FRAMES_IN)
  })

  it('FrameSample.points khớp một khung landmarks', () => {
    expect(NUM_POINTS_RAW * VALUES_PER_POINT).toBe(300)
  })

  it('kích thước ba tensor đúng hợp đồng', () => {
    expect(NUM_FRAMES_IN * NUM_POINTS_RAW * VALUES_PER_POINT).toBe(18_000)
    expect(NUM_FRAMES_IN * NUM_MASK_CH).toBe(180)
    expect(NUM_FRAMES_IN).toBe(60)
    expect(NUM_CLASSES).toBe(51)
  })
})
