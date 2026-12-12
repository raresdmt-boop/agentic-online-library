import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { errorMessage } from '@/lib/api'
import * as authApi from './api'
import { authClient } from './authClient'
import { hasCallbackParams, stripCallbackParams } from './callback'
import { AuthContext } from './useAuth'
import type { User } from './types'

function toUri(path: string) {
  return `${window.location.origin}${path}`
}

function currentPath() {
  return window.location.pathname + window.location.search
}

interface Session {
  ready: boolean
  authenticated: boolean
  user: User | null
  profileError: string | null
  authFailed: boolean
}

const INITIAL: Session = {
  ready: false,
  authenticated: false,
  user: null,
  profileError: null,
  authFailed: false,
}
const SIGNED_OUT: Session = { ...INITIAL, ready: true }
const AUTH_FAILED: Session = { ...SIGNED_OUT, authFailed: true }

async function loadSession(): Promise<Session> {
  const returning = hasCallbackParams(new URL(window.location.href))
  const authenticated = await authClient.init().catch(() => false)
  if (returning) {
    window.history.replaceState(null, '', stripCallbackParams(new URL(window.location.href)))
  }
  if (!authenticated) {
    return returning ? AUTH_FAILED : SIGNED_OUT
  }
  try {
    return { ...SIGNED_OUT, authenticated, user: await authApi.getMe() }
  } catch (error) {
    return {
      ...SIGNED_OUT,
      authenticated,
      profileError: `Nu am putut încărca profilul: ${errorMessage(error)}`,
    }
  }
}

let sessionLoad: Promise<Session> | null = null

function loadSessionOnce(): Promise<Session> {
  sessionLoad ??= loadSession()
  return sessionLoad
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session>(INITIAL)

  useEffect(() => {
    let active = true
    const unsubscribe = authClient.onSessionLost(() => {
      if (active) {
        setSession(SIGNED_OUT)
      }
    })
    loadSessionOnce().then((loaded) => {
      if (active) {
        setSession(loaded)
      }
    })
    return () => {
      active = false
      unsubscribe()
    }
  }, [])

  const login = useCallback((redirectPath = currentPath()) => {
    return authClient.login(toUri(redirectPath))
  }, [])

  const logout = useCallback(() => authClient.logout(toUri('/')), [])

  if (!session.ready) {
    return null
  }

  return (
    <AuthContext.Provider
      value={{
        user: session.user,
        authenticated: session.authenticated,
        profileError: session.profileError,
        authFailed: session.authFailed,
        login,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}
