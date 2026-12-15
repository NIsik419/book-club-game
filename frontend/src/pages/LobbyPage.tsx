import { useCallback, useEffect, useState } from 'react'
import type { CSSProperties } from 'react'
import { useNavigate } from 'react-router-dom'
import { genreApi, heroineApi } from '../api/client'
import type { GenreScore, HeroineState } from '../api/types'
import BookshelfBook from '../components/BookshelfBook'
import HeroineImage from '../components/HeroineImage'
import LobbyRoom from '../components/LobbyRoom'
import { useAuth } from '../lib/auth'
import { MAIN_SLOT, SEAT_SLOTS, slotStyle } from '../lib/lobbySlots'

/**
 * 로비 (시안 A 나무 도서관 + 부원 모임).
 * 가로(웹, 폰 가로)가 기본이고 세로도 깨지지 않게 둠.
 * 메인 히로인은 가운데 서서 말풍선, 합류한 다른 부원들은 방 곳곳에 앉아 있음 (누르면 대화).
 * 앉은 그림은 /assets/heroines/{code}/sitting.png, 없으면 standing 으로 대체.
 */
export default function LobbyPage() {
  const navigate = useNavigate()
  const { me, refresh } = useAuth()
  const [heroines, setHeroines] = useState<HeroineState[]>([])
  const [scores, setScores] = useState<GenreScore[]>([])
  const [bookOpen, setBookOpen] = useState(false)
  const [toast, setToast] = useState<string | null>(null)

  const load = useCallback(async () => {
    const [h, s] = await Promise.all([heroineApi.list(), genreApi.scores()])
    setHeroines(h)
    setScores(s)
  }, [])

  useEffect(() => {
    void load()
    void refresh()
  }, [load, refresh])

  const unlocked = heroines.filter((h) => h.unlocked)
  const main = unlocked.find((h) => h.main) ?? unlocked[0]
  const seated = unlocked.filter((h) => h !== main).slice(0, SEAT_SLOTS.length)
  const sparkle = heroines.some((h) => h.nearUnlock)

  const showToast = (msg: string) => {
    setToast(msg)
    setTimeout(() => setToast(null), 1500)
  }

  return (
    <div className="lobby">
      <LobbyRoom sparkle={sparkle} onShelfClick={() => setBookOpen(true)} />

      {seated.map((h, i) => (
        <button key={h.code} className="lobby-member seat" style={slotStyle(SEAT_SLOTS[i]) as CSSProperties}
                onClick={() => navigate(`/chat/${h.code}`)} aria-label={`${h.name}와 대화하기`}>
          <HeroineImage code={h.code} pose="sitting" />
          <span className="seat-name">{h.name}</span>
        </button>
      ))}

      {main && (
        <>
          <button className="lobby-member main" style={{ ...slotStyle(MAIN_SLOT), zIndex: 70 } as CSSProperties}
                  onClick={() => navigate(`/chat/${main.code}`)} aria-label={`${main.name}와 대화하기`}>
            <HeroineImage code={main.code} pose={main.code === 'otaku' ? 'standing_tired' : 'standing'} />
          </button>
          <button className="lobby-bubble" onClick={() => navigate(`/chat/${main.code}`)}>
            <small>{main.name}{main.title ? ` · ${main.title}` : ''}</small>
            {main.greeting}
          </button>
        </>
      )}
      <div className="lobby-shade" />

      <div className="top-bar">
        <div className="top-avatar">📖</div>
        <div className="top-rank">
          <b>{me?.rank ?? '신입'}</b>
          <span><i style={{ width: `${(unlocked.length / Math.max(1, heroines.length)) * 100}%` }} /></span>
        </div>
        <div className="top-chip">부원 {unlocked.length}/{heroines.length}</div>
        <div className="top-chip">읽은 책 {me?.booksRead ?? 0}</div>
        <button className="icon-btn" onClick={() => showToast('설정은 MVP 이후에!')} aria-label="설정">⚙️</button>
      </div>

      {bookOpen && <BookshelfBook heroines={heroines} scores={scores} onClose={() => setBookOpen(false)} />}
      {toast && <div className="toast">{toast}</div>}
    </div>
  )
}
