import type { Page, Route } from '@playwright/test'

// Porturi pe care nu ascultă nimic: o cerere neinterceptată nu ajunge la un serviciu real.
export const API_URL = 'http://localhost:18070'
export const KEYCLOAK_URL = 'http://localhost:18170'
export const REALM = 'online-library'
export const CLIENT_ID = 'online-library-client'
export const OIDC = `${KEYCLOAK_URL}/realms/${REALM}/protocol/openid-connect`
export const KEYCLOAK_AUTH_URL = `${OIDC}/auth`
export const TEST_PASSWORD = 'parola-de-test-nu-ajunge-in-aplicatie'

export const member = {
  id: 'b1c2d3e4-0000-4000-8000-000000000001',
  email: 'ana@example.com',
  fullName: 'Ana Popescu',
  roles: ['MEMBER'],
  authorities: ['LOAN_CREATE', 'LOAN_READ_OWN'],
}

const cors = {
  'access-control-allow-origin': '*',
  'access-control-allow-headers': '*',
  'access-control-allow-methods': '*',
}

/** `headers` adaugă antete sau înlocuiește content-type-ul implicit. */
export function jsonResponse(route: Route, status: number, body: unknown, headers: Record<string, string> = {}) {
  return route.fulfill({
    status,
    headers: { ...cors, 'content-type': 'application/json', ...headers },
    body: JSON.stringify(body),
  })
}

// realm și clientId rămân cele din public/config.json; se mută doar adresele serviciilor.
export async function mockConfig(page: Page) {
  await page.route('**/config.json', async (route) => {
    const response = await route.fetch()
    return route.fulfill({
      response,
      json: { ...(await response.json()), apiUrl: API_URL, aiUrl: API_URL, keycloakUrl: KEYCLOAK_URL },
    })
  })
}

export interface MockApi {
  /** Valorile antetului Authorization primite de GET /api/users/me. */
  meAuthorization: (string | undefined)[]
}

export async function mockApi(page: Page, user: typeof member = member): Promise<MockApi> {
  const seen: MockApi = { meAuthorization: [] }
  await page.route(`${API_URL}/api/**`, async (route) => {
    const request = route.request()
    const path = new URL(request.url()).pathname
    if (request.method() === 'OPTIONS') {
      return route.fulfill({ status: 204, headers: cors })
    }
    if (path === '/api/users/me' && request.method() === 'GET') {
      seen.meAuthorization.push(request.headers()['authorization'])
      return jsonResponse(route, 200, user)
    }
    return jsonResponse(route, 404, { status: 404, title: 'Not Found', detail: 'Nu există' })
  })
  return seen
}
