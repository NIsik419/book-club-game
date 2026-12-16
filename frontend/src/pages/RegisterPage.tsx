import { useLocation, useNavigate } from 'react-router-dom'
import type { BookSearchItem } from '../api/types'
import PageHeader from '../components/PageHeader'
import RegisterFlow from '../components/RegisterFlow'
import { useAuth } from '../lib/auth'

export default function RegisterPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const { refresh } = useAuth()
  const initialBook = (location.state as { initialBook?: BookSearchItem } | null)?.initialBook

  return (
    <div className="page">
      <PageHeader title="책 등록" />
      <RegisterFlow
        key={initialBook?.isbn13 ?? 'new'}
        initialBook={initialBook}
        onWantToRead={(saved) => navigate(`/library/${saved.id}`)}
        onFinished={async () => {
          await refresh()
          navigate('/lobby')
        }}
      />
    </div>
  )
}
