import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from '../src/App'
import { AuthProvider } from '../src/contexts/AuthContext'
import { LABELS } from '../src/generated/labels'
import TransparencyPage from '../src/pages/TransparencyPage'
import {
  publicStatsService,
  type PublicStats,
  type SubjectAccuracy,
} from '../src/services/publicStatsService'

const publicSubject = {
  evaluationAlias: 'TEST-A-01',
  split: 'TEST_A',
  top1Accuracy: 0.9,
  top3Accuracy: 0.98,
  sampleCount: 20,
  participantCode: 'EXT-A-MUST-NOT-RENDER',
} as SubjectAccuracy & { participantCode: string }

const statsFixture: PublicStats = {
  scope: 'PUBLIC_CONSENTED',
  generatedAt: '2026-08-23T03:00:00Z',
  totalClips: 120,
  acceptedClips: 90,
  rejectedClips: 10,
  needsReviewClips: 5,
  pendingClips: 15,
  totalContributors: 3,
  totalClasses: 51,
  averageClipsPerContributor: 30,
  rejectionRate: 0.1,
  clipsPerClass: LABELS.map((label, index) => ({
    labelId: label.id,
    code: label.code,
    count: index,
  })),
  metadataDistribution: {
    region: [{ key: 'SOUTH', count: 2 }],
    handedness: [{ key: 'RIGHT', count: 2 }],
    knowsVsl: [{ key: 'true', count: 1 }],
    ageGroup: [{ key: '18-24', count: 2 }],
  },
  modelEvaluationStatus: 'PARTIAL_PUBLISH_CONSENT',
  publishedTestSubjectCount: 1,
  withheldTestSubjectCount: 1,
  activeModelEvaluation: {
    semver: '1.2.0',
    top1AccuracyTestA: 0.9,
    top3AccuracyTestA: 0.98,
    top1AccuracyTestB: null,
    top3AccuracyTestB: null,
    browserLatencyMs: 42,
    throughputPredictionsPerSecond: 24,
    modelSizeBytes: 4_000_000,
    quantization: 'int8',
    goldenSampleCount: 20,
    goldenMaxLogitDiff: 0.0004,
    perSubjectAccuracy: [publicSubject],
    accuracyByMetadata: {
      region: [{ key: 'SOUTH', accuracy: 0.9, sampleCount: 20 }],
    },
    knownLimitations: ['Chỉ nhận dạng ký hiệu đơn lẻ.'],
  },
}

