import { Component, lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { bookApi, heroineApi } from '../api/client'
import type { HeroineState, UserBook, UserBookStatus } from '../api/types'
import BookCover from '../components/BookCover'
import PageHeader from '../components/PageHeader'
import { IS_DEMO } from '../demo/demoMode'
import { useDelayedLoading } from '../lib/useDelayedLoading'

const LibraryShelf3D = lazy(() => import('../components/LibraryShelf3D'))

const EMPTY_BOOKS: UserBook[] = []

interface LibraryCache {
  books: Partial<Record<UserBookStatus, UserBook[]>>
  heroines: HeroineState[] | null
}

/** 데모·실서버 분리 stale-while-revalidate 캐시 (탭 전환·재마운트 시 깜빡임과 중복 재구축 방지) */
const libraryCache: Record<'demo' | 'live', LibraryCache> = {
  demo: { books: {}, heroines: null },
  live: { books: {}, heroines: null },
}

function getCache(): LibraryCache {
  return libraryCache[IS_DEMO ? 'demo' : 'live']
}

function booksEqual(a: UserBook[] | null, b: UserBook[]): boolean {
  if (!a || a.length !== b.length) return false
  for (let i = 0; i < a.length; i++) {
    const x = a[i]
    const y = b[i]
    if (
      x.id !== y.id ||
      x.isbn13 !== y.isbn13 ||
      x.title !== y.title ||
      x.author !== y.author ||
      x.coverUrl !== y.coverUrl ||
      x.genreCode !== y.genreCode ||
      x.genreName !== y.genreName ||
      x.status !== y.status ||
      x.rating !== y.rating ||
      x.review !== y.review ||
      x.readAt !== y.readAt ||
      x.recommendedBy !== y.recommendedBy
    ) {
      return false
    }
  }
  return true
}

function heroinesEqual(a: HeroineState[], b: HeroineState[]): boolean {
  if (a.length !== b.length) return false
  for (let i = 0; i < a.length; i++) {
    const x = a[i]
    const y = b[i]
    if (
      x.code !== y.code ||
      x.genreCode !== y.genreCode ||
      x.unlocked !== y.unlocked ||
      x.name !== y.name
    ) {
      return false
    }
  }
  return true
}

/** WebGL 컨텍스트를 열 수 있는지 빠르게 확인 (실패하면 2D 서재로 대체) */
function detectWebGL(): boolean {
  try {
    const canvas = document.createElement('canvas')
    const gl = canvas.getContext('webgl2') || canvas.getContext('webgl')
    if (!gl) return false
    const ext = gl.getExtension('WEBGL_lose_context')
    ext?.loseContext()
    return true
  } catch {
    return false
  }
}

class ShelfErrorBoundary extends Component<
  { onError: () => void; fallback: ReactNode; children: ReactNode },
  { failed: boolean }
> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  componentDidCatch() {
    this.props.onError()
  }

  render() {
    return this.state.failed ? this.props.fallback : this.props.children
  }
}

