import { useNavigate } from 'react-router-dom'
import { authApi } from '../api/client'
import StoryPlayer from '../components/StoryPlayer'
import { useAuth } from '../lib/auth'
import { getScene } from '../lib/script'

const PROLOGUE = getScene('prologue')

/** 서하 부장의 "어서 와, 신입!" (scripts/prologue.json) → 튜토리얼로 */
export default function ProloguePage() {
  const navigate = useNavigate()
  const { refresh } = useAuth()

  const finish = async () => {
    await authApi.progress({ prologueSeen: true })
    await refresh()
    navigate('/tutorial', { replace: true })
  }

  if (!PROLOGUE) return <div className="center muted">…</div>
  return <StoryPlayer scene={PROLOGUE} onFinish={finish} />
}
