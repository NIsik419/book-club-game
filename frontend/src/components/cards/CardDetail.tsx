import { useEffect, useState } from 'react'
import type { CardView } from '../../api/types'
import { RARITY_LABEL } from '../../lib/cardData'
import HoloCard from './HoloCard'
import { needsTiltPermission, requestTiltPermission } from './useTilt'

/** 도감에서 카드 한 장 크게 보기. 마우스·손가락으로 끌거나 폰을 기울이면 홀로가 움직임 */
export default function CardDetail({ card, onClose }: { card: CardView; onClose: () => void }) {
  const [askTilt, setAskTilt] = useState(needsTiltPermission())

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div className="card-detail" role="dialog" aria-modal="true" aria-label={card.owned ? (card.title ?? '카드 상세') : '잠긴 카드'} onClick={onClose}>
      <div className="card-detail-inner" onClick={(e) => e.stopPropagation()}>
        <HoloCard card={card} size="lg" tilt={card.owned} idle={false} />
        <div className="card-detail-side">
          {card.owned ? (
            <div className="card-detail-text">
              <span className="reveal-rarity">{card.rarity} · {RARITY_LABEL[card.rarity]}</span>
              <h2>{card.title}</h2>
              {card.quote && <p className="quote">“{card.quote}”</p>}
              {card.unlocks.length > 0 && <p className="muted">같이 열린 것: {card.unlocks.join(', ')}</p>}
            </div>
          ) : (
            <div className="card-detail-text">
              <h2>잠긴 카드</h2>
              <p>호감도 <b>{card.threshold}</b>이 되면 {card.stage}단계 “{card.stageName}” 카드가 나와요.</p>
              {card.unlocks.length > 0 && <p className="muted">같이 열리는 것: {card.unlocks.join(', ')}</p>}
            </div>
          )}
          <div className="row">
            {askTilt && card.owned && (
              <button type="button" onClick={async () => { await requestTiltPermission(); setAskTilt(false) }}>폰 기울이기 켜기</button>
            )}
            <button type="button" className="primary" onClick={onClose}>닫기</button>
          </div>
        </div>
      </div>
    </div>
  )
}