/** 서재: 3D 책장 (WebGL 사용 불가 시 기존 2D 그리드 책꽂이로 대체) */
export default function LibraryPage() {
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const tab: UserBookStatus = params.get('tab') === 'want' ? 'WANT_TO_READ' : 'READ'
  const force2D = params.get('view') === '2d'

  const cache = getCache()
  const [booksState, setBooksState] = useState<{ tab: UserBookStatus; list: UserBook[] | null }>(() => ({
    tab,
    list: cache.books[tab] ?? null,
  }))
  const [heroines, setHeroines] = useState<HeroineState[]>(() => cache.heroines ?? [])
  const [webglFailed, setWebglFailed] = useState(() => !detectWebGL())

  const books: UserBook[] | null = booksState.tab === tab ? booksState.list : (cache.books[tab] ?? null)

  useEffect(() => {
    let cancelled = false
    const curCache = getCache()
    const cached = curCache.books[tab]
    setBooksState((prev) => {
      if (cached !== undefined) {
        if (prev.tab === tab && prev.list === cached) return prev
        return { tab, list: cached }
      }
      if (prev.tab === tab && prev.list === null) return prev
      return { tab, list: null }
    })

    bookApi
      .mine(tab)
      .then((next) => {
        if (cancelled) return
        const prevCached = curCache.books[tab] ?? null
        const resolved = booksEqual(prevCached, next) && prevCached ? prevCached : next
        curCache.books[tab] = resolved
        setBooksState((prev) => {
          if (prev.tab === tab && booksEqual(prev.list, resolved)) return prev
          return { tab, list: resolved }
        })
      })
      .catch(() => {
        if (cancelled) return
        setBooksState((prev) => {
          if (prev.tab === tab && prev.list !== null) return prev
          return { tab, list: EMPTY_BOOKS }
        })
      })

    return () => {
      cancelled = true
    }
  }, [tab])

  useEffect(() => {
    let cancelled = false
    const curCache = getCache()
    heroineApi
      .list()
      .then((next) => {
        if (cancelled) return
        const prevCached = curCache.heroines
        const resolved = prevCached && heroinesEqual(prevCached, next) ? prevCached : next
        curCache.heroines = resolved
        setHeroines((prev) => (heroinesEqual(prev, resolved) ? prev : resolved))
      })
      .catch(() => {
        if (cancelled) return
        setHeroines((prev) => prev)
      })
    return () => {
      cancelled = true
    }
  }, [])

  const heroineByGenre = useMemo(() => {
    const map: Record<string, string> = {}
    for (const h of heroines) {
      if (!h.unlocked || !h.name || h.name.startsWith('(')) continue
      // 3글자 한국 이름은 성을 떼고 이름(예: 윤서하 → 서하)으로 명판에 표시
      map[h.genreCode] = h.name.length === 3 ? h.name.slice(1) : h.name
    }
    return map
  }, [heroines])

  const handleTabChange = useCallback(
    (next: UserBookStatus) => {
      const nextParams: Record<string, string> = {}
      if (next === 'WANT_TO_READ') nextParams.tab = 'want'
      if (force2D) nextParams.view = '2d'
      setParams(nextParams)
    },
    [force2D, setParams],
  )

  const handleOpenBook = useCallback(
    (bookId: number) => {
      navigate(`/library/${bookId}`)
    },
    [navigate],
  )

  const handleEmptyAction = useCallback(() => {
    navigate(tab === 'READ' ? '/register' : '/recommendations')
  }, [navigate, tab])

  const handleOpenRecommendations = useCallback(() => {
    navigate('/recommendations')
  }, [navigate])

  const handleToggle2D = useCallback(
    (use2D: boolean) => {
      const nextParams: Record<string, string> = {}
      if (tab === 'WANT_TO_READ') nextParams.tab = 'want'
      if (use2D) nextParams.view = '2d'
      setParams(nextParams)
    },
    [tab, setParams],
  )

  const handleWebGLError = useCallback(() => {
    setWebglFailed(true)
  }, [])

  const fallback2D = (
    <Library2DView
      books={books}
      tab={tab}
      canUse3D={!webglFailed}
      onTabChange={handleTabChange}
      onOpenRecommendations={handleOpenRecommendations}
      onSwitchTo3D={() => handleToggle2D(false)}
    />
  )

  if (webglFailed || force2D) {
    return fallback2D
  }

  return (
    <ShelfErrorBoundary onError={handleWebGLError} fallback={fallback2D}>
      <Suspense fallback={<div className="library-3d"><div className="shelf-load">책장 준비 중</div></div>}>
        <LibraryShelf3D
          books={books ?? EMPTY_BOOKS}
          loading={books === null}
          tab={tab}
          heroineByGenre={heroineByGenre}
          onTabChange={handleTabChange}
          onOpenBook={handleOpenBook}
          onOpenRecommendations={handleOpenRecommendations}
          onSwitchTo2D={() => handleToggle2D(true)}
          onEmptyAction={handleEmptyAction}
          onWebGLError={handleWebGLError}
        />
      </Suspense>
    </ShelfErrorBoundary>
  )
}

/** 기존 2D 책꽂이 화면 (WebGL 미지원/실패 또는 목록 보기 선택 시) */
function Library2DView({
  books,
  tab,
  canUse3D,
  onTabChange,
  onOpenRecommendations,
  onSwitchTo3D,
}: {
  books: UserBook[] | null
  tab: UserBookStatus
  canUse3D: boolean
  onTabChange: (tab: UserBookStatus) => void
  onOpenRecommendations: () => void
  onSwitchTo3D: () => void
}) {
  const showLoading = useDelayedLoading(books === null)
  return (
    <div className="page">
      <div className="library-2d-head">
        <PageHeader title="서재" />
        <div className="library-2d-actions">
          {canUse3D && (
            <button type="button" className="ghost" onClick={onSwitchTo3D}>3D 책장</button>
          )}
          <button type="button" className="library-rec-btn" onClick={onOpenRecommendations}>추천 받기</button>
        </div>
      </div>
      <div className="tabs">
        <button className={tab === 'READ' ? 'active' : ''} onClick={() => onTabChange('READ')}>읽은 책</button>
        <button className={tab === 'WANT_TO_READ' ? 'active' : ''} onClick={() => onTabChange('WANT_TO_READ')}>읽을 책</button>
      </div>
      {books === null && showLoading && <p className="muted center-text">불러오는 중…</p>}
      {books?.length === 0 && (
        <p className="muted center-text">{tab === 'READ' ? '아직 등록한 책이 없어요.' : '부원들에게 추천을 받아 봐요.'}</p>
      )}
      <ul className="book-grid">
        {books?.map((b) => (
          <li key={b.id}>
            <Link to={`/library/${b.id}`}>
              <BookCover title={b.title} coverUrl={b.coverUrl} />
              <span className="book-title">{b.title}</span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  )
}
