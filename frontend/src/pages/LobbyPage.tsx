import { Suspense, lazy, useCallback, useEffect, useRef, useState } from 'react'
import type { CSSProperties } from 'react'
import { useNavigate } from 'react-router-dom'
import { genreApi, heroineApi } from '../api/client'
import type { GenreScore, HeroineState } from '../api/types'
import HeroineImage from '../components/HeroineImage'
import LobbyRoom from '../components/LobbyRoom'
import { BookmarkIcon, OpenBookIcon, SettingsIcon } from '../components/NavIcons'
import { usePlacement } from '../layout/placement'
import { useAuth } from '../lib/auth'
import { DEFAULT_UNLOCK_ART, UNLOCK_ART } from '../lib/unlockData'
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
  const otherMembers = unlocked.filter((h) => h !== main).slice(0, 7)
  const sparkle = heroines.some((h) => h.nearUnlock)
  const mainLive = !!main && hasRig(main.code) && canUseWebGL()
  const focused = focus ? heroines.find((h) => h.code === focus) : undefined

  const showToast = (msg: string) => {
    setToast(msg)
    setTimeout(() => setToast(null), 1500)
  }

  return (
    <div className={`lobby${focus ? ' is-focused' : ''}`}>
      <LobbyRoom sparkle={sparkle} onShelfClick={openBook} />

      {otherMembers.length > 0 && (
        <div className="lobby-members-dock" {...place('lobby.membersDock')} aria-label="동아리방 부원">
          <span className="members-dock-label">동아리방</span>
          <div className="members-dock-list">
            {otherMembers.map((h) => {
              const color = (UNLOCK_ART[h.code] ?? DEFAULT_UNLOCK_ART).color
              return (
                <button
                  key={h.code}
                  className="member-pin"
                  style={{ '--pin-color': color } as CSSProperties}
                  onClick={() => navigate(`/chat/${h.code}`)}
                  aria-label={`${h.name}와 대화하기`}
                >
                  <span className="member-pin-ring">
                    <HeroineImage code={h.code} pose="standing" />
                  </span>
                  <span className="member-pin-name">{h.name}</span>
                </button>
              )
            })}
          </div>
        </div>
      )}

      {main && (
        // 그림 배경 위 자리는 그림 기준 좌표 (.room-scene). 메인 부원은 오른쪽 책장 옆에 서 있고 앞 화분에 살짝 가려짐.
        <div className="room-scene scene-layer">
          <button ref={setMainEl} {...place('lobby.character')}
                  className={`lobby-member main scene-stand ${mainLive && liveReady[main.code] ? 'live' : ''}`}
                  onClick={() => (mainLive ? setFocus(main.code) : navigate(`/chat/${main.code}`))}
                  aria-label={mainLive ? `${main.name} 크게 보기` : `${main.name}와 대화하기`}>
            {!mainLive && <HeroineImage code={main.code} expr={main.code === 'otaku' ? 'tired' : 'normal'} />}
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
        <div className="top-avatar" aria-hidden><OpenBookIcon /></div>
        <div className="top-rank">
          <b>{me?.rank ?? '신입'}</b>
          <span><i style={{ width: `${(unlocked.length / Math.max(1, heroines.length)) * 100}%` }} /></span>
        </div>
        <div className="top-chip">부원 <b>{unlocked.length}</b>/{heroines.length}</div>
        <div className="top-chip">읽은 책 <b>{me?.booksRead ?? 0}</b></div>
        {me?.bookmarks != null && (
          <button
            type="button"
            className="top-chip top-bookmark"
            onClick={() => navigate('/bookmarks')}
            title="책갈피 기록장 · 상점 열기"
            aria-label={`모은 책갈피 ${me.bookmarks}개, 책갈피 화면 열기`}
          >
            <BookmarkIcon />
            <b>{me.bookmarks}</b>
          </button>
        )}
        <button className="icon-btn top-settings" onClick={() => showToast('설정은 MVP 이후에!')} aria-label="설정">
          <SettingsIcon />
        </button>
      </div>

      {bookOpen && (
        <Suspense fallback={null}>
          <BookshelfBook heroines={heroines} scores={scores} onClose={() => setBookOpen(false)} />
        </Suspense>
      )}
      {focused && (
        <Suspense fallback={null}>
          <HeroineFocus code={focused.code} name={focused.name ?? ''} title={focused.title} greeting={focused.greeting}
                        expr={focused.code === 'otaku' ? 'tired' : 'normal'}
                        onChat={() => navigate(`/chat/${focused.code}`)} onClose={() => setFocus(null)} />
        </Suspense>
      )}
      {toast && <div className="toast">{toast}</div>}
    </div>
  )
}
