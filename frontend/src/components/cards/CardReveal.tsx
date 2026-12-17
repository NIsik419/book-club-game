import { useEffect, useState } from 'react'
import type { CSSProperties } from 'react'
import type { CardView } from '../../api/types'
import { genreColor, RARITY_LABEL } from '../../lib/cardData'
import { josa } from '../../lib/unlockData'
import { UnlockIcon } from '../NavIcons'
import HoloCard from './HoloCard'

type Phase = 'charge' | 'flip' | 'show'

interface Props {
  cards: CardView[]
  /** 카드 하나를 다 보여 줬을 때 (본 표시용) */
  onSeen?: (card: CardView) => void
  onDone: () => void
}

/**
 * 카드 획득 연출. 빛이 모임 → 뒷면 카드가 날아와 뒤집힘 → 앞면 + 문구.
 * 등급이 높을수록 모이는 시간이 길고, SAR 은 화면이 번쩍이고 빛줄기가 돎.
 * 화면을 누르면 다음 단계로 넘어가고, 여러 장이면 차례로 보여 줌.
 */
export default function CardReveal({ cards, onSeen, onDone }: Props) {
  const [idx, setIdx] = useState(0)
  const [phase, setPhase] = useState<Phase>('charge')
  const card = cards[idx]

  useEffect(() => {
    if (!card) return
    setPhase('charge')
    const charge = card.rarity === 'SAR' ? 1700 : card.rarity === 'SR' ? 1150 : 800
    const a = setTimeout(() => setPhase('flip'), charge)
    const b = setTimeout(() => setPhase('show'), charge + 750)
    return () => { clearTimeout(a); clearTimeout(b) }
  }, [card])

  useEffect(() => {
    if (card && phase === 'show') onSeen?.(card)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [phase, card?.code])

  if (!card) return null
  const name = card.heroineName ?? '부원'

  const next = () => {
    if (phase !== 'show') { setPhase('show'); return }
    if (idx + 1 < cards.length) setIdx(idx + 1)
    else onDone()
  }

  return (
    <div className={`card-reveal phase-${phase} reveal-${card.rarity.toLowerCase()}`}
         style={{ '--genre': genreColor(card.heroineCode) } as CSSProperties} onClick={next}>
      <div className="reveal-rays" />
      <div className="reveal-glow" />
      {card.rarity === 'SAR' && <div className="reveal-flash" />}
      <div className="reveal-sparks">{Array.from({ length: 14 }, (_, i) => <i key={i} style={{ '--i': i } as CSSProperties} />)}</div>

      <div className="reveal-card" onClick={(e) => phase === 'show' && e.stopPropagation()}>
        <HoloCard card={card} size="lg" tilt={phase === 'show'} idle back={phase === 'charge'} />
      </div>

      <div className="reveal-text">
        <span className="reveal-rarity">{card.rarity} · {RARITY_LABEL[card.rarity]}</span>
        <h2>{card.title}</h2>
        <p>{name}{josa(name, '과', '와')} <b>{card.stageName}</b>{josa(card.stageName, '이', '가')} 됐어요</p>
        {card.unlocks.length > 0 && (
          <ul className="reveal-unlocks">{card.unlocks.map((u) => <li key={u}><UnlockIcon /> {u}</li>)}</ul>
        )}
        <small className="reveal-next">{idx + 1 < cards.length ? `카드 밖을 누르면 다음 카드 (${idx + 1}/${cards.length})` : '카드 밖을 누르면 닫혀요'}</small>
      </div>
    </div>
  )
}
