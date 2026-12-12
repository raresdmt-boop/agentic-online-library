import { createContext, useContext } from 'react'
import type { User } from './types'

export interface AuthContextValue {
  /** Fals cât timp check-sso nu s-a încheiat: paginile publice se arată deja, sesiunea încă nu se știe. */
  ready: boolean
  user: User | null
  authenticated: boolean
  profileError: string | null
  authFailed: boolean
  login: (redirectPath?: string) => Promise<void>
  logout: () => Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function useAuth() {
  const context = useContext(AuthContext)
  if (context === null) {
    throw new Error('useAuth must be used inside AuthProvider')
  }
  return context
}
