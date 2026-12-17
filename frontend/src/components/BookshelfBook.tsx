import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import type { GenreScore, HeroineState } from '../api/types'
import HeroineImage from './HeroineImage'
import ScoreBar from './ScoreBar'

const PER_PAGE = 4

interface Props {
  heroines: HeroineState[]
  scores: GenreScore[]
  onClose: () => void
}

type Flip = 'next' | 'prev' | null

/**
 * 로비 책장을 누르면 열리는 두 쪽짜리 책.
 * 왼쪽: 부원 명부 (잠긴 부원은 실루엣 + 장르 힌트) / 오른쪽: 그 부원들 장르 점수 막대.
 * 넘김은 CSS 3D: 넘어가는 종이(leaf) 한 장의 앞면 = 지금 쪽, 뒷면 = 다음 쪽.
 */
export default function BookshelfBook({ heroines, scores, onClose }: Props) {
  const navigate = useNavigate()
  const spreads = Math.max(1, Math.ceil(heroines.length / PER_PAGE))
  const [index, setIndex] = useState(0)
  const [flip, setFlip] = useState<Flip>(null)

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  const group = (i: number) => heroines.slice(i * PER_PAGE, (i + 1) * PER_PAGE)

  const renderLeft = (i: number) => (
    <div className="book-page-inner">
      <h3 className="book-page-title">부원 명부<small>{i + 1} / {spreads}</small></h3>
      <ul className="roster">
        {group(i).map((h) => (
          <li key={h.code} className={`roster-item ${h.unlocked ? '' : 'locked'}`} onClick={(e) => e.stopPropagation()}>
            {h.unlocked ? (
              <button
                type="button"
                className="roster-btn"
                onClick={(e) => {
                  e.stopPropagation()
                  navigate(`/members/${h.code}`)
                }}
              >
                <div className={`roster-thumb ${h.nearUnlock ? 'near' : ''}`}>
                  <HeroineImage code={h.code} pose={h.code === 'otaku' ? 'standing_tired' : 'standing'} locked={false} />
                </div>
                <div className="roster-info">
                  <b>{h.name}</b>
                  <small>{`${h.title ? h.title + ' · ' : ''}${h.genreName}`}</small>
                </div>
              </button>
            ) : (
              <div className="roster-btn">
                <div className={`roster-thumb ${h.nearUnlock ? 'near' : ''}`}>
                  <HeroineImage code={h.code} pose={h.code === 'otaku' ? 'standing_tired' : 'standing'} locked />
                </div>
                <div className="roster-info">
                  <b>???</b>
                  <small>{h.genreHint}</small>
                </div>
              </div>
            )}
          </li>
        ))}
      </ul>
    </div>
  )

  const renderRight = (i: number) => {
    const codes = new Set(group(i).map((h) => h.genreCode))
    const owner = (code: string) => heroines.find((h) => h.genreCode === code)
    return (
      <div className="book-page-inner">
        <h3 className="book-page-title">장르 점수</h3>
        {scores.filter((s) => codes.has(s.code)).map((s) => {
          const h = owner(s.code)
          return (
            <div key={s.code} className={s.nearUnlock ? 'score-hot' : ''}>
              <ScoreBar label={s.name} color={s.color} score={s.score} threshold={s.threshold} compact />
              <small className="score-owner">{h?.unlocked ? `${h.name} ✓` : '???'}</small>
            </div>
          )
        })}
        {i === 0 && <p className="book-hint">책장이 반짝이는 건 누군가 80%를 넘었다는 뜻이야</p>}
      </div>
    )
  }

  const go = (dir: Exclude<Flip, null>) => {
    if (flip) return
    if (dir === 'next' && index >= spreads - 1) return
    if (dir === 'prev' && index <= 0) return
    // prefers-reduced-motion 에서는 CSS animation 이 꺼져 onAnimationEnd 가 오지 않으므로 즉시 전환
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      setIndex((i) => (dir === 'next' ? i + 1 : i - 1))
      return
    }
    setFlip(dir)
  }

  const finishFlip = () => {
    setIndex((i) => (flip === 'next' ? i + 1 : i - 1))
    setFlip(null)
  }

  return (
    <div className="overlay" onClick={onClose}>
      <span className="book-overlay-title">동아리 서재</span>
      <div className="book-wrap" onClick={(e) => e.stopPropagation()}>
        <div className="book">
          <div className="book-cover" />
          <div className="book-page left" onClick={() => go('prev')}>
            {renderLeft(flip === 'prev' ? index - 1 : index)}
          </div>
          <div className="book-page right" onClick={() => go('next')}>
            {renderRight(flip === 'next' ? index + 1 : index)}
          </div>
          {flip && (
            <div className={`leaf ${flip}`} onAnimationEnd={finishFlip}>
              <div className="leaf-face front">{flip === 'next' ? renderRight(index) : renderLeft(index)}</div>
              <div className="leaf-face back">{flip === 'next' ? renderLeft(index + 1) : renderRight(index - 1)}</div>
            </div>
          )}
          <div className="book-spine" />
        </div>
        <div className="book-controls">
          <button onClick={() => go('prev')} disabled={index === 0 || !!flip}>‹ 이전</button>
          <button onClick={onClose}>덮기</button>
          <button onClick={() => go('next')} disabled={index >= spreads - 1 || !!flip}>다음 ›</button>
        </div>
      </div>
    </div>
  )
}
