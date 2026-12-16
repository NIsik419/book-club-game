import { Navigate, Route, Routes } from 'react-router-dom'
import AppShell, { RequireAuth } from './components/AppShell'
import BookDetailPage from './pages/BookDetailPage'
import CardCollectionPage from './pages/CardCollectionPage'
import ChatListPage from './pages/ChatListPage'
import ChatRoomPage from './pages/ChatRoomPage'
import HeroineProfilePage from './pages/HeroineProfilePage'
import LibraryPage from './pages/LibraryPage'
import LobbyPage from './pages/LobbyPage'
import LoginPage from './pages/LoginPage'
import MembersPage from './pages/MembersPage'
import ProloguePage from './pages/ProloguePage'
import RecommendationsPage from './pages/RecommendationsPage'
import RegisterPage from './pages/RegisterPage'
import SplashPage from './pages/SplashPage'
import TutorialPage from './pages/TutorialPage'

/** 화면 흐름: 스플래시 → 로그인 → 프롤로그 → 첫 책 튜토리얼 → 로비 */
export default function App() {
  return (
    <div className="app-frame">
      <Routes>
        <Route path="/" element={<SplashPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/prologue" element={<RequireAuth><ProloguePage /></RequireAuth>} />
        <Route path="/tutorial" element={<RequireAuth><TutorialPage /></RequireAuth>} />
        <Route path="/chat/:code" element={<RequireAuth><ChatRoomPage /></RequireAuth>} />
        <Route element={<AppShell />}>
          <Route path="/lobby" element={<LobbyPage />} />
          <Route path="/library" element={<LibraryPage />} />
          <Route path="/library/:id" element={<BookDetailPage />} />
          <Route path="/recommendations" element={<RecommendationsPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/members" element={<MembersPage />} />
          <Route path="/members/:code" element={<HeroineProfilePage />} />
          <Route path="/cards" element={<CardCollectionPage />} />
          <Route path="/chat" element={<ChatListPage />} />
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </div>
  )
}
