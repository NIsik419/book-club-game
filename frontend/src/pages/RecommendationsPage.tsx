import { useEffect, useState } from 'react'
import { bookApi, recommendApi } from '../api/client'
import type { RecommendedBook } from '../api/types'
import BookCover from '../components/BookCover'
import PageHeader from '../components/PageHeader'
import ServerWakeNotice from '../components/ServerWakeNotice'
import { IS_DEMO } from '../demo/demoMode'
import { UNLOCK_ART } from '../lib/unlockData'
import { useDelayedLoading } from '../lib/useDelayedLoading'

const GENRE_COLOR: Record<string, string> = {
  LITERATURE: UNLOCK_ART.seoha.color,
  MYSTERY: UNLOCK_ART.chaerin.color,
  SF_FANTASY: UNLOCK_ART.ara.color,
  ESSAY_POETRY: UNLOCK_ART.jiwoo.color,
  HUMANITIES_SCIENCE: UNLOCK_ART.soeun.color,
  HISTORY_ART: UNLOCK_ART.history.color,
  SUBCULTURE: UNLOCK_ART.otaku.color,
  BUSINESS_SELFHELP: UNLOCK_ART.business.color,
}

const colorFor = (genreCode: string | null) =>
  (genreCode && GENRE_COLOR[genreCode]) || UNLOCK_ART.seoha.color

/** 추천 10권: "요즘 인기" 2~3권 + "너한테 맞을 책" 나머지 */
export default function RecommendationsPage() {
  const [books, setBooks] = useState<RecommendedBook[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [added, setAdded] = useState<Set<string>>(new Set())
  const [saving, setSaving] = useState<Set<string>>(new Set())

  const load = async () => {
    setError(null)
    setBooks(null)
    try {
      const [rec, want, read] = await Promise.all([
        recommendApi.list(),
        bookApi.mine('WANT_TO_READ').catch(() => []),
        bookApi.mine('READ').catch(() => []),
      ])
      setBooks(rec.books)
      setAdded(new Set([...want, ...read].map((b) => b.isbn13)))
    } catch (err) {
      setError((err as Error).message || '추천 목록을 불러오지 못했어요.')
      setBooks([])
    }
  }

  useEffect(() => {
    void load()
  }, [])

  const addWant = async (book: RecommendedBook) => {
    if (added.has(book.isbn13) || saving.has(book.isbn13)) return
    setSaving((prev) => new Set(prev).add(book.isbn13))
    try {
      await bookApi.wantToRead(book.isbn13, book.recommendedBy)
      setAdded((prev) => new Set(prev).add(book.isbn13))
    } catch (err) {
      const code = (err as { code?: string }).code
      if (code === 'ALREADY_ON_SHELF') {
        setAdded((prev) => new Set(prev).add(book.isbn13))
      } else {
        setError((err as Error).message)
      }
    } finally {
      setSaving((prev) => {
        const next = new Set(prev)
        next.delete(book.isbn13)
        return next
      })
    }
  }

  const popular = (books ?? []).filter((b) => b.slot === 'POPULAR')
  const taste = (books ?? []).filter((b) => b.slot !== 'POPULAR')
  const showLoading = useDelayedLoading(books === null)

  return (
    <div className={`page recommendations ${IS_DEMO ? 'is-demo' : ''}`}>
      <PageHeader title="책 추천" back fallback="/library" />
      {error && (
        <div className="rec-error">
          <p className="error">{error}</p>
          <button className="ghost" onClick={load}>다시 불러오기</button>
        </div>
      )}
      {books === null && showLoading && (
        <div className="center-text">
          <p className="muted">추천 책 고르는 중…</p>
          <ServerWakeNotice active compact />
        </div>
      )}

      {popular.length > 0 && (
        <section className="rec-section">
          <div className="rec-section-head">
            <h2>요즘 인기</h2>
            <span className="muted">{popular.length}권</span>
          </div>
          <ul className="rec-popular-row">
            {popular.map((b) => (
              <RecBookItem
                key={b.isbn13}
                book={b}
                compact
                isAdded={added.has(b.isbn13)}
                isSaving={saving.has(b.isbn13)}
                onAdd={addWant}
              />
            ))}
          </ul>
        </section>
      )}

      {taste.length > 0 && (
        <section className="rec-section">
          <div className="rec-section-head">
            <h2>너한테 맞을 책</h2>
            <span className="muted">{taste.length}권</span>
          </div>
          <ul className="rec-taste-grid">
            {taste.map((b) => (
              <RecBookItem
                key={b.isbn13}
                book={b}
                isAdded={added.has(b.isbn13)}
                isSaving={saving.has(b.isbn13)}
                onAdd={addWant}
              />
            ))}
          </ul>
        </section>
      )}

      {books !== null && books.length === 0 && !error && (
        <p className="muted center-text">지금 추천할 만한 새 책이 없어요.</p>
      )}
    </div>
  )
}

function RecBookItem({
  book,
  compact,
  isAdded,
  isSaving,
  onAdd,
}: {
  book: RecommendedBook
  compact?: boolean
  isAdded: boolean
  isSaving: boolean
  onAdd: (b: RecommendedBook) => void
}) {
  const color = colorFor(book.genreCode)
  return (
    <li className={`rec-book-card ${compact ? 'is-popular' : ''}`} style={{ '--gc': color } as React.CSSProperties}>
      <BookCover title={book.title} coverUrl={book.coverUrl} small />
      <div className="rec-book-info">
        <strong className="rec-book-title">{book.title}</strong>
        <span className="muted rec-book-author">{book.author}</span>
        <span className="rec-genre-tag">
          <i aria-hidden />
          {book.genreName ?? '일반'}
        </span>
        {book.reason && <p className="rec-book-reason">{book.reason}</p>}
        <button
          className={isAdded ? 'rec-add-btn is-added' : 'primary rec-add-btn'}
          disabled={isAdded || isSaving}
          onClick={() => onAdd(book)}
        >
          {isAdded ? '✓ 읽을 책에 담음' : isSaving ? '담는 중…' : '읽을 책에 담기'}
        </button>
      </div>
    </li>
  )
}
