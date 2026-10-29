import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { AppShell } from '../components/layout/AppShell'
import { Badge } from '../components/ui/Badge'
import { Spinner } from '../components/ui/Spinner'
import { useAuth } from '../hooks/useAuth'
import {
  getSigns,
  getProgress,
  trangThaiCuaKyHieu,
  type TopicGroup,
  type SignProgress,
} from '../services/learningService'

export default function LearnPage() {
  const navigate = useNavigate()
  const { isAuthenticated } = useAuth()

  const [topics, setTopics] = useState<TopicGroup[]>([])
  const [progress, setProgress] = useState<SignProgress[] | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const load = async () => {
      try {
        setLoading(true)
        const topicsData = await getSigns()
        setTopics(topicsData)

        if (isAuthenticated) {
          const progressData = await getProgress()
          setProgress(progressData.perSign)
        }
      } finally {
        setLoading(false)
      }
    }

    load()
  }, [isAuthenticated])

  if (loading) {
    return (
      <AppShell>
        <div style={{ display: 'flex', justifyContent: 'center', padding: '80px 16px' }}>
          <Spinner />
        </div>
      </AppShell>
    )
  }

  return (
    <AppShell>
      <div style={{ padding: '24px' }}>
        <h1 style={{ fontSize: 24, fontWeight: 700, marginBottom: 24 }}>Chế độ Học</h1>

        {topics.map((group) => (
          <div key={group.topic} style={{ marginBottom: 32 }}>
            <h2 style={{ fontSize: 18, fontWeight: 600, marginBottom: 12, color: '#555' }}>
              {group.topic}
            </h2>

            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(140px, 1fr))', gap: 12 }}>
              {group.signs.map((sign) => {
                const trangThai = trangThaiCuaKyHieu(sign.code, progress)

                return (
                  <div
                    key={sign.code}
                    onClick={() => navigate(`/learn/${sign.code}`)}
                    style={{
                      padding: '16px',
                      border: '1px solid #ddd',
                      borderRadius: '8px',
                      cursor: 'pointer',
                      transition: 'all 0.2s',
                      backgroundColor: '#fff',
                      minHeight: '100px',
                      display: 'flex',
                      flexDirection: 'column',
                      justifyContent: 'space-between',
                    }}
                    onMouseEnter={(e) => {
                      e.currentTarget.style.borderColor = '#1976d2'
                      e.currentTarget.style.boxShadow = '0 2px 8px rgba(25, 118, 210, 0.12)'
                    }}
                    onMouseLeave={(e) => {
                      e.currentTarget.style.borderColor = '#ddd'
                      e.currentTarget.style.boxShadow = 'none'
                    }}
                  >
                    <div>
                      <h3 style={{ margin: '0 0 8px', fontSize: 16, fontWeight: 600 }}>
                        {sign.displayNameVi}
                      </h3>
                    </div>

                    <div>
                      {isAuthenticated && trangThai.loai !== 'chua-hoc' && (
                        <Badge
                          variant={trangThai.loai === 'toi-han' ? 'error' : 'info'}
                          style={{ fontSize: 12 }}
                        >
                          {trangThai.loai === 'toi-han'
                            ? `Tới hạn`
                            : `Bậc ${trangThai.bac}/5`}
                        </Badge>
                      )}
                    </div>
                  </div>
                )
              })}
            </div>
          </div>
        ))}
      </div>
    </AppShell>
  )
}
