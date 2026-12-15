import { useNavigate } from 'react-router-dom'

export default function PageHeader({ title, back }: { title: string; back?: boolean }) {
  const navigate = useNavigate()
  return (
    <header className="page-header">
      {back && <button className="icon-btn" onClick={() => navigate(-1)}>‹</button>}
      <h1>{title}</h1>
    </header>
  )
}
