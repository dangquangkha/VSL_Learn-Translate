import { useEffect, useState } from 'react'
import { AppShell } from '../components/layout/AppShell'
import { Spinner } from '../components/ui/Spinner'
import { getProgress, type SignProgress, type RecentAttempt } from '../services/learningService'

export default function ProgressPage() {
  const [streakDays, setStreakDays] = useState(0)
  const [perSign, setPerSign] = useState<SignProgress[]>([])
  const [recentAttempts, setRecentAttempts] = useState<RecentAttempt[]>([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const load = async () => {
      try {
        setLoading(true)
        const data = await getProgress()
        setStreakDays(data.streakDays)
        setPerSign(data.perSign)
        setRecentAttempts(data.recentAttempts)
      } finally {
        setLoading(false)
      }
    }

    load()
  }, [])

  if (loading) {
    return (
      <AppShell>
        <div style={{ display: 'flex', justifyContent: 'center', padding: '80px 16px' }}>
          <Spinner />
        </div>
      </AppShell>
    )
  }

  // Tìm ký hiệu tới hạn
  const dueSigns = perSign.filter((s) => s.isDue)

  // Chuyển đổi Verdict sang tiếng Việt
  function verdictText(v: string): string {
    switch (v) {
      case 'PASS':
        return '✓ Đạt'
      case 'NEAR':
        return '~ Gần đúng'
      case 'FAIL':
        return '✗ Chưa đúng'
      default:
        return v
    }
  }

  return (
    <AppShell>
      <div style={{ padding: '24px', maxWidth: 800, margin: '0 auto' }}>
        <h1 style={{ fontSize: 28, fontWeight: 700, marginBottom: 32 }}>Tiến độ học tập</h1>

        {/* Chuỗi ngày luyện liên tiếp */}
        <div style={{ marginBottom: 32 }}>
          <h2 style={{ fontSize: 18, fontWeight: 600, marginBottom: 12, color: '#555' }}>
            Chuỗi ngày liên tiếp
          </h2>
          <div style={{
            fontSize: 48,
            fontWeight: 700,
            color: '#1976d2',
            textAlign: 'center',
            padding: '24px',
            backgroundColor: '#f5f5f5',
            borderRadius: '8px',
          }}>
            {streakDays} ngày
          </div>
        </div>

        {/* Danh sách ký hiệu tới hạn */}
        <div style={{ marginBottom: 32 }}>
          <h2 style={{ fontSize: 18, fontWeight: 600, marginBottom: 12, color: '#555' }}>
            Tới hạn ôn tập ({dueSigns.length})
          </h2>
          {dueSigns.length === 0 ? (
            <p style={{ color: '#999', fontStyle: 'italic' }}>
              Không có ký hiệu nào tới hạn ôn luyện. Tiếp tục học!
            </p>
          ) : (
            <div style={{ display: 'grid', gap: 12 }}>
              {dueSigns.map((sign) => (
                <div
                  key={sign.code}
                  style={{
                    padding: '16px',
                    backgroundColor: '#fff3cd',
                    border: '1px solid #ffc107',
                    borderRadius: '8px',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div>
                      <div style={{ fontWeight: 600, marginBottom: 4 }}>
                        Bậc {sign.leitnerBox}/5
                      </div>
                      <div style={{ fontSize: 14, color: '#666' }}>
                        Tới hạn lúc: {new Date(sign.dueAt).toLocaleString('vi-VN')}
                      </div>
                    </div>
                    <div style={{ textAlign: 'right', fontSize: 14 }}>
                      <div>Lần cuối: {sign.lastScore} điểm</div>
                      <div style={{ color: '#666' }}>Tổng: {sign.totalAttempts} lần</div>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Lịch sử luyện tập gần đây */}
        <div>
          <h2 style={{ fontSize: 18, fontWeight: 600, marginBottom: 12, color: '#555' }}>
            Lịch sử luyện tập
          </h2>
          {recentAttempts.length === 0 ? (
            <p style={{ color: '#999', fontStyle: 'italic' }}>
              Chưa có luyện tập nào
            </p>
          ) : (
            <div style={{ display: 'grid', gap: 8 }}>
              {recentAttempts.map((attempt, idx) => (
                <div
                  key={idx}
                  style={{
                    padding: '12px',
                    backgroundColor: '#f9f9f9',
                    border: '1px solid #e0e0e0',
                    borderRadius: '4px',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    fontSize: 14,
                  }}
                >
                  <div>
                    <div style={{ fontWeight: 500 }}>
                      {attempt.code}
                    </div>
                    <div style={{ color: '#666', fontSize: 12 }}>
                      {new Date(attempt.createdAt).toLocaleString('vi-VN')}
                    </div>
                  </div>
                  <div style={{ textAlign: 'right' }}>
                    <div style={{ fontWeight: 600, fontSize: 16 }}>
                      {attempt.score}
                    </div>
                    <div style={{
                      fontSize: 12,
                      color: attempt.verdict === 'PASS' ? '#4caf50' : attempt.verdict === 'NEAR' ? '#ff9800' : '#f44336',
                    }}>
                      {verdictText(attempt.verdict)}
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </AppShell>
  )
}
