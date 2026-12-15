import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { authApi, tokenStore } from '../api/client'
import { nextRouteFor, useAuth } from '../lib/auth'

export default function LoginPage() {
  const navigate = useNavigate()
  const { refresh } = useAuth()
  const [mode, setMode] = useState<'login' | 'signup'>('login')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [nickname, setNickname] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const res = mode === 'login'
        ? await authApi.login(email, password)
        : await authApi.signup(email, password, nickname)
      tokenStore.set(res.accessToken)
      const me = await refresh()
      navigate(nextRouteFor(me), { replace: true })
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="login">
      <h1>책 동아리</h1>
      <form onSubmit={submit} className="login-form">
        <input type="email" placeholder="이메일" value={email} onChange={(e) => setEmail(e.target.value)} required />
        <input type="password" placeholder="비밀번호 (8자 이상)" value={password} minLength={8}
               onChange={(e) => setPassword(e.target.value)} required />
        {mode === 'signup' && (
          <input placeholder="닉네임" value={nickname} maxLength={30} onChange={(e) => setNickname(e.target.value)} required />
        )}
        {error && <p className="error">{error}</p>}
        <button className="primary" disabled={busy}>{mode === 'login' ? '로그인' : '가입하고 동아리 들어가기'}</button>
      </form>
      <button className="link" onClick={() => setMode(mode === 'login' ? 'signup' : 'login')}>
        {mode === 'login' ? '처음이에요 → 가입' : '이미 부원이에요 → 로그인'}
      </button>
    </div>
  )
}
