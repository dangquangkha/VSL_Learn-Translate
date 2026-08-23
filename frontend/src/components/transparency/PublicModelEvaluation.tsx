import type {
  ActiveModelEvaluation,
  MetadataAccuracy,
  PublicStats,
} from '../../services/publicStatsService'
import {
  axisLabel,
  decimal,
  integer,
  megabytes,
  percent,
  UNPUBLISHED,
} from './transparencyFormatters'

function EvaluationMetric({ label, value, detail }: { label: string; value: string; detail?: string }) {
  return (
    <article className="transparency-evaluation-metric" aria-label={label}>
      <span>{label}</span>
      <strong>{value}</strong>
      {detail && <small>{detail}</small>}
    </article>
  )
}

function decimalWithUnit(value: unknown, unit: string): string {
  const formatted = decimal(value)
  return formatted === UNPUBLISHED ? formatted : `${formatted} ${unit}`
}

function statusMessage(status: string): string {
  const messages: Record<string, string> = {
    AVAILABLE: 'Toàn bộ benchmark đủ consent công bố.',
    PARTIAL_PUBLISH_CONSENT: 'Một phần benchmark bị giữ lại do consent công bố.',
    NO_PUBLISHABLE_TEST_METRICS: 'Không có benchmark theo người đủ consent để công bố.',
    NO_ACTIVE_MODEL: 'Chưa có model active để công bố kết quả đánh giá.',
  }
  return messages[status] ?? 'Trạng thái đánh giá chưa được công bố.'
}

function AccuracyByMetadata({ evaluation }: { evaluation: ActiveModelEvaluation }) {
  const entries = Object.entries(evaluation.accuracyByMetadata ?? {})
  if (entries.length === 0) return <p className="transparency-empty">Chưa có accuracy theo metadata.</p>

  return (
    <div className="transparency-accuracy-grid">
      {entries.map(([axis, values]) => (
        <article key={axis}>
          <h4>{axisLabel(axis)}</h4>
          <ul>
            {(Array.isArray(values) ? values as MetadataAccuracy[] : []).map((entry) => (
              <li key={entry.key}>
                <span>{entry.key}</span>
                <strong>{percent(entry.accuracy)}</strong>
                <small>{integer(entry.sampleCount)} mẫu</small>
              </li>
            ))}
          </ul>
        </article>
      ))}
    </div>
  )
}

// EARS[FR-014, FR-018] — Public aliases and nullable metrics preserve consent and unknown states.
export function PublicModelEvaluation({ stats }: { stats: PublicStats }) {
  const evaluation = stats.activeModelEvaluation
  const status = typeof stats.modelEvaluationStatus === 'string'
    ? stats.modelEvaluationStatus
    : 'UNKNOWN'

  return (
    <section className="transparency-section" aria-labelledby="evaluation-heading">
      <div className="transparency-section__heading">
        <p>Model đang hoạt động</p>
        <h2 id="evaluation-heading">Đánh giá công khai</h2>
      </div>

      <div className="transparency-evaluation-status" data-status={status}>
        <strong>{status}</strong>
        <span>{statusMessage(status)}</span>
        <small>
          {integer(stats.publishedTestSubjectCount)} người được công bố ·{' '}
          {integer(stats.withheldTestSubjectCount)} người được giữ lại
        </small>
      </div>

      {evaluation === null || typeof evaluation !== 'object' ? (
        <p className="transparency-empty transparency-empty--panel">
          Chưa có dữ liệu đánh giá chi tiết để hiển thị.
        </p>
      ) : (
        <>
          <div className="transparency-model-heading">
            <div><span>Phiên bản model</span><strong>{evaluation.semver || 'Chưa công bố'}</strong></div>
            <div><span>Quantization</span><strong>{evaluation.quantization || 'Chưa công bố'}</strong></div>
          </div>

          <div className="transparency-evaluation-grid">
            <EvaluationMetric label="Top-1 Test A" value={percent(evaluation.top1AccuracyTestA)} />
            <EvaluationMetric label="Top-3 Test A" value={percent(evaluation.top3AccuracyTestA)} />
            <EvaluationMetric label="Top-1 Test B" value={percent(evaluation.top1AccuracyTestB)} />
            <EvaluationMetric label="Top-3 Test B" value={percent(evaluation.top3AccuracyTestB)} />
            <EvaluationMetric label="Độ trễ trình duyệt" value={decimalWithUnit(evaluation.browserLatencyMs, 'ms')} />
            <EvaluationMetric
              label="Thông lượng dự đoán"
              value={decimalWithUnit(evaluation.throughputPredictionsPerSecond, 'dự đoán/giây')}
            />
            <EvaluationMetric label="Kích thước model" value={megabytes(evaluation.modelSizeBytes)} />
            <EvaluationMetric label="Golden samples" value={integer(evaluation.goldenSampleCount)} />
            <EvaluationMetric label="Max logit diff" value={decimal(evaluation.goldenMaxLogitDiff, 6)} detail="Gate yêu cầu < 0,001" />
          </div>

          <div className="transparency-evaluation-columns">
            <article className="transparency-panel">
              <h3>Accuracy theo người (alias công khai)</h3>
              {(evaluation.perSubjectAccuracy ?? []).length === 0 ? (
                <p className="transparency-empty">Chưa có benchmark theo người được công bố.</p>
              ) : (
                <div className="transparency-table-wrap">
                  <table>
                    <thead><tr><th>Alias</th><th>Split</th><th>Top-1</th><th>Top-3</th><th>Mẫu</th></tr></thead>
                    <tbody>
                      {evaluation.perSubjectAccuracy.map((entry) => (
                        <tr key={`${entry.split}-${entry.evaluationAlias}`}>
                          <th scope="row">{entry.evaluationAlias}</th>
                          <td>{entry.split}</td>
                          <td>{percent(entry.top1Accuracy)}</td>
                          <td>{percent(entry.top3Accuracy)}</td>
                          <td>{integer(entry.sampleCount)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </article>

            <article className="transparency-panel">
              <h3>Accuracy theo metadata</h3>
              <AccuracyByMetadata evaluation={evaluation} />
            </article>
          </div>

          <article className="transparency-limitations">
            <h3>Giới hạn đã biết</h3>
            {(evaluation.knownLimitations ?? []).length === 0 ? (
              <p className="transparency-empty">Chưa có giới hạn được công bố.</p>
            ) : (
              <ul>{evaluation.knownLimitations.map((limitation) => <li key={limitation}>{limitation}</li>)}</ul>
            )}
          </article>
        </>
      )}
    </section>
  )
}
