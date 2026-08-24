import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../src/App'
import * as learningService from '../src/services/learningService'
import { authService } from '../src/services/authService'

// EARS[FR-008-04] — Đăng ký route chế độ Học (Task 10).
//
// Chỉ giả lập các hàm gọi mạng. `trangThaiCuaKyHieu` là hàm THUẦN mà LearnPage
// dùng để tính nhãn tiến độ — automock cả module sẽ khiến nó trả undefined và
// làm vỡ render trong im lặng.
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

const kyHieuMau = [
  {
    topic: 'Chào hỏi',
    signs: [
      {
        code: 'chao',
        labelIndex: 1,
        displayNameVi: 'Chào',
        hasReferenceClip: true,
        dictionarySource: 'QIPEDC',
      },
    ],
  },
]

function dangNhapVoiVaiTro() {
  vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
    id: 1,
    email: 'hoc@vsl.test',
    displayName: 'Người học',
    role: 'USER',
  })
}

function laKhach() {
  vi.spyOn(authService, 'getCurrentUser').mockReturnValue(null)
}

describe('Route chế độ Học', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(learningService.getSigns).mockResolvedValue(kyHieuMau)
    vi.mocked(learningService.getProgress).mockResolvedValue({
      streakDays: 4,
      perSign: [],
      recentAttempts: [],
    })
  })

  it('/learn/progress vào trang Tiến độ, KHÔNG bị bắt như một mã ký hiệu', async () => {
    // Bẫy thứ tự route: nếu `/learn/:code` đứng trước `/learn/progress` thì
    // "progress" bị khớp như mã ký hiệu và người dùng rơi vào SignDetailPage.
    dangNhapVoiVaiTro()
    window.history.pushState({}, '', '/learn/progress')

    render(<App />)

    expect(await screen.findByText('Chuỗi ngày liên tiếp')).toBeTruthy()
    expect(learningService.getSignDetail).not.toHaveBeenCalled()
  })

  it('/learn công khai: khách chưa đăng nhập vẫn thấy danh sách (FR-008-04)', async () => {
    laKhach()
    window.history.pushState({}, '', '/learn')

    render(<App />)

    expect(await screen.findByText('Chào hỏi')).toBeTruthy()
    expect(window.location.pathname).toBe('/learn')
  })

  it('/learn/:code công khai: khách xem được chi tiết ký hiệu', async () => {
    laKhach()
    vi.mocked(learningService.getSignDetail).mockResolvedValue({
      code: 'chao',
      labelIndex: 1,
      displayNameVi: 'Chào',
      topic: 'Chào hỏi',
      descriptionVi: null,
      referenceClipPath: null,
      dictionarySource: 'QIPEDC',
    })
    window.history.pushState({}, '', '/learn/chao')

    render(<App />)

    expect(await screen.findByText('Chưa có video mẫu')).toBeTruthy()
    expect(window.location.pathname).toBe('/learn/chao')
  })

  it('/learn/:code/practice cần đăng nhập: khách bị đưa về /login', async () => {
    laKhach()
    window.history.pushState({}, '', '/learn/chao/practice')

    render(<App />)

    await screen.findByRole('heading', { name: /Đăng nhập/i })
    expect(window.location.pathname).toBe('/login')
  })
})
