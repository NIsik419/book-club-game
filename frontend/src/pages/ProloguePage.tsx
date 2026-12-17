import { useState } from 'react'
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
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const finish = async () => {
    if (saving) return
    setSaving(true)
    setError(null)
    try {
      await authApi.progress({ prologueSeen: true })
      await refresh()
      navigate('/tutorial', { replace: true })
    } catch (err) {
      setError((err as Error).message || '진행을 저장하지 못했어요. 다시 시도해 줘요.')
    } finally {
      setSaving(false)
    }
  }

  if (error) {
    return (
      <div className="soft-fallback" role="alert">
        <div className="soft-fallback-card">
          <p className="error">{error}</p>
          <button className="primary" disabled={saving} onClick={() => void finish()}>
            {saving ? '저장 중…' : '다시 시도'}
          </button>
        </div>
      </div>
    )
  }

  if (!PROLOGUE) return <div className="center muted">…</div>
  return <StoryPlayer scene={PROLOGUE} onFinish={finish} />
}
