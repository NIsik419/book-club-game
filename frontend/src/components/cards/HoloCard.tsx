import type { CSSProperties } from 'react'
import type { CardView } from '../../api/types'
import { artFrame, assetUrl, genreColor } from '../../lib/cardData'
import { heroineArtCandidates } from '../HeroineImage'
import { OpenBookIcon } from '../NavIcons'
import { useTilt } from './useTilt'
import '../../styles/cards.css'

interface Props {
  card: CardView
  /** 기울이기 (도감 칸은 끄고, 크게 볼 때 켬) */
  tilt?: boolean
  /** 손 안 대도 혼자 흔들림 (획득 연출용) */
  idle?: boolean
  /** 뒷면 보이기 (획득 연출의 뒤집기 전) */
  back?: boolean
  size?: 'sm' | 'lg'
  onClick?: () => void
}

/**
 * 카드 한 장. R = 빛 반사만, SR = 무지개 포일, SAR = 풀 홀로 + 반짝이 + 금테.
 * 안 가진 카드는 잠긴 뒷면 + "호감도 N" 표시.
 */
export default function HoloCard({ card, tilt = false, idle = false, back = false, size = 'sm', onClick }: Props) {
  const ref = useTilt<HTMLDivElement>({ enabled: tilt, idle, strength: size === 'lg' ? 15 : 10 })
  const color = genreColor(card.heroineCode)
  const locked = !card.owned
  const showBack = back || locked
  const style = { '--genre': color } as CSSProperties
  const cls = `holo-card holo-${size} rarity-${card.rarity.toLowerCase()} ${tilt ? 'tilting' : ''} ${showBack ? 'show-back' : ''} ${locked ? 'locked' : ''}`

  return (
    <div ref={ref} className={cls} style={style} onClick={onClick}
         tabIndex={onClick ? 0 : undefined}
         onKeyDown={onClick ? (e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onClick() } } : undefined}
         role={onClick ? 'button' : undefined} aria-label={locked ? `잠긴 카드, 호감도 ${card.threshold}` : card.title ?? ''}>
      <div className="holo-flip">
      <div className="holo-rot">
        <div className="holo-face holo-front">
          {!locked && <CardArt card={card} />}
          <div className="holo-foil" />
          <div className="holo-sparkle" />
          <div className="holo-glare" />
          <div className="holo-frame" />
          <span className="holo-rarity">{card.rarity}</span>
          {!locked && (
            <div className="holo-caption">
              <small>{card.stage}단계 · {card.stageName}</small>
              <b>{card.title}</b>
              {size === 'lg' && card.quote && <p>“{card.quote}”</p>}
              <span className="holo-name">{card.heroineName}</span>
            </div>
          )}
        </div>
        <div className="holo-face holo-back">
          <div className="holo-back-emblem">
            <span className="holo-emblem-wrap"><OpenBookIcon className="holo-emblem-ic" /></span>
            {locked && <b>호감도 {card.threshold}</b>}
            {locked && <small>{card.stage}단계 · {card.stageName}</small>}
          </div>
          <span className="holo-rarity">{card.rarity}</span>
        </div>
      </div>
      </div>
    </div>
  )
}

function CardArt({ card }: { card: CardView }) {
  const frame = artFrame(card.code, card.art)
  const src = card.art ? assetUrl(card.art) : heroineArtCandidates(card.heroineCode)[0]
  const style: CSSProperties = { objectPosition: frame.pos, transform: `scale(${frame.scale})`, transformOrigin: frame.pos }
  return (
    <div className={`holo-art ${frame.cutout ? 'cutout' : ''}`}>
      <img src={src} alt="" draggable={false} style={style} />
      {!card.art && <span className="holo-temp">그림 준비 중</span>}
    </div>
  )
}
