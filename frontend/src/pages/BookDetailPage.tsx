import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { bookApi } from '../api/client'
import type { BookSearchItem, UserBook } from '../api/types'
import BookCover from '../components/BookCover'
import PageHeader from '../components/PageHeader'
import Stars from '../components/Stars'

export default function BookDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [book, setBook] = useState<UserBook | null>(null)

  useEffect(() => {
    bookApi.myBook(Number(id)).then(setBook).catch(() => setBook(null))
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
