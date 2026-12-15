import { useEffect, useState } from 'react'

interface Props {
  label: string
  color: string
  score: number
  threshold: number
  /** 있으면 from → score 로 차오르는 애니메이션 */
  from?: number
  compact?: boolean
}

export default function ScoreBar({ label, color, score, threshold, from, compact }: Props) {
  const [value, setValue] = useState(from ?? score)

  useEffect(() => {
    if (from === undefined) {
      setValue(score)
      return
    }
    setValue(from)
    const start = performance.now()
    const duration = 900
    let raf = 0
    const tick = (now: number) => {
      const t = Math.min(1, (now - start) / duration)
      setValue(Math.round(from + (score - from) * (1 - Math.pow(1 - t, 3))))
      if (t < 1) raf = requestAnimationFrame(tick)
    }
    const delay = setTimeout(() => (raf = requestAnimationFrame(tick)), 300)
    return () => { clearTimeout(delay); cancelAnimationFrame(raf) }
  }, [from, score])

  const pct = Math.min(100, (value / threshold) * 100)
  return (
    <div className={`score-bar ${compact ? 'compact' : ''}`}>
      <div className="score-bar-head">
        <span>{label}</span>
        <span className="score-num">{value} / {threshold}</span>
      </div>
      <div className="score-track">
        <div className="score-fill" style={{ width: `${pct}%`, background: color }} />
      </div>
    </div>
  )
}
