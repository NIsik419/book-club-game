import { memo, useMemo, useState } from 'react'

/**
 * 로비 배경 "A 나무 도서관": 호두나무 책장 + 아치 창 노을빛.
 * public/assets/backgrounds/clubroom.webp 가 있으면 그 그림만 깔고 무거운 CSS 방 DOM 은 마운트하지 않음.
 * 그림 로드에 실패한 경우에만 CSS 폴백 방을 렌더링.
 * 그림은 .room-scene(그림 비율 그대로, 화면을 덮게) 안에 있어서 그 위의 자리는 그림 기준 % 로 잡음.
 * 오른쪽 책장은 그림이 있어도 눌리는 자리(책장 책 열기)로 남음.
 */
const BOOK_COLORS = ['#8c3b2e', '#3f5e3a', '#2f4160', '#b8893a', '#e3d2ad', '#6d3a52', '#a4552f']

function seeded(seed: number) {
  let s = seed
  return () => {
    s = (s + 0x6d2b79f5) | 0
    let t = Math.imul(s ^ (s >>> 15), 1 | s)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

function ShelfRows({ seed }: { seed: number }) {
  const rows = useMemo(() => {
    const r = seeded(seed)
    return Array.from({ length: 5 }, () => {
      const books: { w: number; h: number; c: string; lean: boolean }[] = []
      let width = 0
      while (width < 76) {
        const w = 7 + Math.floor(r() * 8)
        const lean = r() < 0.06 && width < 50
        books.push({ w, h: 52 + Math.floor(r() * 36), c: BOOK_COLORS[Math.floor(r() * BOOK_COLORS.length)], lean })
        width += w + 1 + (lean ? 6 : 0)
        if (r() < 0.08) width += 10
      }
      return books
    })
  }, [seed])
  return (
    <>
      {rows.map((books, i) => (
        <div className="shelf-row" key={i}>
          {books.map((b, j) => (
            <s key={j} className={b.lean ? 'lean' : ''} style={{ width: b.w, height: `${b.h}%`, background: b.c }} />
          ))}
        </div>
      ))}
    </>
  )
}

const SPARKS: [number, number, number][] = [[18, 8, 0], [62, 24, 0.7], [30, 44, 1.3], [70, 58, 0.4], [20, 74, 1.0], [58, 4, 1.6]]

const PARTICLES = (() => {
  const r = seeded(97)
  return Array.from({ length: 10 }, () => ({
    left: `${5 + r() * 90}%`,
    top: `${22 + r() * 60}%`,
    delay: `${(r() * 7).toFixed(1)}s`,
    duration: `${(6 + r() * 4).toFixed(1)}s`,
  }))
})()

const LobbyRoom = memo(function LobbyRoom({ sparkle, onShelfClick }: { sparkle: boolean; onShelfClick: () => void }) {
  const [imgFailed, setImgFailed] = useState(false)
  const hasArt = !imgFailed

  return (
    <div className={`room ${hasArt ? 'has-art' : ''}`}>
      <div className="room-scene">
        <img
          className="room-art"
          src={`${import.meta.env.BASE_URL}assets/backgrounds/clubroom.webp`}
          alt=""
          decoding="async"
          fetchPriority="high"
          onError={() => setImgFailed(true)}
        />
        {/* 그림 배경일 때 책장 열기는 왼쪽 책장 자리 */}
        {hasArt && (
          <button className={`scene-shelf ${sparkle ? 'sparkle' : ''}`} onClick={onShelfClick} aria-label="책장 열기: 부원 명부">
            {sparkle && (
              <span className="shelf-stars">
                {SPARKS.map(([x, y, d], i) => <b key={i} style={{ left: x, top: `${y}%`, animationDelay: `${d}s` }} />)}
              </span>
            )}
          </button>
        )}
      </div>
      {imgFailed && (
        <>
          <div className="room-wall" />
          <div className="room-window" />
          <div className="room-sill" />
          <div className="room-shelf left"><ShelfRows seed={32} /></div>
          <button className={`room-shelf right ${sparkle ? 'sparkle' : ''}`} onClick={onShelfClick} aria-label="책장 열기: 부원 명부">
            <ShelfRows seed={9 + 4 * 17} />
            {sparkle && (
              <span className="shelf-stars">
                {SPARKS.map(([x, y, d], i) => <b key={i} style={{ left: x, top: `${y}%`, animationDelay: `${d}s` }} />)}
              </span>
            )}
          </button>
          <div className="room-floor" />
          <div className="room-rug" />
          <div className="room-sofa left" />
          <div className="room-sofa right" />
          <div className="room-table"><i /><i /></div>
        </>
      )}
      <div className="room-amb" />
      <div className="room-particles">
        {PARTICLES.map((p, i) => (
          <i key={i} style={{ left: p.left, top: p.top, animationDelay: p.delay, animationDuration: p.duration }} />
        ))}
      </div>
    </div>
  )
})

export default LobbyRoom
