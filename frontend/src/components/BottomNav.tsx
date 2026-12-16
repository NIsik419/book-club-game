import { NavLink, useLocation } from 'react-router-dom'
import { usePlacement } from '../layout/placement'

export default function BottomNav() {
  const place = usePlacement()
  // 로비에서만 배경 위에 떠 있고(자리는 layout.json), 다른 화면에서는 원래대로
  const inLobby = useLocation().pathname === '/lobby'
  return (
    <nav className="bottom-nav" {...(inLobby ? place('lobby.bottomNav') : {})}>
      <NavLink to="/lobby" className="nav-item">🏠<span>로비</span></NavLink>
      <NavLink to="/library" className="nav-item">📚<span>서재</span></NavLink>
      <NavLink to="/register" className="nav-item nav-register">＋<span>책 등록</span></NavLink>
      <NavLink to="/members" className="nav-item">👭<span>부원</span></NavLink>
      <NavLink to="/chat" className="nav-item">💬<span>대화</span></NavLink>
    </nav>
  )
}
