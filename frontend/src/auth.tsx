import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { api, setAccessToken } from './api'
import type { Session } from './types'

const STORAGE_KEY = 'stocklock.session'

interface AuthContextValue {
  session: Session | null
  signIn(username: string, password: string): Promise<void>
  signUp(username: string, email: string, password: string): Promise<void>
  signOut(): void
}

const AuthContext = createContext<AuthContextValue | null>(null)

function readSession(): Session | null {
  try {
    const value = localStorage.getItem(STORAGE_KEY)
    if (!value) return null
    const session = JSON.parse(value) as Session
    return session.expiresAt > Date.now() ? session : null
  } catch {
    return null
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(readSession)

  const saveSession = useCallback((response: Omit<Session, 'expiresAt'>) => {
    const next = { ...response, expiresAt: Date.now() + response.expiresInMs }
    setAccessToken(next.accessToken)
    localStorage.setItem(STORAGE_KEY, JSON.stringify(next))
    setSession(next)
  }, [])

  const signIn = useCallback(
    async (username: string, password: string) => saveSession(await api.login(username, password)),
    [saveSession],
  )

  const signUp = useCallback(
    async (username: string, email: string, password: string) =>
      saveSession(await api.register(username, email, password)),
    [saveSession],
  )

  const signOut = useCallback(() => {
    setAccessToken(null)
    localStorage.removeItem(STORAGE_KEY)
    setSession(null)
  }, [])

  useEffect(() => {
    setAccessToken(session?.accessToken ?? null)
    const handleUnauthorized = () => signOut()
    window.addEventListener('stocklock:unauthorized', handleUnauthorized)
    return () => window.removeEventListener('stocklock:unauthorized', handleUnauthorized)
  }, [session, signOut])

  const value = useMemo(() => ({ session, signIn, signUp, signOut }), [session, signIn, signUp, signOut])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
