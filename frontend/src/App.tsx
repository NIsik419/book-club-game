import { lazy, Suspense, type ReactNode } from 'react'
import { Route, Routes } from 'react-router-dom'
import AppShell, { RequireAuth } from './components/AppShell'
import ErrorBoundary from './components/ErrorBoundary'
import RateLimitToast from './components/RateLimitToast'
import LoginPage from './pages/LoginPage'
import NotFoundPage from './pages/NotFoundPage'
import SplashPage from './pages/SplashPage'

const BookDetailPage = lazy(() => import('./pages/BookDetailPage'))
const BookmarkShopPage = lazy(() => import('./pages/BookmarkShopPage'))
const CardCollectionPage = lazy(() => import('./pages/CardCollectionPage'))
const ChatListPage = lazy(() => import('./pages/ChatListPage'))
const ChatRoomPage = lazy(() => import('./pages/ChatRoomPage'))
const HeroineProfilePage = lazy(() => import('./pages/HeroineProfilePage'))
const LibraryPage = lazy(() => import('./pages/LibraryPage'))
const LobbyPage = lazy(() => import('./pages/LobbyPage'))
const MembersPage = lazy(() => import('./pages/MembersPage'))
const ProloguePage = lazy(() => import('./pages/ProloguePage'))
const RecommendationsPage = lazy(() => import('./pages/RecommendationsPage'))
const RegisterPage = lazy(() => import('./pages/RegisterPage'))
const SettingsPage = lazy(() => import('./pages/SettingsPage'))
const TutorialPage = lazy(() => import('./pages/TutorialPage'))

const PAGE_FALLBACK = <div className="center muted">불러오는 중…</div>

function Lazy({ children }: { children: ReactNode }) {
  return <Suspense fallback={PAGE_FALLBACK}>{children}</Suspense>
}

/** 화면 흐름: 스플래시 → 로그인 → 프롤로그 → 첫 책 튜토리얼 → 로비 */
export default function App() {
  return (
    <div className="app-frame">
      <RateLimitToast />
      <ErrorBoundary>
        <Routes>
          <Route path="/" element={<SplashPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/prologue" element={<RequireAuth><Lazy><ProloguePage /></Lazy></RequireAuth>} />
          <Route path="/tutorial" element={<RequireAuth><Lazy><TutorialPage /></Lazy></RequireAuth>} />
          <Route path="/chat/:code" element={<RequireAuth><Lazy><ChatRoomPage /></Lazy></RequireAuth>} />
          <Route element={<AppShell />}>
            <Route path="/lobby" element={<Lazy><LobbyPage /></Lazy>} />
            <Route path="/library" element={<Lazy><LibraryPage /></Lazy>} />
            <Route path="/library/:id" element={<Lazy><BookDetailPage /></Lazy>} />
            <Route path="/recommendations" element={<Lazy><RecommendationsPage /></Lazy>} />
            <Route path="/bookmarks" element={<Lazy><BookmarkShopPage /></Lazy>} />
            <Route path="/register" element={<Lazy><RegisterPage /></Lazy>} />
            <Route path="/members" element={<Lazy><MembersPage /></Lazy>} />
            <Route path="/members/:code" element={<Lazy><HeroineProfilePage /></Lazy>} />
            <Route path="/cards" element={<Lazy><CardCollectionPage /></Lazy>} />
            <Route path="/chat" element={<Lazy><ChatListPage /></Lazy>} />
            <Route path="/settings" element={<Lazy><SettingsPage /></Lazy>} />
          </Route>
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </ErrorBoundary>
    </div>
  )
}
