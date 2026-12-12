import type { Page } from '@playwright/test'
import { CLIENT_ID, KEYCLOAK_URL, OIDC, REALM, member } from './mock-api.ts'

function base64url(value: unknown) {
  return Buffer.from(JSON.stringify(value)).toString('base64url')
}

// Token „de decor", doar pentru interceptarea din browserul de test: keycloak-js îl decodează,
// nu îl verifică; API-ul este și el simulat.
function fakeJwt(subject: string, lifetimeSeconds: number) {
  const now = Math.floor(Date.now() / 1000)
  const payload = {
    sub: subject,
    iss: `${KEYCLOAK_URL}/realms/${REALM}`,
    azp: CLIENT_ID,
    iat: now,
    exp: now + lifetimeSeconds,
    name: member.fullName,
    email: member.email,
  }
  return `${base64url({ alg: 'none', typ: 'JWT' })}.${base64url(payload)}.mock-signature`
}

export interface MockKeycloak {
  accessToken: string
  /** Adresele paginii de autorizare cerute în navigarea principală. */
  authNavigations: string[]
  /** Corpurile cererilor către endpoint-ul de token. */
  tokenRequests: URLSearchParams[]
  /** Cereri trimise către adresele aplicației sau ale API-ului care conțin parola. */
  passwordLeaks: string[]
  sessionActive: () => boolean
  /** Când e true, reîmprospătarea tokenului primește 400 invalid_grant (sesiune pierdută). */
  refreshRefused: boolean
}

interface Options {
  tokenStatus?: number
  /** Durata tokenului de acces, în secunde; sub 30, clientul îl reîmprospătează la fiecare cerere. */
  accessLifetime?: number
}

export async function mockKeycloak(page: Page, options: Options = {}): Promise<MockKeycloak> {
  let session = false
  const accessLifetime = options.accessLifetime ?? 300
  const accessToken = fakeJwt(member.id, accessLifetime)
  const state: MockKeycloak = {
    accessToken,
    authNavigations: [],
    tokenRequests: [],
    passwordLeaks: [],
    sessionActive: () => session,
    refreshRefused: false,
  }

  page.on('request', (request) => {
    if (
      request.isNavigationRequest() &&
      request.frame() === page.mainFrame() &&
      request.url().startsWith(`${OIDC}/auth`)
    ) {
      state.authNavigations.push(request.url())
    }
  })

  // Parola se scrie doar în pagina simulată Keycloak; orice altă destinație o arată aici.
  page.on('request', (request) => {
    if (!request.url().startsWith(KEYCLOAK_URL) && (request.postData() ?? request.url()).includes('parola-de-test')) {
      state.passwordLeaks.push(request.url())
    }
  })

  await page.route(`${OIDC}/3p-cookies/*`, (route) =>
    route.fulfill({
      contentType: 'text/html',
      body: "<script>parent.postMessage('supported', '*')</script>",
    }),
  )

  await page.route(`${OIDC}/auth?*`, (route) => {
    const params = new URL(route.request().url()).searchParams
    const redirectUri = params.get('redirect_uri') ?? '/'
    const returnState = params.get('state') ?? ''
    if (params.get('prompt') === 'none') {
      const result = session ? 'code=sso-code&session_state=s1' : 'error=login_required'
      return route.fulfill({
        status: 302,
        headers: { location: `${redirectUri}#state=${returnState}&${result}` },
      })
    }
    return route.fulfill({
      contentType: 'text/html',
      body: `<!doctype html><meta charset="utf-8"><title>Keycloak (simulat)</title>
        <h1>Autentificare Keycloak</h1>
        <form method="post" action="${OIDC}/login-actions/authenticate">
          <input type="hidden" name="redirect_uri" value="${redirectUri}">
          <input type="hidden" name="state" value="${returnState}">
          <label>Email <input name="username" type="text"></label>
          <label>Parolă <input name="password" type="password"></label>
          <button type="submit">Sign In</button>
        </form>`,
    })
  })

  await page.route(`${OIDC}/login-actions/authenticate`, (route) => {
    const form = new URLSearchParams(route.request().postData() ?? '')
    session = true
    return route.fulfill({
      status: 302,
      headers: {
        location: `${form.get('redirect_uri')}#state=${form.get('state')}&code=login-code&session_state=s1`,
      },
    })
  })

  await page.route(`${OIDC}/token`, (route) => {
    const request = route.request()
    if (request.method() === 'OPTIONS') {
      return route.fulfill({
        status: 204,
        headers: {
          'access-control-allow-origin': request.headers()['origin'] ?? '*',
          'access-control-allow-headers': '*',
          'access-control-allow-methods': '*',
        },
      })
    }
    const form = new URLSearchParams(request.postData() ?? '')
    state.tokenRequests.push(form)
    const headers = {
      'access-control-allow-origin': request.headers()['origin'] ?? '*',
      'access-control-allow-credentials': 'true',
    }
    const refused = state.refreshRefused && form.get('grant_type') === 'refresh_token'
    const status = refused ? 400 : (options.tokenStatus ?? 200)
    if (status !== 200) {
      return route.fulfill({
        status,
        headers,
        contentType: 'application/json',
        body: JSON.stringify({ error: 'invalid_grant' }),
      })
    }
    return route.fulfill({
      status: 200,
      headers,
      contentType: 'application/json',
      body: JSON.stringify({
        access_token: accessToken,
        refresh_token: fakeJwt(member.id, 1800),
        token_type: 'Bearer',
        expires_in: accessLifetime,
        refresh_expires_in: 1800,
        session_state: 's1',
      }),
    })
  })

  await page.route(`${OIDC}/logout?*`, (route) => {
    session = false
    const params = new URL(route.request().url()).searchParams
    return route.fulfill({
      status: 302,
      headers: { location: params.get('post_logout_redirect_uri') ?? '/' },
    })
  })

  return state
}
