import { useEffect, useState } from 'react'
import { IS_DEMO } from '../demo/demoMode'

export type WakeStage = 'none' | 'waking' | 'still-waking'

const WAKING_DELAY_MS = 3_000
const STILL_WAKING_DELAY_MS = 20_000

/**
 * API 요청이 길어질 때(Render 무료 호스팅 슬립 해제 등) 3초·20초 단계 안내 상태를 돌려주는 공용 훅.
 * /demo 모드에서는 절대 표시하지 않는다.
 */
export function useSlowWake(active: boolean): WakeStage {
  const [stage, setStage] = useState<WakeStage>('none')

  useEffect(() => {
    if (!active || IS_DEMO) {
      setStage('none')
      return
    }
    setStage('none')
    const t1 = window.setTimeout(() => setStage('waking'), WAKING_DELAY_MS)
    const t2 = window.setTimeout(() => setStage('still-waking'), STILL_WAKING_DELAY_MS)
    return () => {
      window.clearTimeout(t1)
      window.clearTimeout(t2)
    }
  }, [active])

  return active && !IS_DEMO ? stage : 'none'
}

interface Props {
  active: boolean
  compact?: boolean
}

/** 3초 이상 걸리는 요청에서 보여주는 공용 깨어남 안내 */
export default function ServerWakeNotice({ active, compact = false }: Props) {
  const stage = useSlowWake(active)
  if (stage === 'none') return null

  const text = stage === 'still-waking'
    ? '조금만 더 기다려줘. 서버가 깨어나는 중이야'
    : '부원들이 동아리방 문 여는 중…'

  return (
    <div className={`wake-notice${compact ? ' compact' : ''}`} role="status" aria-live="polite">
      <span className="wake-dots" aria-hidden><i /><i /><i /></span>
      <span>{text}</span>
    </div>
  )
}
