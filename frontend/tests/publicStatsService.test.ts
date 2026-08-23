import axios from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../src/services/apiClient', () => ({
  default: {
    get: vi.fn(),
  },
}))

import apiClient from '../src/services/apiClient'
import {
  getPublicStatsError,
  publicStatsService,
  type PublicStats,
} from '../src/services/publicStatsService'

const stats = {
  scope: 'PUBLIC_CONSENTED',
  generatedAt: '2026-08-23T03:00:00Z',
  clipsPerClass: [],
  metadataDistribution: {},
  activeModelEvaluation: null,
} as PublicStats

describe('publicStatsService', () => {
  beforeEach(() => {
    vi.mocked(apiClient.get).mockReset()
  })

  it('loads the consent-scoped public stats contract with cancellation support', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({ data: stats })
    const controller = new AbortController()

    await expect(publicStatsService.getPublicStats({ signal: controller.signal })).resolves.toBe(stats)

    expect(apiClient.get).toHaveBeenCalledWith('/api/stats/public', {
      signal: controller.signal,
    })
  })

  it('keeps the stable backend error without exposing raw Axios internals', () => {
    const error = new axios.AxiosError('query failed', 'ERR_BAD_RESPONSE')
    Object.defineProperty(error, 'response', {
      value: {
        status: 503,
        data: {
          code: 'STATS_UNAVAILABLE',
          message: 'Dataset statistics could not be produced safely',
          correlationId: 'corr-public-stats',
        },
      },
    })

    expect(getPublicStatsError(error)).toEqual({
      code: 'STATS_UNAVAILABLE',
      message: 'Dataset statistics could not be produced safely',
      correlationId: 'corr-public-stats',
    })
  })

  it('rejects a malformed response root with an actionable contract error', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({ data: null })

    await expect(publicStatsService.getPublicStats()).rejects.toMatchObject({
      code: 'STATS_CONTRACT_INVALID',
    })
  })

  it('rejects non-public scope before internal aggregates can render publicly', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({
      data: {
        ...stats,
        scope: 'ADMIN_INTERNAL',
      },
    })

    await expect(publicStatsService.getPublicStats()).rejects.toMatchObject({
      code: 'STATS_CONTRACT_INVALID',
    })
  })

  it('rejects malformed nested collection entries before React renders them', async () => {
    vi.mocked(apiClient.get).mockResolvedValue({
      data: {
        ...stats,
        clipsPerClass: [null],
      },
    })

    await expect(publicStatsService.getPublicStats()).rejects.toMatchObject({
      code: 'STATS_CONTRACT_INVALID',
    })
  })
})
