import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ProgressPage from '../src/pages/ProgressPage'
import * as learningService from '../src/services/learningService'
import * as authHook from '../src/hooks/useAuth'

vi.mock('../src/services/learningService')
vi.mock('../src/hooks/useAuth')

describe('ProgressPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(authHook.useAuth).mockReturnValue({
      isAuthenticated: true,
      user: { id: 1, email: 'hoc@vsl.test', displayName: 'Người học', role: 'USER' },
      login: vi.fn(),
      register: vi.fn(),
      logout: vi.fn(),
    })
  })

  it('hiển thị chuỗi ngày liên tiếp, danh sách tới hạn, lịch sử luyện tập', async () => {
    vi.mocked(learningService.getProgress).mockResolvedValue({
      streakDays: 5,
      perSign: [
        {
          code: 'chao',
          leitnerBox: 3,
          dueAt: '2026-08-26T10:00:00Z',
          lastScore: 85,
          totalAttempts: 7,
          passedAttempts: 5,
          isDue: true,
        },
        {
          code: 'bo',
          leitnerBox: 2,
          dueAt: '2026-08-27T10:00:00Z',
          lastScore: 75,
          totalAttempts: 5,
          passedAttempts: 4,
          isDue: false,
        },
      ],
      recentAttempts: [
        {
          code: 'chao',
          score: 85,
          verdict: 'PASS',
          createdAt: '2026-08-24T10:00:00Z',
        },
        {
          code: 'bo',
          score: 75,
          verdict: 'PASS',
          createdAt: '2026-08-23T14:30:00Z',
        },
      ],
    })

    render(<MemoryRouter><ProgressPage /></MemoryRouter>)

    // Kiểm tra chuỗi ngày
    await waitFor(() => {
      expect(screen.getByText('5 ngày')).toBeTruthy()
    })

    // Kiểm tra danh sách tới hạn (chỉ có 1)
    expect(screen.getByText('Tới hạn ôn tập (1)')).toBeTruthy()
    expect(screen.getByText('Bậc 3/5')).toBeTruthy()

    // Kiểm tra lịch sử luyện tập
    expect(screen.getByText('chao')).toBeTruthy()
    expect(screen.getByText('85')).toBeTruthy()
  })
})
