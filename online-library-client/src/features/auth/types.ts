export interface User {
  id: string
  email: string
  fullName: string
  roles: string[]
  authorities: string[]
}

export interface AuthClient {
  init: () => Promise<boolean>
  login: (redirectUri: string) => Promise<void>
  logout: (redirectUri: string) => Promise<void>
  getToken: () => Promise<string | null>
  onSessionLost: (listener: () => void) => () => void
}
