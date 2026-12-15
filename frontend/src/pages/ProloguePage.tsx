import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { authApi, heroineApi } from '../api/client'
import StoryPlayer from '../components/StoryPlayer'
import { useAuth } from '../lib/auth'

/** 서하 부장의 "어서 와, 신입!" → 튜토리얼로 */
export default function ProloguePage() {
  const navigate = useNavigate()
  const { refresh } = useAuth()
  const [lines, setLines] = useState<string[] | null>(null)

  useEffect(() => {
    heroineApi.detail('seoha')
      .then((d) => setLines([...d.firstMeetStory, '서하|그럼 첫 번째 책부터 같이 등록해 볼까?']))
      .catch(() => setLines(['서하|어서 와, 신입!']))
  }, [])

  const finish = async () => {
    await authApi.progress({ prologueSeen: true })
    await refresh()
    navigate('/tutorial', { replace: true })
  }

  if (!lines) return <div className="center muted">…</div>
  return <StoryPlayer heroineCode="seoha" lines={lines} onFinish={finish} />
}
