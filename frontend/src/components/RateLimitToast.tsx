import { useCallback, useEffect, useState } from 'react'
import { subscribeRateLimit, type RateLimitEvent } from '../api/client'

/** 429 응답의 retryAfterSec 동안 버튼을 비활성화하기 위한 카운트다운 훅 */
export function useCooldown() {
  const [seconds, setSeconds] = useState(0)

  const start = useCallback((sec: number) => {
    const next = Math.max(1, Math.ceil(sec))
    setSeconds((prev) => Math.max(prev, next))
  }, [])

  useEffect(() => {
    if (seconds <= 0) return
    const id = window.setInterval(() => {
      setSeconds((prev) => (prev <= 1 ? 0 : prev - 1))
    }, 1000)
    return () => window.clearInterval(id)
  }, [seconds > 0])

  return { cooldown: seconds, startCooldown: start }
}

/** HTTP 429(LLM_BUSY / RATE_LIMITED) 발생 시 화면 상단에 안내 토스트 표시 */
export default function RateLimitToast() {
  const [event, setEvent] = useState<RateLimitEvent | null>(null)
  const { cooldown, startCooldown } = useCooldown()

  useEffect(() => {
    return subscribeRateLimit((evt) => {
      setEvent(evt)
      startCooldown(evt.retryAfterSec)
    })
  }, [startCooldown])

  useEffect(() => {
    if (cooldown === 0 && event) {
      setEvent(null)
    }
  }, [cooldown, event])

  if (!event || cooldown <= 0) return null

  return (
    <div className="rate-toast" role="status" aria-live="polite">
      <span>{event.message}</span>
      <b>{cooldown}초 뒤 다시 시도</b>
    </div>
  )
}
