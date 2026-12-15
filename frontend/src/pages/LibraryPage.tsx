import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { bookApi } from '../api/client'
import type { UserBook, UserBookStatus } from '../api/types'
import BookCover from '../components/BookCover'
import PageHeader from '../components/PageHeader'

/** 서재: 읽은 책 / 읽을 책 책꽂이 */
export default function LibraryPage() {
  const [params, setParams] = useSearchParams()
  const tab: UserBookStatus = params.get('tab') === 'want' ? 'WANT_TO_READ' : 'READ'
  const [books, setBooks] = useState<UserBook[] | null>(null)

  useEffect(() => {
    setBooks(null)
    bookApi.mine(tab).then(setBooks).catch(() => setBooks([]))
  }, [tab])

  return (
    <div className="page">
      <PageHeader title="서재" />
      <div className="tabs">
        <button className={tab === 'READ' ? 'active' : ''} onClick={() => setParams({})}>읽은 책</button>
        <button className={tab === 'WANT_TO_READ' ? 'active' : ''} onClick={() => setParams({ tab: 'want' })}>읽을 책</button>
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
