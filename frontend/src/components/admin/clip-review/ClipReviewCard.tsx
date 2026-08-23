import { useState } from 'react'
import { Badge } from '../../ui/Badge'
import { Button } from '../../ui/Button'
import type { AdminClip, ClipReviewDecision } from '../../../services/adminService'
import { ClipQualitySignals } from './ClipQualitySignals'

interface ClipReviewCardProps {
  clip: AdminClip
  busy: boolean
  onReview: (id: number, decision: ClipReviewDecision, reason?: string) => Promise<boolean>
  onRefresh: () => void
}

type ReviewMode = 'ACCEPTED' | 'REJECTED' | null

// EARS[FR-011, FR-017, FR-027] — Require an explicit, accessible confirmation for each terminal review.
export function ClipReviewCard({ clip, busy, onReview, onRefresh }: ClipReviewCardProps) {
  const [mode, setMode] = useState<ReviewMode>(null)
  const [reason, setReason] = useState('')
  const [reasonError, setReasonError] = useState<string | null>(null)
  const [videoError, setVideoError] = useState(false)

  async function accept() {
    if (await onReview(clip.id, 'ACCEPTED')) setMode(null)
  }

  async function reject() {
    const normalized = reason.trim()
    if (!normalized) {
      setReasonError('Hãy ghi lý do trước khi loại clip.')
      return
    }
    setReasonError(null)
    if (await onReview(clip.id, 'REJECTED', normalized)) {
      setMode(null)
      setReason('')
    }
  }

  function cancel() {
    setMode(null)
    setReason('')
    setReasonError(null)
  }

  return (
    <article className="review-card" aria-labelledby={`review-clip-${clip.id}`}>
      <div className="review-card__video-panel">
        {clip.videoUrl ? (
          <video
            className="review-card__video"
            aria-label={`Video clip ${clip.id}`}
            controls
            preload="metadata"
            src={clip.videoUrl}
            onError={() => setVideoError(true)}
          />
        ) : (
          <div className="review-card__video-fallback" role="status">Clip không có video URL.</div>
        )}
        <p className="review-card__expiry">
          URL video hết hạn: <time dateTime={clip.videoUrlExpiresAt ?? undefined}>{formatDate(clip.videoUrlExpiresAt)}</time>
        </p>
        {videoError && (
          <div className="review-card__video-error" role="alert">
            <span>Không tải được video hoặc URL đã hết hạn.</span>
            <button type="button" className="link-button" onClick={onRefresh}>Lấy URL mới</button>
          </div>
        )}
      </div>

      <div className="review-card__content">
        <header className="review-card__header">
          <div>
            <p className="section-heading__eyebrow">Clip #{clip.id}</p>
            <h3 id={`review-clip-${clip.id}`}>{clip.sign}</h3>
          </div>
          <Badge variant="warning">NEEDS_REVIEW</Badge>
        </header>

        <dl className="review-card__metadata">
          <div><dt>Sign ID</dt><dd>{clip.signId}</dd></div>
          <div><dt>Người quay</dt><dd>{clip.participantCode}</dd></div>
          <div><dt>Số frame</dt><dd>{clip.frameCount ?? '—'}</dd></div>
          <div><dt>Tạo lúc</dt><dd><time dateTime={clip.createdAt}>{formatDate(clip.createdAt)}</time></dd></div>
        </dl>

        <ClipQualitySignals metrics={clip.qualityMetrics} />

        {mode === null && (
          <div className="review-card__actions">
            <Button
              type="button"
              size="sm"
              variant="secondary"
              disabled={busy}
              aria-label={`Chấp nhận clip ${clip.id}`}
              onClick={() => setMode('ACCEPTED')}
            >
              Chấp nhận
            </Button>
            <Button
              type="button"
              size="sm"
              variant="danger"
              disabled={busy}
              aria-label={`Loại clip ${clip.id}`}
              onClick={() => setMode('REJECTED')}
            >
              Loại clip
            </Button>
          </div>
        )}

        {mode === 'ACCEPTED' && (
          <div className="review-confirmation" role="group" aria-label={`Xác nhận quyết định clip ${clip.id}`}>
            <p>Đánh dấu clip đạt kiểm tra chất lượng? Consent vẫn là cổng riêng khi export dữ liệu huấn luyện.</p>
            <div className="review-confirmation__actions">
              <Button
                type="button"
                size="sm"
                loading={busy}
                aria-label={`Xác nhận chấp nhận clip ${clip.id}`}
                onClick={() => { void accept() }}
              >
                Xác nhận chấp nhận
              </Button>
              <Button type="button" size="sm" variant="secondary" disabled={busy} onClick={cancel}>Hủy</Button>
            </div>
          </div>
        )}

        {mode === 'REJECTED' && (
          <div className="review-confirmation review-confirmation--danger">
            <label className="field" htmlFor={`rejection-reason-${clip.id}`}>
              <span className="field__label">Lý do loại <span>*</span></span>
              <textarea
                className="field__input review-confirmation__reason"
                id={`rejection-reason-${clip.id}`}
                aria-label={`Lý do loại clip ${clip.id}`}
                value={reason}
                maxLength={512}
                onChange={(event) => {
                  setReason(event.target.value)
                  if (event.target.value.trim()) setReasonError(null)
                }}
                placeholder="Nêu lỗi quan sát được để có thể đối soát."
              />
            </label>
            <div className="review-confirmation__counter">{reason.length} / 512</div>
            {reasonError && <p className="form-error" role="alert">{reasonError}</p>}
            <div className="review-confirmation__actions">
              <Button
                type="button"
                size="sm"
                variant="danger"
                loading={busy}
                disabled={!reason.trim()}
                aria-label={`Xác nhận loại clip ${clip.id}`}
                onClick={() => { void reject() }}
              >
                Xác nhận loại
              </Button>
              <Button type="button" size="sm" variant="secondary" disabled={busy} onClick={cancel}>Hủy</Button>
            </div>
          </div>
        )}
      </div>
    </article>
  )
}

function formatDate(value: string | null): string {
  if (!value) return 'Không có'
  const parsed = new Date(value)
  if (Number.isNaN(parsed.getTime())) return 'Không hợp lệ'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(parsed)
}
