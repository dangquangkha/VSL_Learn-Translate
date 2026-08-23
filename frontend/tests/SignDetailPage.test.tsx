import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import SignDetailPage from '../src/pages/SignDetailPage'
import * as learningService from '../src/services/learningService'
import * as landmarks from '@shared/landmarks'

vi.mock('../src/services/learningService')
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
      header: { sign_code: 'chao' } as any,
      frames: mockFrames,
    })

    vi.mocked(landmarks.playSkeleton).mockReturnValue({ stop: mockStop } as any)

    global.fetch = vi.fn().mockResolvedValue({
      arrayBuffer: () => Promise.resolve(new ArrayBuffer(0)),
    })

    render(<SignDetailPage />)

    await waitFor(() => {
      expect(screen.getByText('Chào')).toBeInTheDocument()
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

    render(<SignDetailPage />)

    await waitFor(() => {
      expect(screen.getByText('Thêm')).toBeInTheDocument()
    })

    expect(screen.getByText(/Chưa có video mẫu/)).toBeInTheDocument()
    expect(landmarks.playSkeleton).not.toHaveBeenCalled()
  })
})
