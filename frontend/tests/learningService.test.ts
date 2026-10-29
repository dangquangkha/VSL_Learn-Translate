import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../src/services/apiClient', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
  },
}))

import apiClient from '../src/services/apiClient'
import {
  getSigns,
  getSignDetail,
  postAttempt,
  getProgress,
  trangThaiCuaKyHieu,
  type SignProgress,
} from '../src/services/learningService'

function tienDo(over: Partial<SignProgress> = {}): SignProgress {
  return {
    code: 'chao',
    leitnerBox: 3,
    dueAt: '2026-08-26T10:00:00Z',
    lastScore: 82,
    totalAttempts: 7,
    passedAttempts: 5,
    isDue: false,
    ...over,
  }
}

describe('learningService', () => {
  beforeEach(() => {
    vi.mocked(apiClient.get).mockReset()
    vi.mocked(apiClient.post).mockReset()
  })

  describe('quyền riêng tư — AC-16 / NFR-008-01', () => {
    it('postAttempt CHỈ gửi bốn trường, không có toạ độ landmark nào', async () => {
      vi.mocked(apiClient.post).mockResolvedValue({
        data: { score: 82, verdict: 'PASS', leitnerBox: 3, dueAt: '2026-08-26T10:00:00Z' },
      })

      await postAttempt({
        signCode: 'chao',
        score: 82,
        predictedLabel: 'chao',
        confidence: 0.82,
      })

      const [duongDan, body] = vi.mocked(apiClient.post).mock.calls[0]
      expect(duongDan).toBe('/api/practice/attempts')
      expect(Object.keys(body as object).sort()).toEqual(
        ['confidence', 'predictedLabel', 'score', 'signCode'].sort(),
      )
    })

    it('không có trường nào trong payload chứa mảng số — landmark không lọt ra ngoài', async () => {
      vi.mocked(apiClient.post).mockResolvedValue({
        data: { score: 40, verdict: 'NEAR', leitnerBox: 1, dueAt: '2026-08-24T10:00:00Z' },
      })

      await postAttempt({
        signCode: 'me',
        score: 40,
        predictedLabel: 'bo',
        confidence: 0.4,
      })

      const [, body] = vi.mocked(apiClient.post).mock.calls[0]
      for (const giaTri of Object.values(body as Record<string, unknown>)) {
        expect(Array.isArray(giaTri)).toBe(false)
        expect(ArrayBuffer.isView(giaTri)).toBe(false)
        expect(typeof giaTri === 'string' || typeof giaTri === 'number').toBe(true)
      }
    })

    it('không gửi verdict hay userId dù người gọi có nhét thêm', async () => {
      vi.mocked(apiClient.post).mockResolvedValue({
        data: { score: 90, verdict: 'PASS', leitnerBox: 2, dueAt: '2026-08-25T10:00:00Z' },
      })

      // Ép kiểu để mô phỏng người gọi ẩu truyền dư trường.
      await postAttempt({
        signCode: 'chao',
        score: 90,
        predictedLabel: 'chao',
        confidence: 0.9,
        verdict: 'PASS',
        userId: 999,
      } as never)

      const [, body] = vi.mocked(apiClient.post).mock.calls[0]
      expect(body).not.toHaveProperty('verdict')
      expect(body).not.toHaveProperty('userId')
    })
  })

  describe('danh mục ký hiệu', () => {
    it('getSigns bóc mảng topics ra khỏi bọc', async () => {
      vi.mocked(apiClient.get).mockResolvedValue({
        data: { topics: [{ topic: 'Chào hỏi', signs: [] }] },
      })

      await expect(getSigns()).resolves.toEqual([{ topic: 'Chào hỏi', signs: [] }])
      expect(vi.mocked(apiClient.get).mock.calls[0][0]).toBe('/api/signs')
    })

    it('getSignDetail mã hoá mã ký hiệu vào đường dẫn', async () => {
      vi.mocked(apiClient.get).mockResolvedValue({ data: { code: 'mu_chu' } })

      await getSignDetail('mu_chu')

      expect(vi.mocked(apiClient.get).mock.calls[0][0]).toBe('/api/signs/mu_chu')
    })

    it('getProgress gọi đúng endpoint tiến độ', async () => {
      vi.mocked(apiClient.get).mockResolvedValue({
        data: { streakDays: 4, perSign: [], recentAttempts: [] },
      })

      await expect(getProgress()).resolves.toMatchObject({ streakDays: 4 })
      expect(vi.mocked(apiClient.get).mock.calls[0][0]).toBe('/api/practice/progress')
    })
  })

  describe('trangThaiCuaKyHieu — FR-008-03, FR-008-04', () => {
    it('khách chưa đăng nhập thì mọi ký hiệu đều chưa học', () => {
      expect(trangThaiCuaKyHieu('chao', null)).toEqual({ loai: 'chua-hoc' })
    })

    it('ký hiệu chưa từng luyện thì chưa học', () => {
      expect(trangThaiCuaKyHieu('bo', [tienDo({ code: 'chao' })])).toEqual({
        loai: 'chua-hoc',
      })
    })

    it('đang học thì kèm bậc hiện tại', () => {
      expect(trangThaiCuaKyHieu('chao', [tienDo({ leitnerBox: 3, isDue: false })])).toEqual({
        loai: 'dang-hoc',
        bac: 3,
      })
    })

    it('tới hạn ôn thì báo tới hạn, không báo đang học', () => {
      expect(trangThaiCuaKyHieu('chao', [tienDo({ leitnerBox: 4, isDue: true })])).toEqual({
        loai: 'toi-han',
        bac: 4,
      })
    })
  })
})
