import type { AdminClipFilters } from '../../../services/adminService'

export interface ReviewFilterInputs {
  signId: string
  participantCode: string
  from: string
  to: string
}

export interface NormalizedReviewFilters {
  filters: AdminClipFilters
  error: null
}

export interface InvalidReviewFilters {
  filters: null
  error: string
}

export const EMPTY_REVIEW_FILTERS: ReviewFilterInputs = {
  signId: '',
  participantCode: '',
  from: '',
  to: '',
}

// EARS[FR-010, FR-017] — Validate optional review filters before requesting a page.
export function normalizeReviewFilters(
  inputs: ReviewFilterInputs,
): NormalizedReviewFilters | InvalidReviewFilters {
  const signIdText = inputs.signId.trim()
  const signId = signIdText === '' ? undefined : Number(signIdText)
  if (signId !== undefined && (!Number.isInteger(signId) || signId <= 0)) {
    return { filters: null, error: 'Sign ID phải là số nguyên dương.' }
  }

  const fromDate = parseLocalDate(inputs.from)
  if (inputs.from && !fromDate) {
    return { filters: null, error: 'Thời điểm bắt đầu không hợp lệ.' }
  }
  const toDate = parseLocalDate(inputs.to)
  if (inputs.to && !toDate) {
    return { filters: null, error: 'Thời điểm kết thúc không hợp lệ.' }
  }
  if (fromDate && toDate && fromDate.getTime() > toDate.getTime()) {
    return { filters: null, error: 'Thời điểm bắt đầu không được sau thời điểm kết thúc.' }
  }

  const filters: AdminClipFilters = {}
  if (signId !== undefined) filters.signId = signId
  const participantCode = inputs.participantCode.trim()
  if (participantCode) filters.participantCode = participantCode
  if (fromDate) filters.from = fromDate.toISOString()
  if (toDate) filters.to = toDate.toISOString()
  return { filters, error: null }
}

function parseLocalDate(value: string): Date | null {
  if (!value) return null
  const parsed = new Date(value)
  return Number.isNaN(parsed.getTime()) ? null : parsed
}
