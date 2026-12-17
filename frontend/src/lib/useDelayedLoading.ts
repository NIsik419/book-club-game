import { useEffect, useState } from 'react'

/** 빠른 응답(캐시·데모 등)에서 "불러오는 중…" 깜빡임을 막기 위해 delayMs 이후에만 true 반환 */
export function useDelayedLoading(loading: boolean, delayMs = 180): boolean {
  const [show, setShow] = useState(false)
  useEffect(() => {
    if (!loading) {
      setShow(false)
      return
    }
    const id = window.setTimeout(() => setShow(true), delayMs)
    return () => window.clearTimeout(id)
  }, [loading, delayMs])
  return loading && show
}
