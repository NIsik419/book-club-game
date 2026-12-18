import { Suspense, lazy, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { genreApi, heroineApi } from '../api/client'
import type { GenreScore, HeroineState } from '../api/types'
import HeroineImage from '../components/HeroineImage'
import LobbyRoom from '../components/LobbyRoom'
import { BookmarkIcon, OpenBookIcon, SettingsIcon } from '../components/NavIcons'
import { usePlacement } from '../layout/placement'
import { useAuth } from '../lib/auth'
import { hasRig } from '../rig/meta'

const BookshelfBook = lazy(() => import('../components/BookshelfBook'))
const HeroineFocus = lazy(() => import('../components/HeroineFocus'))
const LiveLayer = lazy(() => import('../components/LiveLayer'))

interface LobbySeatDef {
  code: string
  name: string
  row: 'back' | 'middle' | 'front'
  pose: string
  placeId: string
  /** 아직 저장소에 데이터가 없는 예정 부원(한여울 등) */
  upcoming?: boolean
}

/**
 * 9명 동아리방 자리표 (좌표·앵커·zIndex 는 layout.json 의 lobby.seat.* 에서 관리).
 * 합류하지 않은 부원 및 아직 데이터가 없는 한여울(철학)은 빈 자리로 둠.
 */
const LOBBY_SEATS: readonly LobbySeatDef[] = [
  // 뒷줄 (z: 20~22, 서있는 포즈)
  { code: 'seoha', name: '서하', row: 'back', pose: '창가 · 환영', placeId: 'lobby.seat.seoha' },
  { code: 'history', name: '유하', row: 'back', pose: '책장 앞 · 설명', placeId: 'lobby.seat.history' },
  { code: 'soeun', name: '소은', row: 'back', pose: '책장 옆 · 기대기', placeId: 'lobby.seat.soeun' },
  // 중줄 (z: 40~42, 원형 테이블 착석)
  { code: 'chaerin', name: '채린', row: 'middle', pose: '원형 테이블 · 턱 괴기', placeId: 'lobby.seat.chaerin' },
  { code: 'business', name: '유진', row: 'middle', pose: '테이블 · 플래너', placeId: 'lobby.seat.business' },
  { code: 'otaku', name: '하루', row: 'middle', pose: '테이블 끝 · 만화', placeId: 'lobby.seat.otaku' },
  // 앞줄 (z: 60~62, 소파·창가 쿠션)
  { code: 'ara', name: '아라', row: 'front', pose: '소파 팔걸이 · 브이', placeId: 'lobby.seat.ara' },
  { code: 'jiwoo', name: '지우', row: 'front', pose: '소파 구석 · 시집', placeId: 'lobby.seat.jiwoo' },
  { code: 'yeoul', name: '한여울', row: 'front', pose: '창가 쿠션 · 철학 (빈 자리)', placeId: 'lobby.seat.yeoul', upcoming: true },
]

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

/** 노을빛 동아리방에 맞춰 부원 그림을 살짝 따뜻하게 (리그에만 적용) */
const SCENE_TINT = 0xf7e6d1

export default function LobbyPage() {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const showSeatGuides = params.get('seats') === '1' || params.get('edit') === '1'
  const place = usePlacement()
  const { me, refresh } = useAuth()
  const [heroines, setHeroines] = useState<HeroineState[]>([])
  const [scores, setScores] = useState<GenreScore[]>([])
  const [bookOpen, setBookOpen] = useState(false)
  const [mainEl, setMainEl] = useState<HTMLButtonElement | null>(null)
  const [liveReady, setLiveReady] = useState<Record<string, boolean>>({})
  const [focus, setFocus] = useState<string | null>(null)
  const onLiveReady = useRef((code: string) => setLiveReady((r) => (r[code] ? r : { ...r, [code]: true }))).current
  const openBook = useCallback(() => setBookOpen(true), [])

  const load = useCallback(async () => {
    try {
      const [h, s] = await Promise.all([heroineApi.list(), genreApi.scores()])
      setHeroines(h)
      setScores(s)
    } catch {
      // 네트워크 오류 시 빈 상태로 남기되 unhandled rejection 방지
    }
  }, [])

  useEffect(() => {
    void load()
    void refresh()
  }, [load, refresh])

  const heroineMap = useMemo(() => new Map(heroines.map((h) => [h.code, h])), [heroines])
  const unlocked = heroines.filter((h) => h.unlocked)
  const main = unlocked.find((h) => h.main) ?? unlocked[0]
  const sparkle = heroines.some((h) => h.nearUnlock)
  const mainLive = !!main && hasRig(main.code) && canUseWebGL()
  const focused = focus ? heroines.find((h) => h.code === focus) : undefined

  return (
    <div className={`lobby${focus ? ' is-focused' : ''}${showSeatGuides ? ' show-seats' : ''}`}>
      <LobbyRoom sparkle={sparkle} onShelfClick={openBook} />

      <div className="room-scene scene-layer">
        {LOBBY_SEATS.map((seat) => {
          const h = heroineMap.get(seat.code)
          const joined = !!h?.unlocked
          if (!joined) {
            return (
              <div
                key={seat.code}
                {...place(seat.placeId)}
                className={`lobby-seat lobby-seat-empty row-${seat.row}${seat.upcoming ? ' is-upcoming' : ''}`}
                data-seat={seat.code}
                aria-hidden={!showSeatGuides}
              >
                {showSeatGuides && (
                  <span className="seat-tag is-empty">
                    <b>{seat.name}</b>
                    <small>{seat.pose}</small>
                  </span>
                )}
              </div>
            )
          }

          const isMain = h === main
          const isLive = isMain && mainLive
          return (
            <button
              key={seat.code}
              type="button"
              ref={isLive ? setMainEl : undefined}
              {...place(seat.placeId)}
              className={`lobby-seat row-${seat.row}${isMain ? ' is-main' : ''}${isLive && liveReady[h.code] ? ' live' : ''}`}
              data-seat={seat.code}
              onClick={() => (isLive ? setFocus(h.code) : navigate(`/chat/${h.code}`))}
              aria-label={isLive ? `${h.name} 크게 보기` : `${h.name}와 대화하기`}
            >
              {!isLive && (
                <HeroineImage
                  code={h.code}
                  expr={h.code === 'otaku' ? 'tired' : 'normal'}
                />
              )}
              {showSeatGuides && (
                <span className="seat-tag">
                  <b>{seat.name}</b>
                  <small>{seat.pose}</small>
                </span>
              )}
            </button>
          )
        })}
      </div>

      {main && (
        <button
          type="button"
          className="lobby-bubble scene-bubble"
          {...place('lobby.bubble')}
          onClick={() => (mainLive ? setFocus(main.code) : navigate(`/chat/${main.code}`))}
        >
          <small>{main.name}{main.title ? ` · ${main.title}` : ''}</small>
          {main.greeting}
        </button>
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
        <button className="icon-btn top-settings" onClick={() => navigate('/settings')} aria-label="설정">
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
    </div>
  )
}
