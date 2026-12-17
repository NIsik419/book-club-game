import { useEffect, useRef, useState, type FormEvent } from 'react'
import { bookApi } from '../api/client'
import type { BookSearchItem, RegisterBookResponse, UserBook } from '../api/types'
import BookCover from './BookCover'
import ScoreBar from './ScoreBar'
import Stars from './Stars'
import ReflectionStep from './ReflectionStep'
import ServerWakeNotice from './ServerWakeNotice'
import UnlockEvent from './UnlockEvent'

export type Step = 'search' | 'rate' | 'result' | 'unlock' | 'reflect'

/** 튜토리얼 말풍선을 고를 때 쓰는 지금 상태 */
export interface GuideContext {
  step: Step
  hasResults: boolean
  /** 등록 결과의 장르 (result 단계에서만) */
  genreCode: string | null
}

interface Props {
  /** 서재의 "읽을 책"에서 바로 등록할 때 */
  initialBook?: BookSearchItem
  /** 튜토리얼에서 단계마다 서하가 말해 줄 대사 */
  guide?: (ctx: GuideContext) => string | undefined
  /** 현재 단계가 바뀔 때 부모(튜토리얼 등)에 알림 */
  onStepChange?: (step: Step) => void
  /** 아직 다 안 읽은 책을 "읽는 중(읽을 책)"으로 담았을 때 */
  onWantToRead?: (book: UserBook) => void
  onFinished: (result: RegisterBookResponse | null) => void
}

