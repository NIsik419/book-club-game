import { useState } from 'react'
import type { CSSProperties } from 'react'
import type { CardCollection as Collection, CardView } from '../../api/types'
import { genreColor } from '../../lib/cardData'
import CardDetail from './CardDetail'
import HoloCard from './HoloCard'

/** 도감 본문 (페이지와 시험 페이지가 같이 씀). 부원 탭 → 단계 진행 막대 → 카드 5칸 */
export default function CardCollection({ data, initial }: { data: Collection; initial?: string }) {
  const first = initial ?? data.heroines.find((h) => h.unlocked)?.heroineCode ?? data.heroines[0]?.heroineCode
  const [sel, setSel] = useState(first)
  const [open, setOpen] = useState<CardView | null>(null)
  const group = data.heroines.find((h) => h.heroineCode === sel) ?? data.heroines[0]
  if (!group) return <p className="muted">카드가 아직 없어요.</p>

  const prev = [0, 10, 25, 45, 70, 100][group.stage]
  const pct = group.nextThreshold == null ? 100
    : Math.round(((group.affection - prev) / (group.nextThreshold - prev)) * 100)

  return (
    <div className="card-collection" style={{ '--genre': genreColor(group.heroineCode) } as CSSProperties}>
      <p className="muted center-text">모은 카드 {data.owned} / {data.total}</p>
      <div className="card-tabs">
        {data.heroines.map((h) => {
          const n = h.cards.filter((c) => c.owned).length
          const fresh = h.cards.some((c) => c.isNew)
          return (
            <button key={h.heroineCode} className={`card-tab ${h.heroineCode === group.heroineCode ? 'on' : ''}`}
                    style={{ '--genre': genreColor(h.heroineCode) } as CSSProperties}
                    onClick={() => setSel(h.heroineCode)}>
              {h.unlocked ? h.heroineName : '???'} <small>{n}/5</small>{fresh && <i className="dot" />}
            </button>
          )
        })}
      </div>

      {group.unlocked ? (
        <div className="stage-bar">
          <div className="stage-bar-top">
            <b>{group.stage}단계 · {group.stageName}</b>
            <span>호감도 {group.affection}{group.nextThreshold != null && ` / ${group.nextThreshold}`}</span>
          </div>
          <div className="stage-track"><i style={{ width: `${Math.max(0, Math.min(100, pct))}%` }} /></div>
          <div className="stage-pips">
            {[10, 25, 45, 70, 100].map((t, i) => (
              <span key={t} className={group.affection >= t ? 'done' : ''}>{i + 1}</span>
            ))}
          </div>
        </div>
      ) : (
        <p className="muted center-text">아직 합류하지 않은 부원이에요.</p>
      )}

      <div className="card-grid">
        {group.cards.map((c) => (
          <div key={c.code} className="card-cell">
            <HoloCard card={c} onClick={() => setOpen(c)} />
            {c.isNew && <span className="new-badge">NEW</span>}
          </div>
        ))}
      </div>

      {open && <CardDetail card={open} onClose={() => setOpen(null)} />}
    </div>
  )
}
