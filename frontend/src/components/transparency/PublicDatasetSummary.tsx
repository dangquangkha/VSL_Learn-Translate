import type { PublicStats } from '../../services/publicStatsService'
import { decimal, integer, percent } from './transparencyFormatters'

interface PublicDatasetSummaryProps {
  stats: PublicStats
}

function Metric({ label, value, detail }: { label: string; value: string; detail: string }) {
  return (
    <article className="transparency-metric" aria-label={label}>
      <span>{label}</span>
      <strong>{value}</strong>
      <small>{detail}</small>
    </article>
  )
}

// EARS[FR-013, FR-018] — Definitions are displayed beside their consent-scoped values.
export function PublicDatasetSummary({ stats }: PublicDatasetSummaryProps) {
  return (
    <section className="transparency-section" aria-labelledby="public-overview-heading">
      <div className="transparency-section__heading">
        <p>Tổng quan công khai</p>
        <h2 id="public-overview-heading">Bộ dữ liệu được phép công bố</h2>
      </div>

      <div className="transparency-metric-grid">
        <Metric
          label="Tổng clips trong phạm vi công khai"
          value={integer(stats.totalClips)}
          detail="Bao gồm mọi trạng thái quality"
        />
        <Metric
          label="Clips đã chấp nhận"
          value={integer(stats.acceptedClips)}
          detail={`${integer(stats.needsReviewClips)} cần duyệt · ${integer(stats.pendingClips)} đang chờ`}
        />
        <Metric
          label="Clips bị từ chối"
          value={integer(stats.rejectedClips)}
          detail="Mẫu số của rejectionRate chỉ gồm accepted + rejected"
        />
        <Metric
          label="Người đóng góp công khai"
          value={integer(stats.totalContributors)}
          detail="Có ít nhất một clip đã chấp nhận"
        />
        <Metric
          label="Số lớp"
          value={integer(stats.totalClasses)}
          detail="Gồm cả lớp kỹ thuật idle"
        />
        <Metric
          label="Trung bình clips trên người đóng góp"
          value={decimal(stats.averageClipsPerContributor)}
          detail="Trung bình clips trên mỗi người đóng góp = clips đã chấp nhận / số người đóng góp công khai."
        />
        <Metric
          label="Tỷ lệ từ chối"
          value={percent(stats.rejectionRate)}
          detail="Tỷ lệ từ chối = clips bị từ chối / (clips đã chấp nhận + clips bị từ chối)."
        />
      </div>

      <p className="transparency-consent-note">
        Chỉ participant có consent hiệu lực <code>publish_dataset = true</code> mới được tính.
        Trang này không hiển thị clip, session, object key hay mã participant nội bộ.
      </p>
    </section>
  )
}
