import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import PracticePage from '../src/pages/PracticePage'
import * as learningService from '../src/services/learningService'
import * as modelService from '../src/services/modelService'
import * as authHook from '../src/hooks/useAuth'
import * as scorerHook from '../src/hooks/usePracticeScorer'
import type { UsePracticeScorerReturn } from '../src/hooks/usePracticeScorer'

// AC-06, AC-11, AC-12 kiểm ở TẦNG TRANG: usePracticeScorer bị mock hoàn toàn
// (máy trạng thái thật + logic chấm điểm đã có usePracticeScorer.test.ts
// riêng), modelService bị mock để dựng lỗi 503. `getSignDetail` là ham goi
// mang duy nhat trang nay dung tu learningService — khong dung
// `trangThaiCuaKyHieu` nen automock ca module la an toan (khac LearnPage.test.tsx).
vi.mock('../src/services/learningService')
vi.mock('../src/services/modelService')
vi.mock('../src/hooks/useAuth')
vi.mock('../src/hooks/usePracticeScorer')
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom')
  return {
    ...actual,
    useParams: () => ({ code: 'chao' }),
  }
})

const signChao = {
  code: 'chao',
  labelIndex: 1,
  displayNameVi: 'Chào',
  topic: 'Chào hỏi',
  descriptionVi: 'Mô tả',
  referenceClipPath: null,
  dictionarySource: 'QIPEDC',
}

function scorerReturn(
  overrides: Partial<UsePracticeScorerReturn>,
): UsePracticeScorerReturn {
  return {
    phase: 'ready',
    countdown: null,
    result: null,
    cameraError: null,
    canStart: true,
    start: vi.fn(),
    reset: vi.fn(),
    ...overrides,
  }
}

describe('PracticePage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(authHook.useAuth).mockReturnValue({
      isAuthenticated: true,
      user: { id: 1, email: 'hoc@vsl.test', displayName: 'Người học', role: 'USER' },
      login: vi.fn(),
      register: vi.fn(),
      logout: vi.fn(),
    })
    vi.mocked(learningService.getSignDetail).mockResolvedValue(signChao)
    vi.mocked(modelService.getActiveModelUrl).mockResolvedValue('/models/vsl.onnx')
  })

  it('AC-06: top-1 idle hiện "Chưa phát hiện được ký hiệu nào", không gửi request', async () => {
    vi.mocked(scorerHook.usePracticeScorer).mockReturnValue(
      scorerReturn({
        phase: 'result',
        result: {
          score: 12,
          verdict: 'FAIL',
          khongPhatHien: true,
          khongThayTay: false,
          saveError: null,
        },
      }),
    )

    render(
      <MemoryRouter>
        <PracticePage />
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText(/Chưa phát hiện được ký hiệu nào/)).toBeTruthy()
    })
    expect(learningService.postAttempt).not.toHaveBeenCalled()
  })

  it('AC-11: /api/model/active lỗi → vô hiệu nút và hiện "Chưa có model khả dụng"', async () => {
    vi.mocked(modelService.getActiveModelUrl).mockRejectedValue(
      new Error('Chưa có model khả dụng'),
    )
    // Camera + worker giả sử đã sẵn sàng — nút vẫn phải bị vô hiệu vì model lỗi,
    // không phụ thuộc canStart.
    vi.mocked(scorerHook.usePracticeScorer).mockReturnValue(
      scorerReturn({ canStart: true }),
    )

    render(
      <MemoryRouter>
        <PracticePage />
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText('Chưa có model khả dụng')).toBeTruthy()
    })

    const nut = screen.getByRole('button', { name: /Bắt đầu luyện/ }) as HTMLButtonElement
    expect(nut.disabled).toBe(true)
  })

  it('AC-12: không khung nào thấy tay hiện "Không thấy tay trong khung hình", không gửi request', async () => {
    vi.mocked(scorerHook.usePracticeScorer).mockReturnValue(
      scorerReturn({
        phase: 'result',
        result: {
          score: 0,
          verdict: 'FAIL',
          khongPhatHien: false,
          khongThayTay: true,
          saveError: null,
        },
      }),
    )

    render(
      <MemoryRouter>
        <PracticePage />
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText(/Không thấy tay trong khung hình/)).toBeTruthy()
    })
    expect(learningService.postAttempt).not.toHaveBeenCalled()
  })

  it('AC-05: điểm 82 với verdict PASS hiện đúng điểm và "Đạt"', async () => {
    vi.mocked(scorerHook.usePracticeScorer).mockReturnValue(
      scorerReturn({
        phase: 'result',
        result: {
          score: 82,
          verdict: 'PASS',
          khongPhatHien: false,
          khongThayTay: false,
          saveError: null,
        },
      }),
    )

    render(
      <MemoryRouter>
        <PracticePage />
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText('82')).toBeTruthy()
    })
    expect(screen.getByText(/Đạt/)).toBeTruthy()
  })

  it('FR-008-27: postAttempt lỗi vẫn hiện điểm, kèm "Chưa lưu được tiến độ"', async () => {
    vi.mocked(scorerHook.usePracticeScorer).mockReturnValue(
      scorerReturn({
        phase: 'result',
        result: {
          score: 90,
          verdict: 'PASS',
          khongPhatHien: false,
          khongThayTay: false,
          saveError: 'Chưa lưu được tiến độ',
        },
      }),
    )

    render(
      <MemoryRouter>
        <PracticePage />
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText('90')).toBeTruthy()
    })
    expect(screen.getByText('Chưa lưu được tiến độ')).toBeTruthy()
  })

  it('FR-008-17: hiển thị thường trực banner giới hạn từ điển (SRS §L-7)', async () => {
    vi.mocked(scorerHook.usePracticeScorer).mockReturnValue(scorerReturn({}))

    render(
      <MemoryRouter>
        <PracticePage />
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText(/Ứng dụng dạy ký hiệu ở dạng từ điển/)).toBeTruthy()
    })
  })

  it('không tìm thấy mã ký hiệu → hiện "Không tìm thấy ký hiệu", không dựng camera', async () => {
    vi.mocked(learningService.getSignDetail).mockRejectedValue(new Error('404'))

    render(
      <MemoryRouter>
        <PracticePage />
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByText('Không tìm thấy ký hiệu')).toBeTruthy()
    })
    expect(scorerHook.usePracticeScorer).not.toHaveBeenCalled()
  })
})
