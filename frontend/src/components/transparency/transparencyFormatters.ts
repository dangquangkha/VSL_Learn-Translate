export const UNPUBLISHED = 'Chưa công bố'

export function finiteNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null
}

export function integer(value: unknown): string {
  const numeric = finiteNumber(value)
  return numeric === null ? UNPUBLISHED : Math.round(numeric).toLocaleString('vi-VN')
}

export function decimal(value: unknown, maximumFractionDigits = 1): string {
  const numeric = finiteNumber(value)
  return numeric === null
    ? UNPUBLISHED
    : numeric.toLocaleString('vi-VN', { maximumFractionDigits })
}

export function percent(value: unknown): string {
  const numeric = finiteNumber(value)
  return numeric === null ? UNPUBLISHED : `${(numeric * 100).toFixed(1)}%`
}

export function megabytes(value: unknown): string {
  const numeric = finiteNumber(value)
  return numeric === null ? UNPUBLISHED : `${(numeric / 1_048_576).toFixed(2)} MiB`
}

export function dateTime(value: unknown): { label: string; iso?: string } {
  if (typeof value !== 'string') return { label: UNPUBLISHED }
  const parsed = new Date(value)
  if (Number.isNaN(parsed.getTime())) return { label: UNPUBLISHED }
  return {
    label: new Intl.DateTimeFormat('vi-VN', {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      timeZoneName: 'short',
    }).format(parsed),
    iso: value,
  }
}

export function axisLabel(axis: string): string {
  const labels: Record<string, string> = {
    region: 'Khu vực',
    handedness: 'Tay thuận',
    knowsVsl: 'Đã biết VSL',
    ageGroup: 'Nhóm tuổi',
  }
  return labels[axis] ?? axis
}
