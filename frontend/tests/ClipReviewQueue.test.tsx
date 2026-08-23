import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ClipReviewQueue } from '../src/components/admin/clip-review/ClipReviewQueue'
import {
  adminService,
  type AdminClip,
  type AdminClipPage,
} from '../src/services/adminService'

const reviewClip: AdminClip = {
  id: 101,
  signId: 12,
  sign: 'xin_chao',
  participantCode: 'P05',
  frameCount: 60,
  qualityStatus: 'NEEDS_REVIEW',
  qualityMetrics: {
    detectorVersion: 'quality-v1',
    integrity: {
      objectExists: true,
      parseable: true,
      frameCountMatches: false,
      timestampsMonotonic: true,
      trajectoryAvailable: true,
    },
    statistical: {
      statisticalCheck: 'APPLIED',
      referenceCount: 12,
      durationZScore: 3.4,
      trajectoryZScore: 0.7,
    },
  },
  rejectionReason: null,
  reviewedBy: null,
  reviewedAt: null,
  videoUrl: 'https://signed.example/video',
  videoUrlExpiresAt: '2026-08-23T10:15:00Z',
  landmarkUrl: 'https://signed.example/landmark',
  landmarkUrlExpiresAt: '2026-08-23T10:15:00Z',
  createdAt: '2026-08-23T09:00:00Z',
}

const firstPage: AdminClipPage = {
  content: [reviewClip],
  totalElements: 1,
  totalPages: 1,
  number: 0,
  size: 6,
}

const emptyPage: AdminClipPage = {
  content: [],
  totalElements: 0,
  totalPages: 0,
  number: 0,
  size: 6,
}

describe('ClipReviewQueue', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  it('requires a rejection reason, sends it, then reloads the queue', async () => {
    const user = userEvent.setup()
    const listSpy = vi.spyOn(adminService, 'getReviewQueue')
      .mockResolvedValueOnce(firstPage)
      .mockResolvedValueOnce(emptyPage)
    const reviewSpy = vi.spyOn(adminService, 'reviewClip').mockResolvedValue({
      ...reviewClip,
      qualityStatus: 'REJECTED',
      rejectionReason: 'Mất quỹ đạo cổ tay',
    })

    render(<ClipReviewQueue />)

    await screen.findByText('xin_chao')
    const video = screen.getByLabelText('Video clip 101') as HTMLVideoElement
    expect(video.src).toBe('https://signed.example/video')
    expect(screen.getByText('quality-v1')).toBeTruthy()
    expect(screen.getByText('Không khớp')).toBeTruthy()
    await user.click(screen.getByRole('button', { name: 'Loại clip 101' }))

    const confirm = screen.getByRole('button', { name: 'Xác nhận loại clip 101' }) as HTMLButtonElement
    expect(confirm.disabled).toBe(true)

    await user.type(screen.getByLabelText('Lý do loại clip 101'), '  Mất quỹ đạo cổ tay  ')
    expect(confirm.disabled).toBe(false)
    await user.click(confirm)

    await waitFor(() => {
      expect(reviewSpy).toHaveBeenCalledWith(101, 'REJECTED', 'Mất quỹ đạo cổ tay')
    })
    expect(await screen.findByText('Đã loại clip #101.')).toBeTruthy()
    expect(listSpy).toHaveBeenCalledTimes(2)
  })

  it('shows the stable API error when another admin reviewed the clip first', async () => {
    const user = userEvent.setup()
    vi.spyOn(adminService, 'getReviewQueue').mockResolvedValue(firstPage)
    vi.spyOn(adminService, 'reviewClip').mockRejectedValue({
      isAxiosError: true,
      response: {
        status: 409,
        data: {
          code: 'INVALID_QUALITY_TRANSITION',
          message: 'Clip is not awaiting review',
          correlationId: 'corr-409',
        },
      },
    })

    render(<ClipReviewQueue />)

    await screen.findByText('xin_chao')
    await user.click(screen.getByRole('button', { name: 'Chấp nhận clip 101' }))
    await user.click(screen.getByRole('button', { name: 'Xác nhận chấp nhận clip 101' }))

    expect(await screen.findByText('INVALID_QUALITY_TRANSITION')).toBeTruthy()
    expect(screen.getByText('Mã đối soát: corr-409')).toBeTruthy()
  })

  it('applies normalized filters from the filter form before pagination', async () => {
    const user = userEvent.setup()
    const listSpy = vi.spyOn(adminService, 'getReviewQueue').mockResolvedValue(emptyPage)

    render(<ClipReviewQueue />)
    await screen.findByText('Chưa có clip nào cần duyệt.')

    await user.type(screen.getByLabelText('Sign ID'), '12')
    await user.type(screen.getByLabelText('Mã người quay'), ' P05 ')
    await user.click(screen.getByRole('button', { name: 'Áp dụng bộ lọc' }))

    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(
        { signId: 12, participantCode: 'P05' },
        0,
        6,
        expect.objectContaining({ signal: expect.any(AbortSignal) }),
      )
    })
  })
})