function renderPage() {
  return render(
    <MemoryRouter>
      <AuthProvider>
        <TransparencyPage />
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('TransparencyPage', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    localStorage.clear()
  })

  it('renders the public aggregate definitions, complete class catalog and anonymized evaluation', async () => {
    vi.spyOn(publicStatsService, 'getPublicStats').mockResolvedValue(statsFixture)

    renderPage()

    expect(screen.getByRole('status', { name: 'Đang tải số liệu công khai' })).toBeTruthy()
    expect(await screen.findByRole('heading', { name: 'Minh bạch dữ liệu' })).toBeTruthy()
    expect(await screen.findByText('Đủ 51/51 lớp từ catalog công khai.')).toBeTruthy()
    expect(screen.getByRole('progressbar', { name: 'tot: 50 clips' })).toBeTruthy()
    expect(screen.getByRole('article', { name: 'Clips bị từ chối' })).toBeTruthy()
    expect(screen.getByText(/Trung bình clips trên mỗi người đóng góp = clips đã chấp nhận/)).toBeTruthy()
    expect(screen.getByText(/Tỷ lệ từ chối = clips bị từ chối/)).toBeTruthy()
    expect(screen.getByText('TEST-A-01')).toBeTruthy()
    expect(screen.queryByText('EXT-A-MUST-NOT-RENDER')).toBeNull()
    expect(screen.getByText('Một phần benchmark bị giữ lại do consent công bố.')).toBeTruthy()
    const throughput = screen.getByRole('article', { name: 'Thông lượng dự đoán' })
    expect(within(throughput).getByText('24 dự đoán/giây')).toBeTruthy()
    expect(document.querySelector('time[datetime="2026-08-23T03:00:00Z"]')).toBeTruthy()
  })

  it('shows missing and nullable metrics as unpublished instead of inventing zeroes', async () => {
    const incomplete = {
      ...statsFixture,
      averageClipsPerContributor: undefined,
      activeModelEvaluation: {
        ...statsFixture.activeModelEvaluation!,
        top1AccuracyTestA: undefined,
        top1AccuracyTestB: null,
        browserLatencyMs: undefined,
        throughputPredictionsPerSecond: undefined,
      },
    } as unknown as PublicStats
    vi.spyOn(publicStatsService, 'getPublicStats').mockResolvedValue(incomplete)

    renderPage()

    const average = await screen.findByRole('article', { name: 'Trung bình clips trên người đóng góp' })
    expect(within(average).getByText('Chưa công bố')).toBeTruthy()
    expect(within(average).queryByText('0')).toBeNull()

    const testA = screen.getByRole('article', { name: 'Top-1 Test A' })
    const testB = screen.getByRole('article', { name: 'Top-1 Test B' })
    expect(within(testA).getByText('Chưa công bố')).toBeTruthy()
    expect(within(testB).getByText('Chưa công bố')).toBeTruthy()
    const latency = screen.getByRole('article', { name: 'Độ trễ trình duyệt' })
    const throughput = screen.getByRole('article', { name: 'Thông lượng dự đoán' })
    expect(within(latency).getByText('Chưa công bố')).toBeTruthy()
    expect(within(latency).queryByText('Chưa công bố ms')).toBeNull()
    expect(within(throughput).getByText('Chưa công bố')).toBeTruthy()
  })

  it('surfaces a stable stats error and retries the same public request', async () => {
    const user = userEvent.setup()
    const request = vi.spyOn(publicStatsService, 'getPublicStats')
      .mockRejectedValueOnce({
        isAxiosError: true,
        response: {
          status: 503,
          data: {
            code: 'STATS_UNAVAILABLE',
            message: 'Dataset statistics could not be produced safely',
            correlationId: 'corr-retry',
          },
        },
      })
      .mockResolvedValueOnce(statsFixture)

    renderPage()

    expect(await screen.findByText('STATS_UNAVAILABLE')).toBeTruthy()
    expect(screen.getByText('Mã đối soát: corr-retry')).toBeTruthy()
    await user.click(screen.getByRole('button', { name: 'Thử tải lại số liệu' }))

    expect(await screen.findByText('Đủ 51/51 lớp từ catalog công khai.')).toBeTruthy()
    expect(request).toHaveBeenCalledTimes(2)
  })

  it('explains that model metrics are absent when no model is active', async () => {
    vi.spyOn(publicStatsService, 'getPublicStats').mockResolvedValue({
      ...statsFixture,
      modelEvaluationStatus: 'NO_ACTIVE_MODEL',
      publishedTestSubjectCount: 0,
      withheldTestSubjectCount: 0,
      activeModelEvaluation: null,
    })

    renderPage()

    expect(await screen.findByText('Chưa có model active để công bố kết quả đánh giá.')).toBeTruthy()
  })

  it('warns when the class catalog shape is wrong even if it has 51 rows', async () => {
    const malformed = {
      ...statsFixture,
      clipsPerClass: statsFixture.clipsPerClass.map((entry, index) =>
        index === 50 ? { ...entry, labelId: 0, code: 'idle' } : entry),
    }
    vi.spyOn(publicStatsService, 'getPublicStats').mockResolvedValue(malformed)

    renderPage()

    expect(await screen.findByText(/STATS_CONTRACT_MISMATCH: backend trả 51\/51 lớp/)).toBeTruthy()
  })

  it('exposes /transparency as a public lazy route with a navigation link', async () => {
    vi.spyOn(publicStatsService, 'getPublicStats').mockResolvedValue(statsFixture)
    window.history.pushState({}, '', '/transparency')

    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Minh bạch dữ liệu' })).toBeTruthy()
    const link = screen.getByRole('link', { name: 'Minh bạch dữ liệu' }) as HTMLAnchorElement
    expect(link.pathname).toBe('/transparency')
    expect(link.getAttribute('aria-current')).toBe('page')
  })
})
