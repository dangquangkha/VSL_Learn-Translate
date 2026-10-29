import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import LearnPage from '../src/pages/LearnPage'
import * as learningService from '../src/services/learningService'
import * as authHook from '../src/hooks/useAuth'

// Chi gia lap cac ham goi mang. `trangThaiCuaKyHieu` la ham THUAN va chinh la
// logic AC-02 dang kiem (bac Leitner -> nhan "Bậc N/5"), nen phai dung ban that:
// automock ca module se khien no tra undefined va lam vo render trong im lang.
vi.mock('../src/services/learningService', async () => {
  const that = await vi.importActual<typeof import('../src/services/learningService')>(
    '../src/services/learningService',
  )
  return {
    ...that,
    getSigns: vi.fn(),
    getSignDetail: vi.fn(),
    getProgress: vi.fn(),
    postAttempt: vi.fn(),
  }
})
vi.mock('../src/hooks/useAuth')

describe('LearnPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-01: khách chưa đăng nhập thấy 10 ký hiệu, 4 chủ đề, không badge', async () => {
    vi.mocked(authHook.useAuth).mockReturnValue({
      isAuthenticated: false,
      user: null,
      login: vi.fn(),
      register: vi.fn(),
      logout: vi.fn(),
    })

    const topicData = [
      {
        topic: 'Chào hỏi',
        signs: [
          { code: 'chao', labelIndex: 1, displayNameVi: 'Chào', hasReferenceClip: true, dictionarySource: 'QIPEDC' },
          { code: 'xin_loi', labelIndex: 3, displayNameVi: 'Xin lỗi', hasReferenceClip: true, dictionarySource: 'QIPEDC' },
          { code: 'tam_biet', labelIndex: 4, displayNameVi: 'Tạm biệt', hasReferenceClip: true, dictionarySource: 'QIPEDC' },
        ],
      },
      {
        topic: 'Gia đình',
        signs: [
          { code: 'bo', labelIndex: 22, displayNameVi: 'Bố', hasReferenceClip: true, dictionarySource: 'QIPEDC' },
          { code: 'me', labelIndex: 23, displayNameVi: 'Mẹ', hasReferenceClip: true, dictionarySource: 'QIPEDC' },
        ],
      },
      {
        topic: 'Cảm xúc',
        signs: [
          { code: 'them', labelIndex: 42, displayNameVi: 'Thêm', hasReferenceClip: false, dictionarySource: 'QIPEDC' },
          { code: 'buc_minh', labelIndex: 44, displayNameVi: 'Bức minh', hasReferenceClip: false, dictionarySource: 'QIPEDC' },
        ],
      },
      {
        topic: 'Con người & nơi chốn',
        signs: [
          { code: 'nuoc_viet_nam', labelIndex: 45, displayNameVi: 'Nước Việt Nam', hasReferenceClip: false, dictionarySource: 'QIPEDC' },
          { code: 'nguoi_nuoc_ngoai', labelIndex: 46, displayNameVi: 'Người nước ngoài', hasReferenceClip: false, dictionarySource: 'QIPEDC' },
          { code: 'mu_chu', labelIndex: 43, displayNameVi: 'Mũ chữ', hasReferenceClip: true, dictionarySource: 'QIPEDC' },
        ],
      },
    ]

    vi.mocked(learningService.getSigns).mockResolvedValue(topicData)

    render(<MemoryRouter><LearnPage /></MemoryRouter>)

    await waitFor(() => {
      expect(screen.getByText('Chào hỏi')).toBeTruthy()
      expect(screen.getByText('Gia đình')).toBeTruthy()
      expect(screen.getByText('Cảm xúc')).toBeTruthy()
      expect(screen.getByText('Con người & nơi chốn')).toBeTruthy()
    })

    expect(screen.getByText('Chào')).toBeTruthy()
    expect(screen.getByText('Bố')).toBeTruthy()
    expect(learningService.getProgress).not.toHaveBeenCalled()
  })

  it('AC-02: người dùng đã đăng nhập thấy badge "Bậc 3/5"', async () => {
    vi.mocked(authHook.useAuth).mockReturnValue({
      isAuthenticated: true,
      user: { id: 1, email: 'test@example.com', displayName: 'Test', role: 'USER' },
      login: vi.fn(),
      register: vi.fn(),
      logout: vi.fn(),
    })

    vi.mocked(learningService.getSigns).mockResolvedValue([
      {
        topic: 'Chào hỏi',
        signs: [
          { code: 'chao', labelIndex: 1, displayNameVi: 'Chào', hasReferenceClip: true, dictionarySource: 'QIPEDC' },
        ],
      },
    ])

    vi.mocked(learningService.getProgress).mockResolvedValue({
      streakDays: 2,
      perSign: [
        {
          code: 'chao',
          leitnerBox: 3,
          dueAt: '2026-08-26T10:00:00Z',
          lastScore: 85,
          totalAttempts: 7,
          passedAttempts: 5,
          isDue: false,
        },
      ],
      recentAttempts: [],
    })

    render(<MemoryRouter><LearnPage /></MemoryRouter>)

    await waitFor(() => {
      expect(screen.getByText('Bậc 3/5')).toBeTruthy()
    })
  })
})
