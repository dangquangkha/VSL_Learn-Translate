import { useCallback, useEffect, useRef, useState } from 'react'
import { AppShell } from '../components/layout/AppShell'
import { PublicDatasetSummary } from '../components/transparency/PublicDatasetSummary'
import { PublicDistributions } from '../components/transparency/PublicDistributions'
import { PublicModelEvaluation } from '../components/transparency/PublicModelEvaluation'
import { dateTime } from '../components/transparency/transparencyFormatters'
import { Button } from '../components/ui/Button'
import {
  getPublicStatsError,
  publicStatsService,
  type PublicStats,
  type PublicStatsError,
} from '../services/publicStatsService'
import './TransparencyPage.css'

// EARS[FR-018, FR-026] — Public transparency states never replace unavailable data with zeroes.
export default function TransparencyPage() {
  const [stats, setStats] = useState<PublicStats | null>(null)
  const [error, setError] = useState<PublicStatsError | null>(null)
  const [loading, setLoading] = useState(true)
  const requestRef = useRef<AbortController | null>(null)

  const loadStats = useCallback(async () => {
    requestRef.current?.abort()
    const controller = new AbortController()
    requestRef.current = controller
    setLoading(true)
    try {
      const result = await publicStatsService.getPublicStats({ signal: controller.signal })
      if (!controller.signal.aborted && requestRef.current === controller) {
        setStats(result)
        setError(null)
      }
    } catch (requestError: unknown) {
      if (!controller.signal.aborted && requestRef.current === controller) {
        setError(getPublicStatsError(requestError))
      }
    } finally {
      if (!controller.signal.aborted && requestRef.current === controller) setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadStats()
    return () => {
      requestRef.current?.abort()
      requestRef.current = null
    }
  }, [loadStats])

  const generated = dateTime(stats?.generatedAt)

  return (
    <AppShell>
      <div className="transparency-page">
        <header className="transparency-hero">
          <p className="transparency-hero__eyebrow">Dataset Transparency</p>
          <h1>Minh bạch dữ liệu</h1>
          <p className="transparency-hero__description">
            Các con số dưới đây chỉ tổng hợp dữ liệu được người tham gia đồng ý công bố.
            Không có video webcam, mã participant hay bản ghi cá nhân nào xuất hiện trên trang.
          </p>
          {stats && (
            <p className="transparency-hero__meta">
              Phạm vi <strong>{stats.scope || 'Chưa công bố'}</strong> · tạo lúc{' '}
              <time dateTime={generated.iso}>{generated.label}</time>
            </p>
          )}
        </header>

        {loading && !stats && (
          <div className="transparency-loading" role="status" aria-label="Đang tải số liệu công khai">
            <span className="transparency-skeleton transparency-skeleton--wide" />
            <span className="transparency-skeleton" />
            <p>Đang tải số liệu công khai…</p>
          </div>
        )}

        {error && !stats && !loading && (
          <div className="transparency-error" role="alert">
            <div>
              <strong>{error.code}</strong>
              <p>{error.message}</p>
              {error.correlationId && <small>Mã đối soát: {error.correlationId}</small>}
            </div>
            <Button variant="secondary" size="sm" onClick={() => { void loadStats() }} loading={loading}>
              Thử tải lại số liệu
            </Button>
          </div>
        )}

        {stats && (
          <>
            {error && (
              <div className="transparency-error" role="alert">
                <div><strong>{error.code}</strong><p>{error.message}</p></div>
              </div>
            )}
            <PublicDatasetSummary stats={stats} />
            <PublicDistributions stats={stats} />
            <PublicModelEvaluation stats={stats} />
          </>
        )}
      </div>
    </AppShell>
  )
}