/** 책 등록: 책 검색 → 선택 → 별점 + 한 줄 리뷰 → 점수 애니메이션 → (해금 시) 첫 만남 스토리 → 독후감(또는 건너뛰기) → 선택지 3개 */
export default function RegisterFlow({ initialBook, guide, onStepChange, onWantToRead, onFinished }: Props) {
  const [step, setStep] = useState<Step>(initialBook ? 'rate' : 'search')

  useEffect(() => {
    onStepChange?.(step)
  }, [step, onStepChange])
  const [query, setQuery] = useState('')
  const [results, setResults] = useState<BookSearchItem[]>([])
  const [searching, setSearching] = useState(false)
  const [loadingMore, setLoadingMore] = useState(false)
  const [page, setPage] = useState(1)
  const [isEnd, setIsEnd] = useState(true)
  const activeQueryRef = useRef('')
  const searchSeqRef = useRef(0)
  const [book, setBook] = useState<BookSearchItem | null>(initialBook ?? null)
  const [rating, setRating] = useState(4)
  const [review, setReview] = useState('')
  const [result, setResult] = useState<RegisterBookResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [savingAction, setSavingAction] = useState<'read' | 'want' | null>(null)
  const saving = savingAction !== null

  const runSearch = async (q: string, nextPage: number, append: boolean) => {
    const seq = ++searchSeqRef.current
    if (append) setLoadingMore(true)
    else setSearching(true)
    setError(null)
    try {
      const res = await bookApi.search(q, nextPage)
      if (seq !== searchSeqRef.current) return
      setPage(res.page)
      setIsEnd(res.isEnd)
      if (append) {
        setResults((prev) => {
          const seen = new Set(prev.map((b) => b.isbn13))
          const fresh = res.items.filter((b) => !seen.has(b.isbn13))
          return [...prev, ...fresh]
        })
      } else {
        setResults(res.items)
      }
    } catch (err) {
      if (seq !== searchSeqRef.current) return
      setError((err as Error).message)
    } finally {
      if (seq === searchSeqRef.current) {
        setSearching(false)
        setLoadingMore(false)
      }
    }
  }

  const search = async (e: FormEvent) => {
    e.preventDefault()
    const q = query.trim()
    if (!q) return
    activeQueryRef.current = q
    setPage(1)
    setIsEnd(true)
    await runSearch(q, 1, false)
  }

  const loadMore = async () => {
    const q = activeQueryRef.current
    if (!q || isEnd || searching || loadingMore) return
    await runSearch(q, page + 1, true)
  }

  const submit = async () => {
    if (!book || saving) return
    setSavingAction('read')
    setError(null)
    try {
      const res = await bookApi.register(book.isbn13, rating, review.trim() || undefined)
      setResult(res)
      setStep('result')
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setSavingAction(null)
    }
  }

  const saveAsReading = async () => {
    if (!book || !onWantToRead || saving) return
    setSavingAction('want')
    setError(null)
    try {
      const saved = await bookApi.wantToRead(book.isbn13)
      onWantToRead(saved)
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setSavingAction(null)
    }
  }

  const guideLine = guide?.({ step, hasResults: results.length > 0, genreCode: result?.genreCode ?? null })

  return (
    <div className="register">
      {guideLine && <div className="guide-bubble"><strong>서하</strong> {guideLine}</div>}
      {error && <p className="error">{error}</p>}

      {step === 'search' && (
        <>
          <form className="search-form" onSubmit={search}>
            <input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="책 제목이나 작가" autoFocus />
            <button disabled={searching}>{searching ? <span className="btn-spinner" aria-label="검색 중" /> : '검색'}</button>
          </form>
          <ServerWakeNotice active={searching || loadingMore} compact />
          <ul className="search-results">
            {results.map((b) => (
              <li key={b.isbn13} className={b.alreadyRead ? 'disabled' : ''}>
                <button
                  type="button"
                  className="search-result-btn"
                  disabled={b.alreadyRead}
                  onClick={() => { setBook(b); setStep('rate') }}
                >
                  <BookCover title={b.title} coverUrl={b.coverUrl} small />
                  <div className="search-result-info">
                    <strong>{b.title}</strong>
                    <span className="muted">{b.author}</span>
                    <span className="genre-chip">{b.genreName ?? '장르 없음 (점수 없음)'}</span>
                    {b.alreadyRead && <span className="muted">이미 서재에 있어요</span>}
                  </div>
                </button>
              </li>
            ))}
          </ul>
          {!isEnd && results.length > 0 && (
            <div className="search-more">
              <button type="button" className="ghost search-more-btn" disabled={loadingMore} onClick={() => void loadMore()}>
                {loadingMore ? <><span className="btn-spinner" aria-hidden /> 불러오는 중…</> : '더 보기'}
              </button>
            </div>
          )}
          {!searching && results.length === 0 && (
            <p className="muted center-text">스텁 모드라면 "추리", "소설", "삼체", "에세이" 같은 검색어로 해 봐요.</p>
          )}
        </>
      )}

      {step === 'rate' && book && (
        <div className="rate">
          <div className="rate-cover">
            <BookCover title={book.title} coverUrl={book.coverUrl} />
          </div>
          <div className="rate-body">
            <h2>{book.title}</h2>
            <div className="rate-meta">
              <p className="muted">{book.author}</p>
              <span className="genre-chip">{book.genreName ?? '장르 없음'}</span>
            </div>
            <Stars value={rating} onChange={setRating} />
            <input className="review-input" maxLength={100} value={review} onChange={(e) => setReview(e.target.value)}
                   placeholder="한 줄 리뷰 (선택)" />
            <div className="row">
              {!initialBook && <button className="ghost" disabled={saving} onClick={() => setStep('search')}>다시 고르기</button>}
              {!initialBook && onWantToRead && (
                <button disabled={saving} onClick={saveAsReading}>
                  {savingAction === 'want' ? '담는 중…' : '읽는 중 담기'}
                </button>
              )}
              <button className="primary" disabled={saving} onClick={submit}>
                {savingAction === 'read' ? '등록 중…' : '다 읽었어요!'}
              </button>
            </div>
            <ServerWakeNotice active={saving} compact />
          </div>
        </div>
      )}

      {step === 'result' && result && (
        <div className="result">
          <div className="result-cover">
            <BookCover title={result.userBook.title} coverUrl={result.userBook.coverUrl} />
          </div>
          <div className="result-body">
            {result.genreCode ? (
              <>
                <p className="points-pop">+{result.pointsAdded}</p>
                <ScoreBar label={result.genreName ?? ''} color="var(--accent)" from={result.scoreBefore}
                          score={result.scoreAfter} threshold={result.threshold} />
              </>
            ) : (
              <p className="muted">이 책은 아직 담당 부원이 없는 장르라 점수가 없어요.</p>
            )}
            <button className="primary" onClick={() =>
              setStep(result.unlockedHeroines.length > 0 ? 'unlock' : 'reflect')}>
              {result.unlockedHeroines.length > 0 ? '어? 누가 온다…' : '다음'}
            </button>
          </div>
        </div>
      )}

      {step === 'unlock' && result && (
        <UnlockEvent heroines={result.unlockedHeroines} bookTitle={result.userBook.title} onDone={() => setStep('reflect')} />
      )}

      {step === 'reflect' && result && (
        <ReflectionStep userBookId={result.userBook.id} bookTitle={result.userBook.title} genreCode={result.genreCode}
                        onDone={() => onFinished(result)} />
      )}
    </div>
  )
}
