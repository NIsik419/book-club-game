import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { bookApi, reflectionApi } from '../api/client'
import type { BookSearchItem, ReadingLogResponse, ReadingLogSummary, ReflectionDetail, UserBook } from '../api/types'
import BookCover from '../components/BookCover'
import { BookmarkIcon } from '../components/NavIcons'
import PageHeader from '../components/PageHeader'
import ReflectionStep from '../components/ReflectionStep'
import Stars from '../components/Stars'
import { useAuth } from '../lib/auth'
import { useDelayedLoading } from '../lib/useDelayedLoading'

export default function BookDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [book, setBook] = useState<UserBook | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [retryTick, setRetryTick] = useState(0)
  /** undefined: 불러오는 중 / null: 아직 독후감 없음 */
  const [reflection, setReflection] = useState<ReflectionDetail | null | undefined>(undefined)
  const [writing, setWriting] = useState(false)

  const loadReflection = (userBookId: number) =>
    reflectionApi.get(userBookId).then(setReflection).catch(() => setReflection(null))

  useEffect(() => {
    let alive = true
    setLoading(true)
    setError(null)
    setBook(null)
    setReflection(undefined)
    bookApi.myBook(Number(id)).then((b) => {
      if (!alive) return
      setBook(b)
      setLoading(false)
      if (b.status === 'READ') void loadReflection(b.id)
    }).catch((err) => {
      if (!alive) return
      setBook(null)
      setError((err as Error).message || '책 정보를 불러오지 못했어요.')
      setLoading(false)
    })
    return () => { alive = false }
  }, [id, retryTick])

  const showLoading = useDelayedLoading(loading)

  if (loading) {
    return (
      <div className="page">
        <PageHeader title="책" back fallback="/library" />
        {showLoading && <p className="muted center-text">불러오는 중…</p>}
      </div>
    )
  }

  if (error || !book) {
    return (
      <div className="page">
        <PageHeader title="책" back fallback="/library" />
        <p className="error center-text">{error ?? '서재에 없는 책이에요.'}</p>
        <div className="row" style={{ justifyContent: 'center' }}>
          <button className="ghost" onClick={() => setRetryTick((n) => n + 1)}>다시 시도</button>
        </div>
      </div>
    )
  }

  const registerThis = () => {
    const initial: BookSearchItem = {
      isbn13: book.isbn13, title: book.title, author: book.author, publisher: book.publisher,
      coverUrl: book.coverUrl, categoryName: '', genreCode: book.genreCode, genreName: book.genreName, alreadyRead: false,
    }
    navigate('/register', { state: { initialBook: initial } })
  }

  return (
    <div className="page book-detail">
      <PageHeader title={book.title} back fallback="/library" />
      <div className="book-detail-layout">
        <div className="book-detail-side">
          <BookCover title={book.title} coverUrl={book.coverUrl} />
          <h2>{book.title}</h2>
          <p className="muted">{book.author} · {book.publisher}</p>
          <span className="genre-chip">{book.genreName ?? '장르 없음'}</span>
        </div>
        <div className="book-detail-main">
          {book.status === 'READ' ? (
            <>
              <Stars value={book.rating ?? 0} />
              {book.review && <blockquote>{book.review}</blockquote>}
              <p className="muted">+{book.pointsEarned}점 · {book.readAt?.slice(0, 10)}</p>
              {writing || (reflection && reflection.status !== 'CHOSEN') ? (
                <ReflectionStep
                  userBookId={book.id} bookTitle={book.title} genreCode={book.genreCode}
                  resume={reflection && reflection.status !== 'CHOSEN' ? reflection : undefined}
                  onDone={() => { setWriting(false); void loadReflection(book.id) }}
                />
              ) : reflection ? (
                <ReflectionSummary r={reflection} />
              ) : reflection === null ? (
                <button className="primary" onClick={() => setWriting(true)}>독후감 쓰기</button>
              ) : null}
            </>
          ) : (
            <>
              {book.recommendedBy && <p className="muted">{book.recommendedBy} 추천</p>}
              <ReadingLogBox userBookId={book.id} />
              <button className="primary" onClick={registerThis}>다 읽었어요 → 등록</button>
            </>
          )}
          {book.description && <p className="description">{book.description}</p>}
        </div>
      </div>
    </div>
  )
}

