import { expect, test } from '@playwright/test'
import { KEYCLOAK_AUTH_URL, TEST_PASSWORD, mockApi, mockConfig, member } from './mock-api.ts'
import { mockKeycloak } from './mock-keycloak.ts'

test('login prin Keycloak: redirect, întoarcere cu numele, Bearer către API, ieșire', async ({ page }) => {
  // Arrange
  await mockConfig(page)
  const api = await mockApi(page)
  const keycloak = await mockKeycloak(page)

  // Act: vizitator anonim
  await page.goto('/')

  // Assert
  await expect(page.getByRole('button', { name: 'Autentificare' })).toBeVisible()
  await expect(page.getByTestId('user-name')).toHaveCount(0)
  expect(api.meAuthorization).toHaveLength(0)

  // Act: click pe autentificare
  await page.getByRole('button', { name: 'Autentificare' }).click()

  // Assert: pagina simulată Keycloak, cu PKCE, întoarcere pe aplicație
  await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
  await expect(page.getByRole('heading', { name: 'Autentificare Keycloak' })).toBeVisible()
  const authUrl = new URL(page.url())
  expect(authUrl.pathname).toBe('/realms/online-library/protocol/openid-connect/auth')
  const params = authUrl.searchParams
  expect(params.get('client_id')).toBe('online-library-client')
  expect(params.get('code_challenge_method')).toBe('S256')
  expect(params.get('code_challenge')).toBeTruthy()
  expect(params.get('redirect_uri')).toBe('http://localhost:5178/')

  // Act: credențialele se introduc doar pe pagina Keycloak
  await page.getByLabel('Email').fill(member.email)
  await page.getByLabel('Parolă').fill(TEST_PASSWORD)
  await page.getByRole('button', { name: 'Sign In' }).click()

  // Assert
  await expect(page.getByTestId('user-name')).toHaveText(member.fullName)
  await expect(page.getByRole('button', { name: 'Autentificare' })).toHaveCount(0)
  await expect(page).toHaveURL('http://localhost:5178/')
  expect(keycloak.passwordLeaks).toEqual([])
  expect(keycloak.tokenRequests).toHaveLength(1)
  expect(keycloak.tokenRequests[0].get('grant_type')).toBe('authorization_code')
  expect(keycloak.tokenRequests[0].get('code')).toBe('login-code')
  expect(keycloak.tokenRequests[0].get('code_verifier')).toBeTruthy()
  expect(api.meAuthorization.at(-1)).toBe(`Bearer ${keycloak.accessToken}`)

  // Act: ieșire din cont
  await page.getByRole('button', { name: 'Ieși din cont' }).click()

  // Assert
  await expect(page.getByRole('button', { name: 'Autentificare' })).toBeVisible()
  await expect(page.getByTestId('user-name')).toHaveCount(0)
  expect(keycloak.sessionActive()).toBe(false)
})
