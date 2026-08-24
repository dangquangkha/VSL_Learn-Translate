import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { AppShell } from '../components/layout/AppShell'
import { Button } from '../components/ui/Button'
import { Spinner } from '../components/ui/Spinner'
import { getSignDetail, type SignDetail } from '../services/learningService'
import { playSkeleton, readVslmFile } from '@shared/landmarks'

function SkeletonCanvas({
  filePath,
  speed = 1,
}: {
  filePath: string
  speed?: number
}) {
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const playerHandleRef = useRef<{ stop: () => void } | null>(null)
  const [dangTai, setDangTai] = useState(true)
  const [loi, setLoi] = useState<string | null>(null)

  useEffect(() => {
    // Canvas PHAI luon co mat trong cay DOM. Neu an no sau co `dangTai` thi
    // canvasRef.current la null, effect thoat ngay o dong duoi va khong bao gio
    // tat co tai -> khung xuong khong bao gio phat. Xem AC-03.
    const canvas = canvasRef.current
    if (!canvas) return

    let daHuy = false
    const tai = async () => {
      try {
        setDangTai(true)
        setLoi(null)
        const response = await fetch(filePath)
        const buffer = await response.arrayBuffer()
        const doc = readVslmFile(buffer)
        if (daHuy) return
        playerHandleRef.current?.stop()
        playerHandleRef.current = playSkeleton({
          canvas,
          frames: doc.frames,
          speed,
          mirror: false,
        })
      } catch {
        if (!daHuy) setLoi('Không đọc được video mẫu')
      } finally {
        if (!daHuy) setDangTai(false)
      }
    }

    tai()

    return () => {
      daHuy = true
      playerHandleRef.current?.stop()
    }
  }, [filePath, speed])

  return (
    <div style={{ position: 'relative', width: 600, maxWidth: '100%' }}>
      <canvas
        ref={canvasRef}
        width={600}
        height={450}
        style={{ display: 'block', width: '100%' }}
      />
      {dangTai && (
        <div
          style={{
            position: 'absolute',
            inset: 0,
            display: 'flex',
            justifyContent: 'center',
            alignItems: 'center',
          }}
        >
          <Spinner />
        </div>
      )}
      {loi && <p style={{ color: '#b00020', margin: '8px 0 0' }}>{loi}</p>}
    </div>
  )
}

export default function SignDetailPage() {
  const { code } = useParams<{ code: string }>()
  const [sign, setSign] = useState<SignDetail | null>(null)
  const [loading, setLoading] = useState(true)
  const [speed, setSpeed] = useState(1)

  useEffect(() => {
    if (!code) return

    const load = async () => {
      try {
        setLoading(true)
        const detail = await getSignDetail(code)
        setSign(detail)
      } finally {
        setLoading(false)
      }
    }

    load()
  }, [code])

  if (loading) {
    return (
      <AppShell>
        <div style={{ display: 'flex', justifyContent: 'center', padding: '80px 16px' }}>
          <Spinner />
        </div>
      </AppShell>
    )
  }

  if (!sign) {
    return (
      <AppShell>
        <div style={{ padding: '24px', textAlign: 'center', color: '#888' }}>
          Không tìm thấy ký hiệu
        </div>
      </AppShell>
    )
  }

  return (
    <AppShell>
      <div style={{ padding: '24px', maxWidth: 600, margin: '0 auto' }}>
        <h1 style={{ fontSize: 28, fontWeight: 700, marginBottom: 8 }}>
          {sign.displayNameVi}
        </h1>

        <p style={{ color: '#666', fontSize: 14, marginBottom: 24 }}>
          {sign.topic}
        </p>

        {/* Lối vào màn luyện tập. Route này được bọc ProtectedRoute, nên khách
            chưa đăng nhập bấm vào sẽ được đưa tới /login (spec §2, bảng vai trò). */}
        <Link
          to={`/learn/${sign.code}/practice`}
          style={{
            display: 'inline-block',
            marginBottom: 24,
            padding: '10px 20px',
            borderRadius: 6,
            background: '#1a73e8',
            color: '#fff',
            fontWeight: 600,
            textDecoration: 'none',
          }}
        >
          Luyện tập ký hiệu này
        </Link>

        <div style={{ marginBottom: 32 }}>
          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 12 }}>
            <h2 style={{ fontSize: 16, fontWeight: 600, margin: 0 }}>Video mẫu</h2>
            {sign.referenceClipPath && (
              <div style={{ display: 'flex', gap: 8 }}>
                <Button
                  size="sm"
                  variant={speed === 1 ? 'primary' : 'secondary'}
                  onClick={() => setSpeed(1)}
                >
                  1×
                </Button>
                <Button
                  size="sm"
                  variant={speed === 0.5 ? 'primary' : 'secondary'}
                  onClick={() => setSpeed(0.5)}
                >
                  0,5×
                </Button>
              </div>
            )}
          </div>

          {sign.referenceClipPath ? (
            <div style={{ border: '1px solid #ddd', borderRadius: '8px', overflow: 'hidden', backgroundColor: '#f5f5f5' }}>
              <SkeletonCanvas filePath={sign.referenceClipPath} speed={speed} />
            </div>
          ) : (
            <div style={{ padding: '32px', backgroundColor: '#fafafa', borderRadius: '8px', textAlign: 'center' }}>
              <p style={{ color: '#666', marginBottom: 12 }}>
                Chưa có video mẫu
              </p>
              <a
                href="https://qipedc.moet.gov.vn"
                target="_blank"
                rel="noopener noreferrer"
                style={{ color: '#1976d2', textDecoration: 'none', fontSize: 14 }}
              >
                Xem trong từ điển QIPEDC →
              </a>
            </div>
          )}
        </div>

        <div style={{ marginBottom: 32 }}>
          <h2 style={{ fontSize: 16, fontWeight: 600, marginBottom: 12 }}>Mô tả</h2>
          {sign.descriptionVi ? (
            <p style={{ color: '#333', lineHeight: 1.6 }}>
              {sign.descriptionVi}
            </p>
          ) : (
            <p style={{ color: '#888', fontStyle: 'italic' }}>
              Chưa có mô tả được người thạo VSL xác minh
            </p>
          )}
        </div>

        <div>
          <h2 style={{ fontSize: 16, fontWeight: 600, marginBottom: 12 }}>Nguồn</h2>
          <p style={{ color: '#333', marginBottom: 8 }}>
            Nguồn: <strong>{sign.dictionarySource}</strong>
          </p>
          <a
            href="https://qipedc.moet.gov.vn"
            target="_blank"
            rel="noopener noreferrer"
            style={{ color: '#1976d2', textDecoration: 'none' }}
          >
            Truy cập từ điển QIPEDC →
          </a>
        </div>
      </div>
    </AppShell>
  )
}
