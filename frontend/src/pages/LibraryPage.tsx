import { Component, lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { bookApi, heroineApi } from '../api/client'
import type { HeroineState, UserBook, UserBookStatus } from '../api/types'
import BookCover from '../components/BookCover'
import PageHeader from '../components/PageHeader'

const LibraryShelf3D = lazy(() => import('../components/LibraryShelf3D'))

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

  const [books, setBooks] = useState<UserBook[] | null>(null)
  const [heroines, setHeroines] = useState<HeroineState[]>([])
  const [webglFailed, setWebglFailed] = useState(() => !detectWebGL())

  useEffect(() => {
    setBooks(null)
    bookApi.mine(tab).then(setBooks).catch(() => setBooks([]))
  }, [tab])

  useEffect(() => {
    heroineApi.list().then(setHeroines).catch(() => setHeroines([]))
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

  const handleWebGLError = useCallback(() => {
    setWebglFailed(true)
  }, [])

  const fallback2D = (
    <Library2DView books={books} tab={tab} onTabChange={handleTabChange} onOpenRecommendations={handleOpenRecommendations} />
  )

  if (webglFailed || force2D) {
    return fallback2D
  }

  return (
    <ShelfErrorBoundary onError={handleWebGLError} fallback={fallback2D}>
      <Suspense fallback={<div className="library-3d"><div className="shelf-load">책장 준비 중</div></div>}>
        <LibraryShelf3D
          books={books ?? []}
          loading={books === null}
          tab={tab}
          heroineByGenre={heroineByGenre}
          onTabChange={handleTabChange}
          onOpenBook={handleOpenBook}
          onOpenRecommendations={handleOpenRecommendations}
          onEmptyAction={handleEmptyAction}
          onWebGLError={handleWebGLError}
        />
      </Suspense>
    </ShelfErrorBoundary>
  )
}

/** 기존 2D 책꽂이 화면 (WebGL 미지원/실패 시 대체 화면) */
function Library2DView({
  books,
  tab,
  onTabChange,
  onOpenRecommendations,
}: {
  books: UserBook[] | null
  tab: UserBookStatus
  onTabChange: (tab: UserBookStatus) => void
  onOpenRecommendations: () => void
}) {
  return (
    <div className="page">
      <div className="library-2d-head">
        <PageHeader title="서재" />
        <button className="library-rec-btn" onClick={onOpenRecommendations}>추천 받기</button>
      </div>
      <div className="tabs">
        <button className={tab === 'READ' ? 'active' : ''} onClick={() => onTabChange('READ')}>읽은 책</button>
        <button className={tab === 'WANT_TO_READ' ? 'active' : ''} onClick={() => onTabChange('WANT_TO_READ')}>읽을 책</button>
      </div>
      {books === null && <p className="muted center-text">불러오는 중…</p>}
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
