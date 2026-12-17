import { type ComponentType, lazy, StrictMode, Suspense } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from './App'
import { AuthProvider } from './lib/auth'
import { wakeServer } from './api/client'
import { DEMO_BASE, IS_DEMO } from './demo/demoMode'
import './styles/global.css'

// 배치 편집기: 개발 서버에서 ?edit=1. DEV 조건이 상수라 실제 빌드에는 코드가 안 들어감
const LayoutEditor = import.meta.env.DEV && editMode() ? lazy(() => import('./layout/LayoutEditor')) : null

/** 화면을 옮겨 다니면 ?edit=1 이 주소에서 빠지므로 탭 안에서 기억해 둠. ?edit=0 으로 끔 */
function editMode() {
  const q = new URLSearchParams(window.location.search).get('edit')
  if (q === '1') sessionStorage.setItem('bookclub.layoutEdit', '1')
  if (q === '0') sessionStorage.removeItem('bookclub.layoutEdit')
  return sessionStorage.getItem('bookclub.layoutEdit') === '1'
}

async function boot() {
  wakeServer()
  let DemoBadge: ComponentType | null = null
  // /demo 로 들어오면 서버 대신 브라우저 안 가짜 데이터로 돎 (일반 접속 번들에서 mockApi 제외)
  if (IS_DEMO) {
    const [{ installMockApi }, badgeMod] = await Promise.all([
      import('./demo/mockApi'),
      import('./demo/DemoBadge'),
    ])
    installMockApi()
    DemoBadge = badgeMod.default
  }

  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <BrowserRouter basename={IS_DEMO ? DEMO_BASE : undefined}>
        <AuthProvider>
          <App />
          {DemoBadge && <DemoBadge />}
          {LayoutEditor && <Suspense><LayoutEditor /></Suspense>}
        </AuthProvider>
      </BrowserRouter>
    </StrictMode>,
  )
}

void boot()
