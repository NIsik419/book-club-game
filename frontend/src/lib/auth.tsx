import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { authApi, tokenStore } from '../api/client'
import type { Me } from '../api/types'

interface AuthState {
  me: Me | null
  loading: boolean
  refresh: () => Promise<Me | null>
  logout: () => void
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null)
  const [loading, setLoading] = useState(true)

  const refresh = useCallback(async () => {
    if (!tokenStore.get()) {
      setMe(null)
      setLoading(false)
      return null
    }
    try {
      const m = await authApi.me()
      setMe(m)
      return m
    } catch {
      setMe(null)
      return null
    } finally {
      setLoading(false)
    }
  }, [])

  const logout = useCallback(() => {
    tokenStore.clear()
    setMe(null)
  }, [])

  useEffect(() => {
    void refresh()
  }, [refresh])

  return <AuthContext.Provider value={{ me, loading, refresh, logout }}>{children}</AuthContext.Provider>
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
