import { render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import LearnPage from '../src/pages/LearnPage'
import * as learningService from '../src/services/learningService'
import * as authHook from '../src/hooks/useAuth'

vi.mock('../src/services/learningService')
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

    render(<LearnPage />)

    await waitFor(() => {
      expect(screen.getByText('Chào hỏi')).toBeInTheDocument()
      expect(screen.getByText('Gia đình')).toBeInTheDocument()
      expect(screen.getByText('Cảm xúc')).toBeInTheDocument()
      expect(screen.getByText('Con người & nơi chốn')).toBeInTheDocument()
    })

    expect(screen.getByText('Chào')).toBeInTheDocument()
    expect(screen.getByText('Bố')).toBeInTheDocument()
    expect(learningService.getProgress).not.toHaveBeenCalled()
  })

  it('AC-02: người dùng đã đăng nhập thấy badge "Bậc 3/5"', async () => {
    vi.mocked(authHook.useAuth).mockReturnValue({
      isAuthenticated: true,
      user: { id: 1, email: 'test@example.com', displayName: 'Test', role: 'USER' } as any,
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

    render(<LearnPage />)

    await waitFor(() => {
      expect(screen.getByText('Bậc 3/5')).toBeInTheDocument()
    })
  })
})
