import { Badge } from '../../ui/Badge'
import type { JsonValue } from '../../../services/adminService'

interface ClipQualitySignalsProps {
  metrics: JsonValue
}

const integrityChecks = [
  ['objectExists', 'Landmark object'],
  ['parseable', 'Đọc được VSLM'],
  ['frameCountMatches', 'Khớp frame count'],
  ['timestampsMonotonic', 'Timestamp tăng dần'],
  ['trajectoryAvailable', 'Có quỹ đạo cổ tay'],
] as const

// EARS[FR-008, FR-017] — Surface persisted quality evidence without inferring a new decision.
export function ClipQualitySignals({ metrics }: ClipQualitySignalsProps) {
  const detectorVersion = readPath(metrics, 'detectorVersion')
  const statisticalCheck = readPath(metrics, 'statistical', 'statisticalCheck')
  const referenceCount = readPath(metrics, 'statistical', 'referenceCount')
  const durationZScore = readPath(metrics, 'statistical', 'durationZScore')
  const trajectoryZScore = readPath(metrics, 'statistical', 'trajectoryZScore')

  return (
    <div className="quality-signals">
      <div className="quality-signals__heading">
        <strong>Tín hiệu quality</strong>
        <span>{typeof detectorVersion === 'string' ? detectorVersion : 'Chưa có detector version'}</span>
      </div>
      <ul className="quality-signals__checks">
        {integrityChecks.map(([key, label]) => {
          const value = readPath(metrics, 'integrity', key)
          const passed = value === true
          const failed = value === false
          return (
            <li key={key}>
              <span>{label}</span>
              <Badge variant={passed ? 'success' : failed ? 'error' : 'muted'}>
                {passed ? 'Đạt' : failed ? 'Không khớp' : 'Chưa có'}
              </Badge>
            </li>
          )
        })}
      </ul>
      <dl className="quality-signals__stats">
        <div><dt>Statistical check</dt><dd>{textValue(statisticalCheck)}</dd></div>
        <div><dt>Reference clips</dt><dd>{numberValue(referenceCount)}</dd></div>
        <div><dt>Duration |z|</dt><dd>{numberValue(durationZScore)}</dd></div>
        <div><dt>Trajectory |z|</dt><dd>{numberValue(trajectoryZScore)}</dd></div>
      </dl>
    </div>
  )
}

function readPath(value: JsonValue, ...path: string[]): JsonValue | undefined {
  let current: JsonValue | undefined = value
  for (const key of path) {
    if (!isJsonObject(current)) return undefined
    current = current[key]
  }
  return current
}

function isJsonObject(value: JsonValue | undefined): value is { [key: string]: JsonValue } {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function textValue(value: JsonValue | undefined): string {
  return typeof value === 'string' && value ? value : '—'
}

function numberValue(value: JsonValue | undefined): string {
  return typeof value === 'number' && Number.isFinite(value)
    ? value.toLocaleString('vi-VN', { maximumFractionDigits: 2 })
    : '—'
}
