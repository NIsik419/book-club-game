import { useNavigate } from 'react-router-dom'

export default function NotFoundPage() {
  const navigate = useNavigate()
  return (
    <div className="soft-fallback">
      <div className="soft-fallback-card">
        <h1>여긴 없는 페이지야</h1>
        <p className="muted">책장 너머엔 아무것도 없네. 동아리방으로 돌아갈까?</p>
        <button className="primary" onClick={() => navigate('/lobby', { replace: true })}>로비로</button>
      </div>
    </div>
  )
}
