import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, it, expect } from 'vitest'
import { WINDOW_SIZE } from '../src/hooks/useSlidingWindow'
import { NUM_FRAMES_IN } from '../src/types/landmarks'

// EARS[AC-18] — Chốt hợp đồng ONNX ở MỘT nguồn sự thật duy nhất.
//
// Trước đây file này tự khai lại `const NUM_FRAMES_IN = 60` rồi so với chính
// nó, nên chỉ kiểm tính nhất quán nội bộ của frontend: đổi hằng số bên
// ai_pipeline thì test vẫn xanh. Đó đúng là lệch pha mà AC-18 sinh ra để chặn,
// và nó đã xảy ra một lần thật (frontend cắt 32 khung trong khi model nhận 60).
//
// Nay test ĐỌC THẲNG hằng số từ nguồn sự thật Python. Ai đổi một bên mà quên
// bên kia sẽ thấy test đỏ ngay.
const NGUON_SU_THAT = resolve(__dirname, '../../ai_pipeline/models/vsl_classifier_v2.py')

function docHangSoPython(ten: string): number {
  const nguon = readFileSync(NGUON_SU_THAT, 'utf-8')
  // Khớp khai báo ở đầu dòng: `NUM_FRAMES_IN = 60  # bình luận`
  const khop = nguon.match(new RegExp(`^${ten}\\s*=\\s*(\\d+)`, 'm'))
  if (!khop) {
    throw new Error(
      `Không tìm thấy hằng số ${ten} trong ${NGUON_SU_THAT}. ` +
        'Nếu hằng số đã được đổi tên hoặc chuyển file, hãy cập nhật test này — ' +
        'đừng xoá nó, vì đây là chốt chặn duy nhất giữa Python và frontend.',
    )
  }
  return Number(khop[1])
}

describe('hợp đồng ONNX 3 tensor', () => {
  const pyNumFrames = docHangSoPython('NUM_FRAMES_IN')
  const pyNumPoints = docHangSoPython('NUM_POINTS_RAW')
  const pyValuesPerPoint = docHangSoPython('VALUES_PER_POINT')
  const pyMaskCh = docHangSoPython('NUM_MASK_CH')
  const pyNumClasses = docHangSoPython('NUM_CLASSES')

  it('số khung frontend dùng khớp hằng số bên ai_pipeline', () => {
    expect(NUM_FRAMES_IN).toBe(pyNumFrames)
  })

  it('cửa sổ trượt cắt đúng số khung model nhận', () => {
    expect(WINDOW_SIZE).toBe(pyNumFrames)
  })

  it('FrameSample.points khớp một khung landmarks', () => {
    expect(pyNumPoints * pyValuesPerPoint).toBe(300)
  })

  it('kích thước ba tensor đúng hợp đồng', () => {
    expect(pyNumFrames * pyNumPoints * pyValuesPerPoint).toBe(18_000)
    expect(pyNumFrames * pyMaskCh).toBe(180)
    expect(pyNumFrames).toBe(60)
    expect(pyNumClasses).toBe(51)
  })
})
