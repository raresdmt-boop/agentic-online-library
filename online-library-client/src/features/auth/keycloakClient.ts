import Keycloak from 'keycloak-js'
import { getConfig } from '@/lib/config'
import type { AuthClient } from './types'

let instance: Keycloak | null = null
const sessionLostListeners = new Set<() => void>()

function notifySessionLost() {
  sessionLostListeners.forEach((listener) => listener())
}

function getKeycloak(): Keycloak {
  if (instance === null) {
    const config = getConfig()
    instance = new Keycloak({
      url: config.keycloakUrl,
      realm: config.realm,
      clientId: config.clientId,
    })
    instance.onTokenExpired = () => {
      getKeycloak().updateToken(MIN_VALIDITY_SECONDS).catch(notifySessionLost)
    }
  }
  return instance
}

const MIN_VALIDITY_SECONDS = 30

let initialization: Promise<boolean> | null = null

export const keycloakClient: AuthClient = {
  init() {
    if (initialization === null) {
      initialization = getKeycloak().init({
        onLoad: 'check-sso',
        pkceMethod: 'S256',
        checkLoginIframe: false,
        silentCheckSsoRedirectUri: `${window.location.origin}/silent-check-sso.html`,
      })
    }
    return initialization
  },

  login(redirectUri) {
    return getKeycloak().login({ redirectUri })
  },

  logout(redirectUri) {
    return getKeycloak().logout({ redirectUri })
  },

  async getToken() {
    const keycloak = getKeycloak()
    if (!keycloak.authenticated) {
      return null
    }
    try {
      await keycloak.updateToken(MIN_VALIDITY_SECONDS)
    } catch {
      notifySessionLost()
      return null
    }
    return getKeycloak().token ?? null
  },

  onSessionLost(listener) {
    sessionLostListeners.add(listener)
    return () => {
      sessionLostListeners.delete(listener)
    }
  },
}
