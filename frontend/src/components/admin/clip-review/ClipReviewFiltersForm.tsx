import type { FormEvent } from 'react'
import { Button } from '../../ui/Button'
import type { ReviewFilterInputs } from './clipReviewFilters'

interface ClipReviewFiltersFormProps {
  inputs: ReviewFilterInputs
  error: string | null
  loading: boolean
  onChange: (next: ReviewFilterInputs) => void
  onApply: () => void
  onClear: () => void
}

// EARS[FR-010, FR-017] — ADMIN may combine every optional queue filter.
export function ClipReviewFiltersForm({
  inputs,
  error,
  loading,
  onChange,
  onApply,
  onClear,
}: ClipReviewFiltersFormProps) {
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    onApply()
  }

  return (
    <form className="review-filters" onSubmit={submit} aria-describedby={error ? 'review-filter-error' : undefined}>
      <label className="field">
        <span className="field__label">Sign ID</span>
        <input
          className="field__input"
          type="number"
          min="1"
          step="1"
          inputMode="numeric"
          value={inputs.signId}
          onChange={(event) => onChange({ ...inputs, signId: event.target.value })}
          placeholder="Ví dụ: 12"
        />
      </label>
      <label className="field">
        <span className="field__label">Mã người quay</span>
        <input
          className="field__input"
          type="text"
          value={inputs.participantCode}
          onChange={(event) => onChange({ ...inputs, participantCode: event.target.value })}
          placeholder="Ví dụ: P05"
          autoComplete="off"
        />
      </label>
      <label className="field">
        <span className="field__label">Từ thời điểm</span>
        <input
          className="field__input"
          type="datetime-local"
          value={inputs.from}
          onChange={(event) => onChange({ ...inputs, from: event.target.value })}
        />
      </label>
      <label className="field">
        <span className="field__label">Đến thời điểm</span>
        <input
          className="field__input"
          type="datetime-local"
          value={inputs.to}
          onChange={(event) => onChange({ ...inputs, to: event.target.value })}
        />
      </label>
      <div className="review-filters__actions">
        <Button type="submit" size="sm" loading={loading}>Áp dụng bộ lọc</Button>
        <Button type="button" size="sm" variant="secondary" onClick={onClear} disabled={loading}>Xóa bộ lọc</Button>
      </div>
      {error && <p className="form-error review-filters__error" id="review-filter-error" role="alert">{error}</p>}
    </form>
  )
}
