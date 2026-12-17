import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { ApiError, authApi, tokenStore } from '../api/client'
import type { Me } from '../api/types'

interface AuthState {
  me: Me | null
  loading: boolean
  /** 타임아웃·네트워크 오류 등 실제 401 이 아닌 연결 실패 (로그아웃으로 처리하지 않음) */
  connectionError: boolean
  refresh: () => Promise<Me | null>
  logout: () => void
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null)
  const [loading, setLoading] = useState(true)
  const [connectionError, setConnectionError] = useState(false)

  const refresh = useCallback(async () => {
    if (!tokenStore.get()) {
      setMe(null)
      setConnectionError(false)
      setLoading(false)
      return null
    }
    setLoading(true)
    setConnectionError(false)
    try {
      const m = await authApi.me()
      setMe(m)
      setConnectionError(false)
      return m
    } catch (err) {
      // 진짜 401 만 로그아웃 처리. 타임아웃·네트워크 오류는 토큰을 유지하고 재시도할 수 있게 둔다.
      if (err instanceof ApiError && err.status === 401) {
        tokenStore.clear()
        setMe(null)
        setConnectionError(false)
        return null
      }
      setConnectionError(true)
      return null
    } finally {
      setLoading(false)
    }
  }, [])

  const logout = useCallback(() => {
    tokenStore.clear()
    setMe(null)
    setConnectionError(false)
  }, [])

  useEffect(() => {
    void refresh()
  }, [refresh])

  return (
    <AuthContext.Provider value={{ me, loading, connectionError, refresh, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('AuthProvider 밖에서 useAuth 사용')
  return ctx
}

/** 로그인 직후/스플래시에서 어디로 보낼지: 프롤로그 → 튜토리얼 → 로비 */
export function nextRouteFor(me: Me | null): string {
  if (!me) return '/login'
  if (!me.prologueSeen) return '/prologue'
  if (!me.tutorialDone) return '/tutorial'
  return '/lobby'
}
