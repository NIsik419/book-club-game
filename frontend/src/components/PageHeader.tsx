import { useNavigate } from 'react-router-dom'
import { BackIcon } from './NavIcons'

export default function PageHeader({
  title,
  back,
  fallback = '/lobby',
}: {
  title: string
  back?: boolean
  fallback?: string
}) {
  const navigate = useNavigate()
  const goBack = () => {
    const idx = (window.history.state as { idx?: number } | null)?.idx
    if (typeof idx === 'number' && idx > 0) navigate(-1)
    else navigate(fallback, { replace: true })
  }
  return (
    <header className="page-header">
      {back && (
        <button type="button" className="icon-btn back-btn" onClick={goBack} aria-label="뒤로 가기">
          <BackIcon />
        </button>
      )}
      <h1>{title}</h1>
    </header>
  )
}
