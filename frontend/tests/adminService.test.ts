import axios from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../src/services/apiClient', () => ({
  default: {
    get: vi.fn(),
    patch: vi.fn(),
    post: vi.fn(),
  },
}))

import apiClient from '../src/services/apiClient'
import {
  adminService,
  getAdminApiError,
  type AdminClipPage,
} from '../src/services/adminService'

const emptyPage: AdminClipPage = {
  content: [],
  totalElements: 0,
  totalPages: 0,
  number: 0,
  size: 6,
}

describe('adminService clip review contract', () => {
  beforeEach(() => {
    vi.mocked(apiClient.get).mockReset()
    vi.mocked(apiClient.patch).mockReset()
  })

  it('lists only NEEDS_REVIEW clips with normalized filters before pagination', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({ data: emptyPage })
    const controller = new AbortController()

    await adminService.getReviewQueue(
      {
        signId: 12,
        participantCode: '  P05  ',
        from: '2026-08-22T03:00:00.000Z',
        to: '2026-08-23T03:00:00.000Z',
      },
      2,
      6,
      { signal: controller.signal },
    )

    expect(apiClient.get).toHaveBeenCalledWith('/api/admin/clips', {
      signal: controller.signal,
      params: {
        status: 'NEEDS_REVIEW',
        signId: 12,
        participantCode: 'P05',
        from: '2026-08-22T03:00:00.000Z',
        to: '2026-08-23T03:00:00.000Z',
        page: 2,
        size: 6,
      },
    })
  })

  it('sends only the approved review decisions and trims a rejection reason', async () => {
    vi.mocked(apiClient.patch).mockResolvedValue({ data: { id: 101 } })

    await adminService.reviewClip(101, 'REJECTED', '  Mất quỹ đạo cổ tay  ')
    await adminService.reviewClip(102, 'ACCEPTED')

    expect(apiClient.patch).toHaveBeenNthCalledWith(1, '/api/admin/clips/101', {
      decision: 'REJECTED',
      rejectionReason: 'Mất quỹ đạo cổ tay',
    })
    expect(apiClient.patch).toHaveBeenNthCalledWith(2, '/api/admin/clips/102', {
      decision: 'ACCEPTED',
    })
  })

  it('fails closed before the request when a rejection reason is missing or too long', async () => {
    await expect(adminService.reviewClip(101, 'REJECTED')).rejects.toMatchObject({
      code: 'INVALID_REVIEW_DECISION',
    })
    await expect(adminService.reviewClip(101, 'REJECTED', 'x'.repeat(513))).rejects.toMatchObject({
      code: 'INVALID_REVIEW_DECISION',
    })
    expect(apiClient.patch).not.toHaveBeenCalled()
  })

  it('keeps the backend stable error payload for a real Axios error', () => {
    const error = new axios.AxiosError('Request failed', 'ERR_BAD_REQUEST')
    Object.defineProperty(error, 'response', {
      value: {
        status: 409,
        data: {
          code: 'INVALID_QUALITY_TRANSITION',
          message: 'Clip is not awaiting review',
          correlationId: 'corr-409',
        },
      },
    })

    expect(getAdminApiError(error, 'fallback')).toEqual({
      code: 'INVALID_QUALITY_TRANSITION',
      message: 'Clip is not awaiting review',
      correlationId: 'corr-409',
    })
  })
})
