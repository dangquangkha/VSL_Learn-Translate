import { describe, expect, it } from 'vitest'
import { normalizeReviewFilters } from '../src/components/admin/clip-review/clipReviewFilters'

describe('normalizeReviewFilters', () => {
  it('normalizes a positive sign id, participant code and local date range', () => {
    const from = '2026-08-22T10:00'
    const to = '2026-08-23T10:00'

    expect(normalizeReviewFilters({
      signId: '12',
      participantCode: '  P05  ',
      from,
      to,
    })).toEqual({
      filters: {
        signId: 12,
        participantCode: 'P05',
        from: new Date(from).toISOString(),
        to: new Date(to).toISOString(),
      },
      error: null,
    })
  })

  it('rejects non-positive or fractional sign ids', () => {
    expect(normalizeReviewFilters({ signId: '0', participantCode: '', from: '', to: '' }).error)
      .toBe('Sign ID phải là số nguyên dương.')
    expect(normalizeReviewFilters({ signId: '1.5', participantCode: '', from: '', to: '' }).error)
      .toBe('Sign ID phải là số nguyên dương.')
  })

  it('rejects an inverted date range', () => {
    expect(normalizeReviewFilters({
      signId: '',
      participantCode: '',
      from: '2026-08-23T10:00',
      to: '2026-08-22T10:00',
    }).error).toBe('Thời điểm bắt đầu không được sau thời điểm kết thúc.')
  })
})
