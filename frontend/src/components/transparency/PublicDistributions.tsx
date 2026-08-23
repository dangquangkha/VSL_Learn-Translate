import { useMemo } from 'react'
import { LABELS, TOTAL_CLASSES } from '../../generated/labels'
import type {
  ClassCount,
  DistributionCount,
  PublicStats,
} from '../../services/publicStatsService'
import { axisLabel, finiteNumber, integer } from './transparencyFormatters'

const AXES = ['region', 'handedness', 'knowsVsl', 'ageGroup'] as const

function safeArray<T>(value: unknown): T[] {
  return Array.isArray(value) ? value as T[] : []
}

function maximum(values: Array<{ count: unknown }>): number {
  return Math.max(
    1,
    ...values.map((entry) => finiteNumber(entry.count)).filter((value): value is number => value !== null),
  )
}

function matchesCanonicalCatalog(values: ClassCount[]): boolean {
  return values.length === TOTAL_CLASSES && values.every((entry, index) => {
    const expected = LABELS[index]
    return Boolean(entry)
      && entry.labelId === expected.id
      && entry.code === expected.code
  })
}

function MetadataCard({ axis, values }: { axis: string; values: DistributionCount[] }) {
  const max = maximum(values)
  return (
    <article className="transparency-metadata-card">
      <h3>{axisLabel(axis)}</h3>
      {values.length === 0 ? (
        <p className="transparency-empty">Chưa có dữ liệu công bố.</p>
      ) : (
        <ul>
          {values.map((entry) => {
            const count = finiteNumber(entry.count)
            return (
              <li key={entry.key}>
                <div><span>{entry.key}</span><strong>{integer(entry.count)}</strong></div>
                {count !== null && (
                  <progress
                    value={count}
                    max={max}
                    aria-label={`${axisLabel(axis)} ${entry.key}: ${integer(count)} người`}
                  />
                )}
              </li>
            )
          })}
        </ul>
      )}
    </article>
  )
}

// EARS[FR-013, FR-014, FR-018] — Render only server-provided aggregates; never synthesize missing zeroes.
export function PublicDistributions({ stats }: { stats: PublicStats }) {
  const classes = safeArray<ClassCount>(stats.clipsPerClass)
  const maxClassCount = useMemo(() => maximum(classes), [classes])
  const completeCatalog = finiteNumber(stats.totalClasses) === TOTAL_CLASSES
    && matchesCanonicalCatalog(classes)

  return (
    <section className="transparency-section" aria-labelledby="distribution-heading">
      <div className="transparency-section__heading">
        <p>Phân bố aggregate</p>
        <h2 id="distribution-heading">Dữ liệu theo lớp và metadata</h2>
      </div>

      <div className="transparency-distribution-layout">
        <article className="transparency-panel transparency-class-panel">
          <div className="transparency-panel__heading">
            <h3>Clips đã chấp nhận theo lớp</h3>
            <p className={completeCatalog ? 'transparency-contract-ok' : 'transparency-contract-warning'} role={completeCatalog ? 'status' : 'alert'}>
              {completeCatalog
                ? 'Đủ 51/51 lớp từ catalog công khai.'
                : `STATS_CONTRACT_MISMATCH: backend trả ${classes.length}/${TOTAL_CLASSES} lớp hoặc sai catalog; không tự điền số liệu thiếu.`}
            </p>
          </div>

          {classes.length === 0 ? (
            <p className="transparency-empty">Chưa có phân bố lớp được công bố.</p>
          ) : (
            <div className="transparency-class-list" role="list" aria-label="Clips theo lớp">
              {classes.map((entry, index) => {
                const count = finiteNumber(entry.count)
                return (
                  <div className="transparency-class-row" role="listitem" key={`${entry.labelId}-${entry.code}-${index}`}>
                    <div><span title={entry.code}>{entry.code}</span><strong>{integer(entry.count)}</strong></div>
                    {count !== null && (
                      <progress
                        value={count}
                        max={maxClassCount}
                        aria-label={`${entry.code}: ${integer(count)} clips`}
                      />
                    )}
                  </div>
                )
              })}
            </div>
          )}
        </article>

        <div className="transparency-metadata-grid" aria-label="Phân bố metadata người đóng góp">
          {AXES.map((axis) => (
            <MetadataCard
              key={axis}
              axis={axis}
              values={safeArray<DistributionCount>(stats.metadataDistribution?.[axis])}
            />
          ))}
        </div>
      </div>
    </section>
  )
}
