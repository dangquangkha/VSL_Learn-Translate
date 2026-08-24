import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { AuthProvider } from './contexts/AuthContext'
import { ProtectedRoute } from './components/layout/ProtectedRoute'
import { lazy, Suspense } from 'react'
import { Spinner } from './components/ui/Spinner'

// EARS[FR-A01, FR-B01] — App root: Router + AuthProvider + lazy routes

// Lazy load pages để giảm initial bundle size
const HomePage      = lazy(() => import('./pages/HomePage'))
const LoginPage     = lazy(() => import('./pages/LoginPage'))
const RegisterPage  = lazy(() => import('./pages/RegisterPage'))
const TranslatePage = lazy(() => import('./pages/TranslatePage'))
const LearnPage     = lazy(() => import('./pages/LearnPage'))
const RecorderPage  = lazy(() => import('./pages/RecorderPage'))
const AdminPage     = lazy(() => import('./pages/AdminPage'))
const TransparencyPage = lazy(() => import('./pages/TransparencyPage'))
const SignDetailPage   = lazy(() => import('./pages/SignDetailPage'))
const PracticePage     = lazy(() => import('./pages/PracticePage'))
const ProgressPage     = lazy(() => import('./pages/ProgressPage'))

function PageLoader() {
  return (
    <div
      style={{
        minHeight: '100vh',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
      }}
    >
      <Spinner size={36} />
    </div>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Suspense fallback={<PageLoader />}>
          <Routes>
            {/* Public routes */}
            <Route path="/"          element={<HomePage />} />
            <Route path="/login"     element={<LoginPage />} />
            <Route path="/register"  element={<RegisterPage />} />
            <Route path="/translate" element={<TranslatePage />} />
            <Route path="/transparency" element={<TransparencyPage />} />

            {/* Chế độ Học — `/learn` và `/learn/:code` CÔNG KHAI (FR-008-04):
                khách chưa đăng nhập vẫn xem được từ vựng, chỉ không thấy tiến độ. */}
            <Route path="/learn" element={<LearnPage />} />

            {/* PHẢI đứng TRƯỚC `/learn/:code`: nếu để sau, "progress" bị khớp
                như một mã ký hiệu và người dùng rơi vào trang chi tiết. */}
            <Route
              path="/learn/progress"
              element={
                <ProtectedRoute>
                  <ProgressPage />
                </ProtectedRoute>
              }
            />
            <Route path="/learn/:code" element={<SignDetailPage />} />
            <Route
              path="/learn/:code/practice"
              element={
                <ProtectedRoute>
                  <PracticePage />
                </ProtectedRoute>
              }
            />

            {/* Protected routes — cần đăng nhập */}
            <Route
              path="/recorder"
              element={
                <ProtectedRoute>
                  <RecorderPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/admin"
              element={
                <ProtectedRoute requiredRole="ADMIN">
                  <AdminPage />
                </ProtectedRoute>
              }
            />

            {/* Fallback */}
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Suspense>
      </AuthProvider>
    </BrowserRouter>
  )
}