/** 다 고른 독후감 다시 보기 */
function ReflectionSummary({ r }: { r: ReflectionDetail }) {
  const chosen = r.choices.find((c) => c.id === r.chosenChoiceId)
  return (
    <section className="reflect-summary">
      <h3>독후감</h3>
      {r.skipped ? <p className="muted">독후감 없이 넘어갔어요.</p> : <blockquote>{r.text}</blockquote>}
      {r.lines.map((l, i) => <p key={i} className="reflect-line">{l.text}</p>)}
      {chosen && <p className="reflect-mine">나: {chosen.text}</p>}
      {r.reaction && <p className="reflect-line">{r.reaction.text}</p>}
      {r.affectionDelta != null && <p className="muted">호감도 +{r.affectionDelta}</p>}
    </section>
  )
}

/** 읽는 중인 책: "오늘 읽었어" + 한 줄 메모. 점수는 하루 1번 (메모 5자 이상이면 호감도 하나 더) */
function ReadingLogBox({ userBookId }: { userBookId: number }) {
  const { me, refresh } = useAuth()
  const [summary, setSummary] = useState<ReadingLogSummary | null>(null)
  const [memo, setMemo] = useState('')
  const [result, setResult] = useState<ReadingLogResponse | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    setSummary(null)
    setResult(null)
    setError(null)
    bookApi.readingLogs(userBookId).then(setSummary).catch(() => setSummary({ logDays: 0, loggedToday: false, recent: [] }))
  }, [userBookId])

  const submit = async () => {
    if (busy) return
    setBusy(true)
    setError(null)
    try {
      const r = await bookApi.logReading(userBookId, memo.trim() || undefined)
      setResult(r)
      setMemo('')
      const next = await bookApi.readingLogs(userBookId).catch(() => null)
      if (next) setSummary(next)
      void refresh()
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  const loading = summary === null
  const showLogLoading = useDelayedLoading(loading)
  const done = summary?.loggedToday || result != null
  return (
    <section className="reading-log">
      <div className="reading-log-head">
        <h3>읽는 중{summary && summary.logDays > 0 ? ` · ${summary.logDays}일째` : ''}</h3>
        {me?.bookmarks != null && (
          <span className="bookmark-pill" title="모은 책갈피">
            <BookmarkIcon />
            <span>책갈피 {me.bookmarks}</span>
          </span>
        )}
      </div>
      {error && <p className="error">{error}</p>}
      {loading ? (
        showLogLoading ? <p className="muted">불러오는 중…</p> : null
      ) : !done ? (
        <>
          <input value={memo} maxLength={100} placeholder="한 줄 메모 (5자 이상이면 호감도 +1 더)" onChange={(e) => setMemo(e.target.value)} />
          <button disabled={busy} onClick={submit}>{busy ? '기록 중…' : '오늘 읽었어'}</button>
        </>
      ) : (
        <p className="muted">
          {result == null || result.alreadyLoggedToday ? '오늘은 이미 기록했어요. 내일 또 남겨 봐요.'
            : !result.rewarded ? '기록했어요. 점수는 오늘 다른 책에서 받았어요.'
              : `호감도 +${result.affectionDelta}${result.genrePointsAdded > 0 ? ` · 장르 +${result.genrePointsAdded}` : ''}`
                + (result.bookmarksEarned > 0 ? ` · 책갈피 +${result.bookmarksEarned}` : '')}
          {result?.unlockedHeroines.map((h) => ` 새 부원 ${h.name} 합류!`).join('')}
        </p>
      )}
      {summary?.recent.filter((l) => l.memo).slice(0, 3).map((l) => (
        <p key={l.day} className="reading-log-memo"><span>{l.day.slice(5)}</span> {l.memo}</p>
      ))}
    </section>
  )
}
