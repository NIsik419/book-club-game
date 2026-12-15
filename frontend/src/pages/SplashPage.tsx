import { useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { nextRouteFor, useAuth } from '../lib/auth'

export default function SplashPage() {
  const { me, loading } = useAuth()
  const navigate = useNavigate()

  useEffect(() => {
    if (loading) return
    const t = setTimeout(() => navigate(nextRouteFor(me), { replace: true }), 1200)
    return () => clearTimeout(t)
  }, [loading, me, navigate])

  return (
    <div className="splash">
      <img src="/assets/icons/icon.svg" alt="" className="splash-logo" />
      <h1>책 동아리</h1>
      <p className="muted">오늘도 한 권</p>
    </div>
  )
}
