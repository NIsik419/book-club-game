import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { bookApi, reflectionApi } from '../api/client'
import type { BookSearchItem, ReflectionDetail, UserBook } from '../api/types'
import BookCover from '../components/BookCover'
import PageHeader from '../components/PageHeader'
import ReflectionStep from '../components/ReflectionStep'
import Stars from '../components/Stars'

export default function BookDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [book, setBook] = useState<UserBook | null>(null)
  /** undefined: 불러오는 중 / null: 아직 독후감 없음 */
  const [reflection, setReflection] = useState<ReflectionDetail | null | undefined>(undefined)
  const [writing, setWriting] = useState(false)

  const loadReflection = (userBookId: number) =>
    reflectionApi.get(userBookId).then(setReflection).catch(() => setReflection(null))

  useEffect(() => {
    bookApi.myBook(Number(id)).then((b) => {
      setBook(b)
      if (b.status === 'READ') void loadReflection(b.id)
    }).catch(() => setBook(null))
  }, [id])

  if (!book) return <div className="page"><PageHeader title="책" back /></div>

  const registerThis = () => {
    const initial: BookSearchItem = {
      isbn13: book.isbn13, title: book.title, author: book.author, publisher: book.publisher,
      coverUrl: book.coverUrl, categoryName: '', genreCode: book.genreCode, genreName: book.genreName, alreadyRead: false,
    }
    navigate('/register', { state: { initialBook: initial } })
  }

  return (
    <div className="page book-detail">
      <PageHeader title={book.title} back />
      <BookCover title={book.title} coverUrl={book.coverUrl} />
      <h2>{book.title}</h2>
      <p className="muted">{book.author} · {book.publisher}</p>
      <span className="genre-chip">{book.genreName ?? '장르 없음'}</span>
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
          <button className="primary" onClick={registerThis}>다 읽었어요 → 등록</button>
        </>
      )}
      {book.description && <p className="description">{book.description}</p>}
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
