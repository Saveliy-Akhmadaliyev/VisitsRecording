import { useEffect, useState } from 'react'
import DashboardPage from './pages/Dashboard'
import UsersPage from './pages/Users'
import LocationsPage from './pages/Locations'
import TemplatesPage from './pages/Templates'
import VisitsPage from './pages/Visits'
import LoginPage from './Login'
import { getStoredUser, logout, setOnUnauthorized } from './api'
import type { AuthUser } from './api'
import { Icon, Avatar } from './ui'
import type { IconName } from './ui'

type Tab = 'dashboard' | 'visits' | 'templates' | 'locations' | 'users'

const TABS: { id: Tab; label: string; icon: IconName }[] = [
  { id: 'dashboard', label: 'Дашборд', icon: 'dashboard' },
  { id: 'visits', label: 'Визиты', icon: 'visits' },
  { id: 'templates', label: 'Шаблоны', icon: 'templates' },
  { id: 'locations', label: 'Объекты', icon: 'locations' },
  { id: 'users', label: 'Персонал', icon: 'users' },
]

// Навигация — простые вкладки без react-router (минимальность намеренная).
export default function App() {
  const [tab, setTab] = useState<Tab>('dashboard')
  const [user, setUser] = useState<AuthUser | null>(() => getStoredUser())

  // 401 на любом запросе -> сброс сессии -> экран входа.
  useEffect(() => {
    setOnUnauthorized(() => setUser(null))
    return () => setOnUnauthorized(null)
  }, [])

  if (!user) {
    return <LoginPage onLogin={setUser} />
  }

  const handleLogout = () => {
    logout()
    setUser(null)
  }

  return (
    <div className="app">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-mark"><Icon name="logo" /></span>
          <div>
            <div className="brand-name">VisitsRecording</div>
            <div className="brand-sub">Плазма Динамика</div>
          </div>
        </div>

        <nav className="nav">
          <div className="nav-label">Меню</div>
          {TABS.map((t) => (
            <button
              key={t.id}
              className={tab === t.id ? 'nav-item active' : 'nav-item'}
              onClick={() => setTab(t.id)}
            >
              <Icon name={t.icon} />
              {t.label}
            </button>
          ))}
        </nav>

        <div className="sidebar-foot">
          <Avatar name={user.fullName} />
          <div>
            <div className="who">{user.fullName}</div>
            <div className="role">{user.role === 'ADMIN' ? 'Администратор' : 'Инспектор'}</div>
          </div>
          <button
            className="btn ghost"
            onClick={handleLogout}
            title="Выйти"
            style={{ marginLeft: 'auto', color: 'var(--sidebar-text)' }}
          >
            <Icon name="logout" />
          </button>
        </div>
      </aside>

      <main className="content">
        <div className="content-inner">
          {tab === 'dashboard' && <DashboardPage />}
          {tab === 'visits' && <VisitsPage />}
          {tab === 'templates' && <TemplatesPage />}
          {tab === 'locations' && <LocationsPage />}
          {tab === 'users' && <UsersPage />}
        </div>
      </main>
    </div>
  )
}
