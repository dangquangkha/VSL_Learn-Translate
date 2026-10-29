import { describe, expect, it } from 'vitest'
import { chamDiem, coThayTay } from '../src/hooks/usePracticeScorer'
import type { FrameSample, FrameMask } from '@shared/landmarks'

// EARS[FR-008-12, FR-008-13, FR-008-14, FR-008-15]
//
// `chamDiem` là hàm THUẦN tách riêng để test không cần webcam/worker thật.
// Input `probs` PHẢI là vector đã softmax một lần (worker đã làm), hàm này
// KHÔNG được áp softmax lần nữa — chỉ đọc probs[labelIndex] rồi nhân 100.

function fakeProbs(labelIndex: number, value: number, length = 10): Float32Array {
  const probs = new Float32Array(length)
  probs[labelIndex] = value
  return probs
}

describe('chamDiem', () => {
  it('trả điểm 82 và verdict PASS khi probs[labelIndex] = 0.82', () => {
    const probs = fakeProbs(1, 0.82)
    const result = chamDiem(probs, 1, 'chao')
    expect(result.score).toBe(82)
    expect(result.verdict).toBe('PASS')
    expect(result.khongPhatHien).toBe(false)
  })

  it('trả verdict NEAR khi probs[labelIndex] = 0.55', () => {
    const probs = fakeProbs(1, 0.55)
    const result = chamDiem(probs, 1, 'chao')
    expect(result.score).toBe(55)
    expect(result.verdict).toBe('NEAR')
  })

  it('trả verdict FAIL khi probs[labelIndex] = 0.1', () => {
    const probs = fakeProbs(1, 0.1)
    const result = chamDiem(probs, 1, 'chao')
    expect(result.score).toBe(10)
    expect(result.verdict).toBe('FAIL')
  })

  it('khongPhatHien = true khi topLabel là idle, bất kể điểm bao nhiêu', () => {
    const probs = fakeProbs(1, 0.95)
    const result = chamDiem(probs, 1, 'idle')
    expect(result.khongPhatHien).toBe(true)
    // Điểm vẫn được tính, chỉ có cờ khongPhatHien báo cho nơi gọi biết
    // KHÔNG được gửi lượt này về backend (nơi gọi xử lý, không phải chamDiem).
    expect(result.score).toBe(95)
  })

  it('làm tròn 0.825 thành 83 (round half up)', () => {
    const probs = fakeProbs(1, 0.825)
    const result = chamDiem(probs, 1, 'chao')
    expect(result.score).toBe(83)
  })

  it('làm tròn 0.824 thành 82', () => {
    const probs = fakeProbs(1, 0.824)
    const result = chamDiem(probs, 1, 'chao')
    expect(result.score).toBe(82)
  })

  it('ranh giới: score = 70 là PASS, score = 69 là NEAR', () => {
    expect(chamDiem(fakeProbs(0, 0.70), 0, 'chao').verdict).toBe('PASS')
    expect(chamDiem(fakeProbs(0, 0.69), 0, 'chao').verdict).toBe('NEAR')
  })

  it('ranh giới: score = 40 là NEAR, score = 39 là FAIL', () => {
    expect(chamDiem(fakeProbs(0, 0.40), 0, 'chao').verdict).toBe('NEAR')
    expect(chamDiem(fakeProbs(0, 0.39), 0, 'chao').verdict).toBe('FAIL')
  })

  it('đọc đúng theo labelIndex, không phải nhãn top-1', () => {
    // top-1 là index 2 (0.9), nhưng ký hiệu đang luyện là index 1 (0.05)
    const probs = new Float32Array([0.05, 0.05, 0.9])
    const result = chamDiem(probs, 1, 'nguoi_nuoc_ngoai')
    expect(result.score).toBe(5)
    expect(result.verdict).toBe('FAIL')
  })
})

// EARS[FR-008-26] — coThayTay tách riêng thành hàm thuần vì đây chính là logic
// AC-12 đang kiểm (ghi 3s không khung nào thấy tay → không gửi request), test
// được không cần webcam thật.

function khungGia(mask: FrameMask): FrameSample {
  return { points: new Float32Array(300), mask, timestampSec: 0 }
}

describe('coThayTay', () => {
  it('false khi mọi khung đều không thấy tay nào (chỉ thấy pose)', () => {
    const frames = [khungGia([1, 0, 0]), khungGia([1, 0, 0]), khungGia([1, 0, 0])]
    expect(coThayTay(frames)).toBe(false)
  })

  it('true khi ít nhất một khung thấy tay trái', () => {
    const frames = [khungGia([1, 0, 0]), khungGia([1, 1, 0]), khungGia([1, 0, 0])]
    expect(coThayTay(frames)).toBe(true)
  })

  it('true khi ít nhất một khung thấy tay phải', () => {
    const frames = [khungGia([1, 0, 0]), khungGia([1, 0, 1])]
    expect(coThayTay(frames)).toBe(true)
  })

  it('false khi danh sách khung rỗng', () => {
    expect(coThayTay([])).toBe(false)
  })
})
