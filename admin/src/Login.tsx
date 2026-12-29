import { useState } from 'react'
import { login } from './api'
import type { AuthUser } from './api'
import { Button, ErrorBox, Icon, TextInput } from './ui'

export default function LoginPage({ onLogin }: { onLogin: (user: AuthUser) => void }) {
  const [loginValue, setLoginValue] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(null)
    setLoading(true)
    try {
      const user = await login(loginValue, password)
      onLogin(user)
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="login-screen">
      <form className="login-card" onSubmit={submit}>
        <div className="brand login-brand">
          <span className="brand-mark"><Icon name="logo" /></span>
          <div>
            <div className="brand-name">VisitsRecording</div>
            <div className="brand-sub">Плазма Динамика</div>
          </div>
        </div>
        <h1>Вход</h1>
        <p className="muted">Сотрудников создаёт администратор</p>

        <ErrorBox error={error} />

        <label>Логин
          <TextInput value={loginValue} onChange={(e) => setLoginValue(e.target.value)} autoFocus required autoComplete="username" />
        </label>
        <label>Пароль
          <TextInput type="password" value={password} onChange={(e) => setPassword(e.target.value)} required autoComplete="current-password" />
        </label>

        <Button type="submit" disabled={loading}>{loading ? 'Вход…' : 'Войти'}</Button>
      </form>
    </div>
  )
}
