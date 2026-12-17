import { useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import ServerWakeNotice from '../components/ServerWakeNotice'
import { nextRouteFor, useAuth } from '../lib/auth'

export default function SplashPage() {
  const { me, loading, connectionError, refresh } = useAuth()
  const navigate = useNavigate()

  useEffect(() => {
    if (loading || connectionError) return
    const t = setTimeout(() => navigate(nextRouteFor(me), { replace: true }), 1200)
    return () => clearTimeout(t)
  }, [loading, connectionError, me, navigate])

  return (
    <div className="splash">
      <img src="/assets/icons/icon.svg" alt="" className="splash-logo" />
      <h1>책 동아리</h1>
      <p className="muted">오늘도 한 권</p>
      <ServerWakeNotice active={loading} />
      {!loading && connectionError && (
        <div className="splash-retry" role="alert">
          <p className="error">서버에 연결하지 못했어</p>
          <button className="primary" onClick={() => void refresh()}>다시 시도</button>
        </div>
      )}
    </div>
  )
}
