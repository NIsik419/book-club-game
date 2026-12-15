import { NavLink } from 'react-router-dom'

export default function BottomNav() {
  return (
    <nav className="bottom-nav">
      <NavLink to="/lobby" className="nav-item">🏠<span>로비</span></NavLink>
      <NavLink to="/library" className="nav-item">📚<span>서재</span></NavLink>
      <NavLink to="/register" className="nav-item nav-register">＋<span>책 등록</span></NavLink>
      <NavLink to="/members" className="nav-item">👭<span>부원</span></NavLink>
      <NavLink to="/chat" className="nav-item">💬<span>대화</span></NavLink>
    </nav>
  )
}
