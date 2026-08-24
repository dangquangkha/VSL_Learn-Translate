import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import SignDetailPage from '../src/pages/SignDetailPage'
import * as learningService from '../src/services/learningService'
import * as authHook from '../src/hooks/useAuth'
import * as landmarks from '@shared/landmarks'

vi.mock('../src/services/learningService')
vi.mock('../src/hooks/useAuth')
vi.mock('@shared/landmarks')
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom')
  return {
    ...actual,
    useParams: () => ({ code: 'chao' }),
  }
})

describe('SignDetailPage', () => {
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

  it('AC-03: phát lặp video mẫu, nút 0,5× gọi playSkeleton với speed 0.5', async () => {
    const user = userEvent.setup()
    const mockFrames = [
      { points: new Float32Array(300), mask: [1, 1, 1] as [number, number, number], timestampSec: 0 },
    ]
    const mockStop = vi.fn()

    vi.mocked(learningService.getSignDetail).mockResolvedValue({
      code: 'chao',
      labelIndex: 1,
      displayNameVi: 'Chào',
      topic: 'Chào hỏi',
      descriptionVi: 'Mô tả',
      referenceClipPath: '/reference/chao.vslm',
      dictionarySource: 'QIPEDC',
    })

    vi.mocked(landmarks.readVslmFile).mockReturnValue({
      header: {
        format: 'vslm',
        version: 1,
        participant_code: 'P01',
        sign_code: 'chao',
        label_index: 1,
        frame_count: 1,
        point_layout: [
          ['pose', 33],
          ['left_hand', 21],
          ['right_hand', 21],
        ],
        values_per_point: 4,
        duration_ms: 40,
        fps_avg: 25,
        video_width: 640,
        video_height: 480,
        recorded_at: '2026-08-01T00:00:00Z',
        recorder_version: 'test',
      },
      frames: mockFrames,
    })

    vi.mocked(landmarks.playSkeleton).mockReturnValue({ stop: mockStop })

    global.fetch = vi.fn().mockResolvedValue({
      arrayBuffer: () => Promise.resolve(new ArrayBuffer(0)),
    })

    render(<MemoryRouter><SignDetailPage /></MemoryRouter>)

    await waitFor(() => {
      expect(screen.getByText('Chào')).toBeTruthy()
    })

    const speedBtn = screen.getByRole('button', { name: '0,5×' })
    await user.click(speedBtn)

    await waitFor(() => {
      expect(landmarks.playSkeleton).toHaveBeenCalledWith(
        expect.objectContaining({ speed: 0.5 }),
      )
    })
  })

  it('AC-04: chưa có video mẫu hiển thị "Chưa có video mẫu"', async () => {
    vi.mocked(learningService.getSignDetail).mockResolvedValue({
      code: 'them',
      labelIndex: 42,
      displayNameVi: 'Thêm',
      topic: 'Cảm xúc',
      descriptionVi: null,
      referenceClipPath: null,
      dictionarySource: 'QIPEDC',
    })

    render(<MemoryRouter><SignDetailPage /></MemoryRouter>)

    await waitFor(() => {
      expect(screen.getByText('Thêm')).toBeTruthy()
    })

    expect(screen.getByText(/Chưa có video mẫu/)).toBeTruthy()
    expect(landmarks.playSkeleton).not.toHaveBeenCalled()
  })

  it('có lối vào màn luyện tập ứng với mã ký hiệu đang xem', async () => {
    vi.mocked(learningService.getSignDetail).mockResolvedValue({
      code: 'chao',
      labelIndex: 1,
      displayNameVi: 'Chào',
      topic: 'Chào hỏi',
      descriptionVi: null,
      referenceClipPath: null,
      dictionarySource: 'QIPEDC',
    })

    render(
      <MemoryRouter>
        <SignDetailPage />
      </MemoryRouter>,
    )

    const nut = await screen.findByRole('link', { name: /Luyện tập/i })
    expect(nut.getAttribute('href')).toBe('/learn/chao/practice')
  })
})
