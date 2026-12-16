import { Suspense, lazy, useCallback, useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { genreApi, heroineApi } from '../api/client'
import type { GenreScore, HeroineState } from '../api/types'
import HeroineImage from '../components/HeroineImage'
import LobbyRoom from '../components/LobbyRoom'
import { usePlacement } from '../layout/placement'
import { useAuth } from '../lib/auth'
import { SEAT_Z } from '../lib/lobbySlots'
import { hasRig } from '../rig/meta'

const BookshelfBook = lazy(() => import('../components/BookshelfBook'))
const HeroineFocus = lazy(() => import('../components/HeroineFocus'))
const LiveLayer = lazy(() => import('../components/LiveLayer'))

let webglSupported: boolean | null = null
function canUseWebGL(): boolean {
  if (webglSupported != null) return webglSupported
  try {
    const canvas = document.createElement('canvas')
    const gl = canvas.getContext('webgl2') || canvas.getContext('webgl')
    webglSupported = !!gl
    gl?.getExtension('WEBGL_lose_context')?.loseContext()
  } catch {
    webglSupported = false
  }
  return webglSupported
}

/**
 * 로비 (시안 A 나무 도서관 + 부원 모임).
 * 가로(웹, 폰 가로)가 기본이고 세로도 깨지지 않게 둠.
 * 메인 히로인은 가운데 서서 말풍선, 합류한 다른 부원들은 방 곳곳에 앉아 있음 (누르면 대화).
 * 앉은 그림은 /assets/heroines/{code}/sitting.webp, 없으면 standing 으로 대체.
 * 메인 부원에게 라이브 리그(src/rig)가 있으면 그림 대신 움직이는 리그로 그리고,
 * 누르면 바로 대화로 가지 않고 확대 화면(HeroineFocus)이 뜸.
 */
/** 노을빛 동아리방에 맞춰 부원 그림을 살짝 따뜻하게 (리그에만 적용) */
const SCENE_TINT = 0xf7e6d1

export default function LobbyPage() {
  const navigate = useNavigate()
  const place = usePlacement()
  const { me, refresh } = useAuth()
  const [heroines, setHeroines] = useState<HeroineState[]>([])
  const [scores, setScores] = useState<GenreScore[]>([])
  const [bookOpen, setBookOpen] = useState(false)
  const [toast, setToast] = useState<string | null>(null)
  const [mainEl, setMainEl] = useState<HTMLButtonElement | null>(null)
  const [liveReady, setLiveReady] = useState<Record<string, boolean>>({})
  const [focus, setFocus] = useState<string | null>(null)
  const onLiveReady = useRef((code: string) => setLiveReady((r) => (r[code] ? r : { ...r, [code]: true }))).current
  const openBook = useCallback(() => setBookOpen(true), [])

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
  const seated = unlocked.filter((h) => h !== main).slice(0, SEAT_Z.length)
  const sparkle = heroines.some((h) => h.nearUnlock)
  const mainLive = !!main && hasRig(main.code) && canUseWebGL()
  const focused = focus ? heroines.find((h) => h.code === focus) : undefined

  const showToast = (msg: string) => {
    setToast(msg)
    setTimeout(() => setToast(null), 1500)
  }

  return (
    <div className="lobby">
      <LobbyRoom sparkle={sparkle} onShelfClick={openBook} />

      {seated.map((h, i) => {
        const placed = place(`lobby.seat${i + 1}`)
        return (
          <button key={h.code} className="lobby-member seat" {...placed} style={{ ...placed.style, zIndex: SEAT_Z[i] }}
                  onClick={() => navigate(`/chat/${h.code}`)} aria-label={`${h.name}와 대화하기`}>
            <HeroineImage code={h.code} pose="sitting" />
            <span className="seat-name">{h.name}</span>
          </button>
        )
      })}

      {main && (
        // 그림 배경 위 자리는 그림 기준 좌표 (.room-scene). 메인 부원은 오른쪽 책장 옆에 서 있고 앞 화분에 살짝 가려짐.
        <div className="room-scene scene-layer">
          <button ref={setMainEl} {...place('lobby.character')}
                  className={`lobby-member main scene-stand ${mainLive && liveReady[main.code] ? 'live' : ''}`}
                  onClick={() => (mainLive ? setFocus(main.code) : navigate(`/chat/${main.code}`))}
                  aria-label={mainLive ? `${main.name} 크게 보기` : `${main.name}와 대화하기`}>
            {!mainLive && <HeroineImage code={main.code} pose={main.code === 'otaku' ? 'standing_tired' : 'standing'} />}
          </button>
          <button className="lobby-bubble scene-bubble" {...place('lobby.bubble')} onClick={() => (mainLive ? setFocus(main.code) : navigate(`/chat/${main.code}`))}>
            <small>{main.name}{main.title ? ` · ${main.title}` : ''}</small>
            {main.greeting}
          </button>
        </div>
      )}
      {mainLive && (
        <Suspense fallback={null}>
          <LiveLayer anchors={{ [main.code]: mainEl }} paused={!!focus} onReady={onLiveReady} tint={SCENE_TINT} />
        </Suspense>
      )}
      <div className="room-scene scene-fg" aria-hidden>
        <img src={`${import.meta.env.BASE_URL}assets/backgrounds/clubroom_fg_plant.webp`} alt="" decoding="async" />
      </div>
      <div className="lobby-shade" />

      <div className="top-bar" {...place('lobby.topBar')}>
        <div className="top-avatar">📖</div>
        <div className="top-rank">
          <b>{me?.rank ?? '신입'}</b>
          <span><i style={{ width: `${(unlocked.length / Math.max(1, heroines.length)) * 100}%` }} /></span>
        </div>
        <div className="top-chip">부원 {unlocked.length}/{heroines.length}</div>
        <div className="top-chip">읽은 책 {me?.booksRead ?? 0}</div>
        {me?.bookmarks != null && <div className="top-chip top-bookmark" title="모은 책갈피">🔖 {me.bookmarks}</div>}
        <button className="icon-btn" onClick={() => showToast('설정은 MVP 이후에!')} aria-label="설정">⚙️</button>
      </div>

      {bookOpen && (
        <Suspense fallback={null}>
          <BookshelfBook heroines={heroines} scores={scores} onClose={() => setBookOpen(false)} />
        </Suspense>
      )}
      {focused && (
        <Suspense fallback={null}>
          <HeroineFocus code={focused.code} name={focused.name ?? ''} title={focused.title} greeting={focused.greeting}
                        onChat={() => navigate(`/chat/${focused.code}`)} onClose={() => setFocus(null)} />
        </Suspense>
      )}
      {toast && <div className="toast">{toast}</div>}
    </div>
  )
}
