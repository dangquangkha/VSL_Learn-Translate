import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '../../hooks/useAuth'
import { Button } from '../ui/Button'
import './Navbar.css'

// EARS[FR-A01] — Top navigation bar: logo + links + auth state

const NAV_LINKS = [
  { to: '/translate', label: '🤙 Dịch', auth: false },
  { to: '/transparency', label: 'Minh bạch dữ liệu', auth: false },
  { to: '/learn',     label: '📚 Học',  auth: true  },
  { to: '/recorder',  label: '🎥 Ghi',  auth: true  },
]

export function Navbar() {
  const { user, isAuthenticated, logout } = useAuth()
  const { pathname } = useLocation()

  return (
    <nav className="navbar">
      {/* Logo */}
      <Link to="/" className="navbar__brand">
        VSL<span className="navbar__brand-detail"> Learn &amp; Translate</span>
      </Link>

      {/* Nav links */}
      <div className="navbar__links">
        {NAV_LINKS.filter((l) => !l.auth || isAuthenticated).map((link) => {
          const active = pathname.startsWith(link.to)
          return (
            <Link
              key={link.to}
              to={link.to}
              className={`navbar__link${active ? ' navbar__link--active' : ''}`}
              aria-current={active ? 'page' : undefined}
            >
              {link.label}
            </Link>
          )
        })}
        {isAuthenticated && user?.role === 'ADMIN' && (
          <Link
            to="/admin"
            className={`navbar__link${pathname.startsWith('/admin') ? ' navbar__link--active' : ''}`}
            aria-current={pathname.startsWith('/admin') ? 'page' : undefined}
          >
            ⚙️ Admin
          </Link>
        )}
      </div>

      {/* Auth */}
      <div className="navbar__auth">
        {isAuthenticated ? (
          <>
            <span className="navbar__user">{user?.displayName ?? user?.email}</span>
            <Button variant="secondary" size="sm" onClick={logout}>
              Đăng xuất
            </Button>
          </>
        ) : (
          <>
            <Link to="/login">
              <Button variant="ghost" size="sm">Đăng nhập</Button>
            </Link>
            <Link to="/register">
              <Button variant="primary" size="sm">Đăng ký</Button>
            </Link>
          </>
        )}
      </div>
    </nav>
  )
}
