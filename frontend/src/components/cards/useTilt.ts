import { useEffect, useRef } from 'react'

/**
 * 카드 기울이기. 포인터(마우스·손가락) 위치나 폰 기울기로 CSS 변수를 바꿈.
 *  --rx, --ry: 회전 각도 / --px, --py: 빛이 비치는 위치(0~100%) / --hyp: 가운데서 떨어진 정도(0~1)
 * 손을 떼면 천천히 가운데로 돌아오고, idle=true 면 혼자 살짝 흔들려서 홀로가 보이게 함.
 */
export function useTilt<T extends HTMLElement>(opts: { enabled?: boolean; idle?: boolean; strength?: number } = {}) {
  const ref = useRef<T | null>(null)
  const { enabled = true, idle = false, strength = 16 } = opts

  useEffect(() => {
    const el = ref.current
    if (!el || !enabled) return
    let target = { x: 0.5, y: 0.5 }
    const cur = { x: 0.5, y: 0.5 }
    let active = false
    let raf = 0
    let t0 = performance.now()

    const apply = () => {
      const dx = cur.x - 0.5
      const dy = cur.y - 0.5
      el.style.setProperty('--rx', `${(-dy * strength * 2).toFixed(2)}deg`)
      el.style.setProperty('--ry', `${(dx * strength * 2).toFixed(2)}deg`)
      el.style.setProperty('--px', `${(cur.x * 100).toFixed(1)}%`)
      el.style.setProperty('--py', `${(cur.y * 100).toFixed(1)}%`)
      el.style.setProperty('--hyp', Math.min(1, Math.hypot(dx, dy) * 2).toFixed(3))
    }

    const tick = (now: number) => {
      if (!active && idle) {
        const t = (now - t0) / 1000
        target = { x: 0.5 + Math.sin(t * 0.9) * 0.28, y: 0.5 + Math.cos(t * 0.65) * 0.22 }
      } else if (!active) {
        target = { x: 0.5, y: 0.5 }
      }
      const k = active ? 0.22 : 0.06
      cur.x += (target.x - cur.x) * k
      cur.y += (target.y - cur.y) * k
      apply()
      raf = requestAnimationFrame(tick)
    }
    raf = requestAnimationFrame(tick)

    const onMove = (e: PointerEvent) => {
      const r = el.getBoundingClientRect()
      active = true
      target = {
        x: Math.min(1, Math.max(0, (e.clientX - r.left) / r.width)),
        y: Math.min(1, Math.max(0, (e.clientY - r.top) / r.height)),
      }
    }
    const onLeave = () => { active = false; t0 = performance.now() }
    const onOrient = (e: DeviceOrientationEvent) => {
      if (e.beta == null || e.gamma == null) return
      active = true
      // 폰을 대략 45도로 들고 있다고 보고 ±25도 기울기를 0~1 로
      target = {
        x: Math.min(1, Math.max(0, 0.5 + e.gamma / 50)),
        y: Math.min(1, Math.max(0, 0.5 + (e.beta - 45) / 50)),
      }
    }

    el.addEventListener('pointermove', onMove)
    el.addEventListener('pointerdown', onMove)
    el.addEventListener('pointerleave', onLeave)
    el.addEventListener('pointerup', onLeave)
    window.addEventListener('deviceorientation', onOrient)
    return () => {
      cancelAnimationFrame(raf)
      el.removeEventListener('pointermove', onMove)
      el.removeEventListener('pointerdown', onMove)
      el.removeEventListener('pointerleave', onLeave)
      el.removeEventListener('pointerup', onLeave)
      window.removeEventListener('deviceorientation', onOrient)
    }
  }, [enabled, idle, strength])

  return ref
}

/** iOS 는 기울기 센서를 쓰려면 버튼을 눌러 허락을 받아야 함 */
export async function requestTiltPermission(): Promise<boolean> {
  const D = (globalThis as unknown as { DeviceOrientationEvent?: { requestPermission?: () => Promise<string> } })
    .DeviceOrientationEvent
  if (D?.requestPermission) {
    try { return (await D.requestPermission()) === 'granted' } catch { return false }
  }
  return true
}

export function needsTiltPermission(): boolean {
  const D = (globalThis as unknown as { DeviceOrientationEvent?: { requestPermission?: unknown } }).DeviceOrientationEvent
  return typeof D?.requestPermission === 'function'
}
