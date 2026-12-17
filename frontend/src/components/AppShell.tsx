import { Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '../lib/auth'
import BottomNav from './BottomNav'
import PendingCards from './cards/PendingCards'
import ServerWakeNotice from './ServerWakeNotice'

function AuthWait({ loading, connectionError, onRetry }: {
  loading: boolean
  connectionError: boolean
  onRetry: () => void
}) {
  if (loading) {
    return (
      <div className="center auth-wait">
        <p className="muted">불러오는 중…</p>
        <ServerWakeNotice active={loading} />
      </div>
    )
  }
  if (connectionError) {
    return (
      <div className="center auth-wait" role="alert">
        <p className="error">서버에 연결하지 못했어</p>
        <button className="primary" onClick={onRetry}>다시 시도</button>
      </div>
    )
  }
  return null
}

/** 로그인 필요 + 하단 탭이 있는 메인 화면들 */
export default function AppShell() {
  const { me, loading, connectionError, refresh } = useAuth()
  if (!me && (loading || connectionError)) {
    return <AuthWait loading={loading} connectionError={connectionError} onRetry={() => void refresh()} />
  }
  if (!me) return <Navigate to="/login" replace />
  return (
    <div className="shell">
      <main className="shell-main">
        <Outlet />
      </main>
      <BottomNav />
      {/* 호감도 단계를 넘어 새로 받은 카드가 있으면 어느 화면에서든 획득 연출 */}
      <PendingCards />
    </div>
  )
}

/** 로그인은 필요하지만 하단 탭 없는 화면 (프롤로그, 튜토리얼) */
export function RequireAuth({ children }: { children: React.ReactNode }) {
  const { me, loading, connectionError, refresh } = useAuth()
  if (!me && (loading || connectionError)) {
    return <AuthWait loading={loading} connectionError={connectionError} onRetry={() => void refresh()} />
  }
  if (!me) return <Navigate to="/login" replace />
  return <>{children}</>
}
