import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from './App'
import { AuthProvider } from './lib/auth'
import { DEMO_BASE, IS_DEMO } from './demo/demoMode'
import { installMockApi } from './demo/mockApi'
import DemoBadge from './demo/DemoBadge'
import './styles/global.css'

// /demo 로 들어오면 서버 대신 브라우저 안 가짜 데이터로 돎
if (IS_DEMO) installMockApi()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter basename={IS_DEMO ? DEMO_BASE : undefined}>
      <AuthProvider>
        <App />
        {IS_DEMO && <DemoBadge />}
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>,
)
