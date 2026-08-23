import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { AdminIcon } from '../AdminIcon'
import { SectionHeading } from '../AdminMetricCard'
import { Button } from '../../ui/Button'
import {
  adminService,
  getAdminApiError,
  type AdminApiError,
  type AdminClipFilters,
  type AdminClipPage,
  type ClipReviewDecision,
} from '../../../services/adminService'
import { ClipReviewCard } from './ClipReviewCard'
import { ClipReviewFiltersForm } from './ClipReviewFiltersForm'
import {
  EMPTY_REVIEW_FILTERS,
  normalizeReviewFilters,
  type ReviewFilterInputs,
} from './clipReviewFilters'
import './ClipReviewQueue.css'

const REVIEW_PAGE_SIZE = 6

interface QueueNotice {
  tone: 'success' | 'info'
  message: string
}

// EARS[FR-010, FR-011, FR-017, FR-027] — ADMIN clip review queue.
export function ClipReviewQueue() {
  const [inputs, setInputs] = useState<ReviewFilterInputs>({ ...EMPTY_REVIEW_FILTERS })
  const [filters, setFilters] = useState<AdminClipFilters>({})
  const [page, setPage] = useState(0)
  const [result, setResult] = useState<AdminClipPage | null>(null)
  const [loading, setLoading] = useState(true)
  const [listError, setListError] = useState<AdminApiError | null>(null)
  const [reviewError, setReviewError] = useState<AdminApiError | null>(null)
  const [filterError, setFilterError] = useState<string | null>(null)
  const [reviewingId, setReviewingId] = useState<number | null>(null)
  const [notice, setNotice] = useState<QueueNotice | null>(null)

  const loadPage = useCallback(async (
    targetPage: number,
    targetFilters: AdminClipFilters,
    signal?: AbortSignal,
  ) => {
    setLoading(true)
    try {
      const next = await adminService.getReviewQueue(
        targetFilters,
        targetPage,
        REVIEW_PAGE_SIZE,
        { signal },
      )
      if (!signal?.aborted) {
        setResult(next)
        setListError(null)
      }
    } catch (error: unknown) {
      if (!signal?.aborted) {
        setListError(getAdminApiError(error, 'Không tải được hàng đợi duyệt clip.'))
      }
    } finally {
      if (!signal?.aborted) setLoading(false)
    }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    void loadPage(page, filters, controller.signal)
    return () => controller.abort()
  }, [filters, loadPage, page])

  function applyFilters() {
    const normalized = normalizeReviewFilters(inputs)
    if (normalized.filters === null) {
      setFilterError(normalized.error)
      return
    }
    setFilterError(null)
    setPage(0)
    setFilters(normalized.filters)
  }

  function clearFilters() {
    setInputs({ ...EMPTY_REVIEW_FILTERS })
    setFilterError(null)
    setPage(0)
    setFilters({})
  }

  async function review(
    clipId: number,
    decision: ClipReviewDecision,
    reason?: string,
  ): Promise<boolean> {
    setReviewingId(clipId)
    setReviewError(null)
    setNotice(null)
    try {
      await adminService.reviewClip(clipId, decision, reason)
      setNotice({
        tone: 'success',
        message: decision === 'ACCEPTED'
          ? `Đã chấp nhận clip #${clipId}.`
          : `Đã loại clip #${clipId}.`,
      })
      const targetPage = result?.content.length === 1 && page > 0 ? page - 1 : page
      if (targetPage !== page) setPage(targetPage)
      else await loadPage(targetPage, filters)
      return true
    } catch (error: unknown) {
      setReviewError(getAdminApiError(error, 'Không lưu được quyết định duyệt clip.'))
      return false
    } finally {
      setReviewingId(null)
    }
  }

  const totalElements = result?.totalElements ?? 0
  const totalPages = result?.totalPages ?? 0

  return (
    <section className="clip-review-queue" aria-labelledby="clip-review-heading" aria-busy={loading}>
      <div className="clip-review-queue__heading">
        <SectionHeading
          id="clip-review-heading"
          eyebrow="FR-D01 · P5-5"
          title="Hàng đợi duyệt clip"
          action={(
            <button
              className="icon-button"
              type="button"
              onClick={() => { void loadPage(page, filters) }}
              disabled={loading}
              aria-label="Làm mới hàng đợi duyệt clip"
            >
              <AdminIcon name="refresh" size={18} />
              <span>{loading ? 'Đang tải…' : 'Làm mới'}</span>
            </button>
          )}
        />
        <p className="section-caption">
          Chỉ hiển thị trạng thái <strong>NEEDS_REVIEW</strong> · {totalElements.toLocaleString('vi-VN')} clip.
          URL video private có hạn 15 phút và được cấp lại khi làm mới.
        </p>
      </div>

      <ClipReviewFiltersForm
        inputs={inputs}
        error={filterError}
        loading={loading}
        onChange={setInputs}
        onApply={applyFilters}
        onClear={clearFilters}
      />

      {notice && <div className={`review-queue-notice review-queue-notice--${notice.tone}`} role="status">{notice.message}</div>}
      {reviewError && <ReviewErrorBanner error={reviewError} />}

      {listError ? (
        <ReviewErrorBanner
          error={listError}
          action={<Button size="sm" variant="secondary" onClick={() => { void loadPage(page, filters) }}>Thử lại</Button>}
        />
      ) : loading && !result ? (
        <div className="review-queue-loading" role="status">Đang tải clip cần duyệt…</div>
      ) : (result?.content ?? []).length === 0 ? (
        <div className="review-queue-empty">
          <strong>Chưa có clip nào cần duyệt.</strong>
          <span>Thử thay đổi bộ lọc hoặc làm mới để lấy URL mới.</span>
        </div>
      ) : (
        <div className="review-card-list">
          {result?.content.map((clip) => (
            <ClipReviewCard
              key={clip.id}
              clip={clip}
              busy={reviewingId === clip.id}
              onReview={review}
              onRefresh={() => { void loadPage(page, filters) }}
            />
          ))}
        </div>
      )}

      {totalPages > 1 && (
        <nav className="pagination" aria-label="Phân trang hàng đợi duyệt clip">
          <button
            className="pagination__button"
            type="button"
            onClick={() => setPage((current) => Math.max(0, current - 1))}
            disabled={page === 0 || loading}
          >
            Trước
          </button>
          <span aria-live="polite">Trang {page + 1} / {totalPages}</span>
          <button
            className="pagination__button"
            type="button"
            onClick={() => setPage((current) => current + 1)}
            disabled={page + 1 >= totalPages || loading}
          >
            Sau
          </button>
        </nav>
      )}
    </section>
  )
}

function ReviewErrorBanner({ error, action }: { error: AdminApiError; action?: ReactNode }) {
  return (
    <div className="admin-notice admin-notice--error review-queue-error" role="alert">
      <div>
        <strong>{error.code}</strong>
        <p>{error.message}</p>
        {error.correlationId && <small>Mã đối soát: {error.correlationId}</small>}
      </div>
      {action}
    </div>
  )
}
