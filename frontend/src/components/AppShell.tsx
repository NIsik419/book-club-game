import { Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '../lib/auth'
import BottomNav from './BottomNav'
import PendingCards from './cards/PendingCards'

/** 로그인 필요 + 하단 탭이 있는 메인 화면들 */
export default function AppShell() {
  const { me, loading } = useAuth()
  if (loading) return <div className="center muted">불러오는 중…</div>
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
  const { me, loading } = useAuth()
  if (loading) return <div className="center muted">불러오는 중…</div>
  if (!me) return <Navigate to="/login" replace />
  return <>{children}</>
}
