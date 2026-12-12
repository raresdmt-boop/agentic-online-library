import { expect, test, type Page } from '@playwright/test'
import { TEST_PASSWORD, member, mockApi, mockConfig } from './mock-api.ts'
import { books, mockCatalog, type CatalogMock } from './mock-catalog.ts'
import { mockKeycloak } from './mock-keycloak.ts'

const librarian = {
  ...member,
  email: 'bib@example.com',
  fullName: 'Bogdan Bibliotecaru',
  roles: ['LIBRARIAN'],
  authorities: ['BOOK_WRITE', 'AUTHOR_WRITE', 'LOAN_READ_ALL', 'LOAN_MANAGE'],
}

const serverError = { status: 500, title: 'Internal Server Error', detail: 'Unexpected server error' }
const invalidToken = { status: 401, title: 'Unauthorized', detail: 'Token invalid sau expirat' }

const firstPageTitles = books.slice(0, 12).map((item) => item.title)

async function setup(page: Page, data: typeof books = books, user: typeof member = member) {
  await mockConfig(page)
  const api = await mockApi(page, user)
  const catalog = await mockCatalog(page, data)
  const keycloak = await mockKeycloak(page)
  return { api, catalog, keycloak }
}

async function signIn(page: Page, user: typeof member) {
  await page.getByTestId('login-link').click()
  await page.getByLabel('Email').fill(user.email)
  await page.getByLabel('Parolă').fill(TEST_PASSWORD)
  await page.getByRole('button', { name: 'Sign In' }).click()
  await expect(page.getByTestId('user-name')).toHaveText(user.fullName)
}

const cardTitles = (page: Page) => page.getByTestId('book-card').getByRole('heading')
const card = (page: Page, title: string) =>
  page.getByTestId('book-card').filter({ has: page.getByRole('heading', { name: title, exact: true }) })
const lastQuery = (catalog: CatalogMock) => catalog.bookRequests.at(-1)?.query
// StrictMode poate trimite aceeași cerere de două ori: se compară cererile distincte.
const distinctQueries = (catalog: CatalogMock) =>
  [...new Set(catalog.bookRequests.map((request) => JSON.stringify(request.query)))].map(
    (query) => JSON.parse(query) as Record<string, string>,
  )

test('vizitatorul anonim vede catalogul, fără cont și fără token', async ({ page }) => {
  // Arrange
  const { api, catalog } = await setup(page)

  // Act
  await page.goto('/')

  // Assert
  await expect(page.getByTestId('login-link')).toBeVisible()
  await expect(page.getByTestId('book-list')).toBeVisible()
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  await expect(page.getByTestId('author-filter').locator('option')).toHaveText([
    'Toți autorii',
    'Ioan Petru Culianu',
    'Liviu Rebreanu',
    'Mircea Eliade',
  ])
  await expect(page.getByTestId('user-name')).toHaveCount(0)
  await expect(page).toHaveURL('http://localhost:5178/')
  expect(distinctQueries(catalog)).toEqual([{ page: '0' }])
  expect(catalog.authorRequests.length).toBeGreaterThan(0)
  expect(catalog.authorRequests.every((header) => header === undefined)).toBe(true)
  expect(catalog.bookRequests.every((request) => request.authorization === undefined)).toBe(true)
  expect(api.meAuthorization).toHaveLength(0)
})

test('o carte cu doi autori îi afișează pe amândoi', async ({ page }) => {
  // Arrange
  await setup(page)

  // Act
  await page.goto('/')

  // Assert
  await expect(card(page, 'Dicționar al religiilor').getByTestId('book-authors')).toHaveText(
    'Mircea Eliade, Ioan Petru Culianu',
  )
  await expect(card(page, 'Ion').getByTestId('book-authors')).toHaveText('Liviu Rebreanu')
})

test('fiecare carte arată exemplarele disponibile din total, inclusiv zero', async ({ page }) => {
  // Arrange
  await setup(page)

  // Act
  await page.goto('/')

  // Assert
  await expect(card(page, 'Adam și Eva').getByTestId('available-copies')).toHaveText(
    'Exemplare disponibile: 0 din 2',
  )
  await expect(card(page, 'Ciuleandra').getByTestId('available-copies')).toHaveText(
    'Exemplare disponibile: 1 din 4',
  )
})

test('cât timp cărțile se încarcă apare scheletul, nu lista goală', async ({ page }) => {
  // Arrange
  const { catalog } = await setup(page)
  let release = () => {}
  catalog.booksGate = new Promise<void>((resolve) => {
    release = resolve
  })

  // Act
  await page.goto('/')

  // Assert
  await expect(page.getByTestId('catalog-loading')).toBeVisible()
  await expect(page.getByTestId('book-list')).toHaveCount(0)
  await expect(page.getByTestId('catalog-empty')).toHaveCount(0)
  await expect(page.getByTestId('catalog-error')).toHaveCount(0)

  // Act
  release()

  // Assert
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  await expect(page.getByTestId('catalog-loading')).toHaveCount(0)
})

test('catalog fără cărți: mesajul de listă goală, fără listă și fără paginare', async ({ page }) => {
  // Arrange
  await setup(page, [])

  // Act
  await page.goto('/')

  // Assert
  await expect(page.getByTestId('catalog-empty')).toHaveText('Nu există cărți pentru criteriile alese.')
  await expect(page.getByTestId('book-list')).toHaveCount(0)
  await expect(page.getByTestId('page-info')).toHaveCount(0)
  await expect(page.getByTestId('catalog-loading')).toHaveCount(0)
  await expect(page.getByTestId('catalog-error')).toHaveCount(0)
})

test('căutarea trimite search abia la trimiterea formularului și se poate șterge', async ({ page }) => {
  // Arrange
  const { catalog } = await setup(page)
  await page.goto('/')
  await expect(cardTitles(page)).toHaveText(firstPageTitles)

  // Act: tastare literă cu literă, apoi „Caută”
  await page.getByTestId('search-input').pressSequentially('noaptea')
  await page.getByTestId('search-submit').click()

  // Assert: nicio cerere intermediară
  await expect(cardTitles(page)).toHaveText(['Noaptea de Sânziene'])
  expect(distinctQueries(catalog)).toEqual([{ page: '0' }, { search: 'noaptea', page: '0' }])

  // Act: căutare fără rezultate
  await page.getByTestId('search-input').fill('inexistent')
  await page.getByTestId('search-submit').click()

  // Assert
  await expect(page.getByTestId('catalog-empty')).toBeVisible()
  await expect(page.getByTestId('book-list')).toHaveCount(0)

  // Act: câmp golit
  const before = catalog.bookRequests.length
  await page.getByTestId('search-input').fill('')
  await page.getByTestId('search-submit').click()

  // Assert: parametrul search dispare
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  expect(catalog.bookRequests.length).toBeGreaterThan(before)
  expect(lastQuery(catalog)).toEqual({ page: '0' })
})

test('filtrul pe autor trimite authorId, iar „Toți autorii” îl scoate', async ({ page }) => {
  // Arrange
  const { catalog } = await setup(page)
  await page.goto('/')
  await expect(cardTitles(page)).toHaveText(firstPageTitles)

  // Act
  await page.getByTestId('author-filter').selectOption({ label: 'Ioan Petru Culianu' })

  // Assert: cartea comună apare cu ambii autori și sub filtrul unuia dintre ei
  await expect(cardTitles(page)).toHaveText(['Dicționar al religiilor'])
  await expect(page.getByTestId('book-authors')).toHaveText('Mircea Eliade, Ioan Petru Culianu')
  expect(lastQuery(catalog)).toEqual({ authorId: '1', page: '0' })

  // Act
  await page.getByTestId('author-filter').selectOption({ label: 'Toți autorii' })

  // Assert
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  expect(lastQuery(catalog)).toEqual({ page: '0' })
})

test('paginarea: înainte și înapoi, cu butoanele dezactivate la capete', async ({ page }) => {
  // Arrange
  const { catalog } = await setup(page)
  const previous = page.getByRole('button', { name: 'Înapoi' })
  const next = page.getByRole('button', { name: 'Înainte' })

  // Act
  await page.goto('/')

  // Assert
  await expect(page.getByTestId('page-info')).toHaveText('Pagina 1 din 2 · Total: 13')
  await expect(previous).toBeDisabled()
  await expect(next).toBeEnabled()

  // Act
  await next.click()

  // Assert
  await expect(page.getByTestId('page-info')).toHaveText('Pagina 2 din 2 · Total: 13')
  await expect(cardTitles(page)).toHaveText(['Șarpele'])
  await expect(next).toBeDisabled()
  await expect(previous).toBeEnabled()
  expect(lastQuery(catalog)).toEqual({ page: '1' })

  // Act
  await previous.click()

  // Assert
  await expect(page.getByTestId('page-info')).toHaveText('Pagina 1 din 2 · Total: 13')
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  expect(lastQuery(catalog)).toEqual({ page: '0' })
})

test('catalogul se micșorează: pagina dispărută duce la ultima pagină validă', async ({ page }) => {
  // Arrange
  const data = [...books]
  const { catalog } = await setup(page, data)
  await page.goto('/')
  await expect(page.getByTestId('page-info')).toHaveText('Pagina 1 din 2 · Total: 13')

  // Act: o carte dispare de pe server, apoi se cere pagina cu indexul 1
  data.splice(0, 1)
  await page.getByRole('button', { name: 'Înainte' }).click()

  // Assert
  await expect(page.getByTestId('page-info')).toHaveText('Pagina 1 din 1 · Total: 12')
  await expect(cardTitles(page)).toHaveText(books.slice(1).map((item) => item.title))
  await expect(page.getByTestId('catalog-empty')).toHaveCount(0)
  expect(catalog.bookRequests.some((request) => request.query.page === '1')).toBe(true)
  expect(lastQuery(catalog)).toEqual({ page: '0' })
})

test('o căutare nouă și alegerea unui autor revin la prima pagină', async ({ page }) => {
  // Arrange
  const { catalog } = await setup(page)
  await page.goto('/')
  await page.getByRole('button', { name: 'Înainte' }).click()
  await expect(cardTitles(page)).toHaveText(['Șarpele'])

  // Act: căutare de pe pagina 2
  await page.getByTestId('search-input').fill('a')
  await page.getByTestId('search-submit').click()

  // Assert
  await expect(page.getByTestId('page-info')).toContainText('Pagina 1 din')
  expect(lastQuery(catalog)).toEqual({ search: 'a', page: '0' })

  // Act: alegere de autor de pe pagina 2
  await page.getByTestId('search-input').fill('')
  await page.getByTestId('search-submit').click()
  await page.getByRole('button', { name: 'Înainte' }).click()
  await expect(cardTitles(page)).toHaveText(['Șarpele'])
  await page.getByTestId('author-filter').selectOption({ label: 'Liviu Rebreanu' })

  // Assert
  await expect(page.getByTestId('page-info')).toHaveText('Pagina 1 din 1 · Total: 6')
  expect(lastQuery(catalog)).toEqual({ authorId: '2', page: '0' })
})

const bookProblems = [
  { status: 400, title: 'Bad Request', detail: 'Parametri invalizi' },
  serverError,
]

for (const problem of bookProblems) {
  test(`GET /api/books cu ${problem.status}: mesajul serverului, apoi „Încearcă din nou”`, async ({ page }) => {
    // Arrange
    const { catalog } = await setup(page)
    catalog.booksProblem = problem

    // Act
    await page.goto('/')

    // Assert
    const error = page.getByTestId('catalog-error')
    await expect(error.getByRole('alert')).toHaveText(problem.detail)
    await expect(page.getByTestId('book-list')).toHaveCount(0)
    await expect(page.getByTestId('catalog-empty')).toHaveCount(0)
    await expect(page.getByTestId('catalog-loading')).toHaveCount(0)
    await expect(page.getByTestId('search-input')).toBeVisible()
    await expect(page.getByTestId('authors-error')).toHaveCount(0)

    // Act
    catalog.booksProblem = null
    const before = catalog.bookRequests.length
    await error.getByRole('button', { name: 'Încearcă din nou' }).click()

    // Assert
    await expect(cardTitles(page)).toHaveText(firstPageTitles)
    await expect(error).toHaveCount(0)
    expect(catalog.bookRequests.length).toBeGreaterThan(before)
  })
}

for (const problem of [invalidToken, serverError]) {
  test(`GET /api/authors cu ${problem.status}: mesajul serverului, cărțile rămân, apoi reîncercare`, async ({
    page,
  }) => {
    // Arrange
    const { catalog } = await setup(page)
    catalog.authorsProblem = problem

    // Act
    await page.goto('/')

    // Assert
    const error = page.getByTestId('authors-error')
    await expect(error.getByRole('alert')).toHaveText(`Autorii nu au putut fi încărcați: ${problem.detail}`)
    await expect(cardTitles(page)).toHaveText(firstPageTitles)
    await expect(page.getByTestId('author-filter').locator('option')).toHaveText(['Toți autorii'])
    await expect(page.getByTestId('catalog-error')).toHaveCount(0)

    // Act
    catalog.authorsProblem = null
    await error.getByRole('button', { name: 'Încearcă din nou' }).click()

    // Assert
    await expect(page.getByTestId('author-filter').locator('option')).toHaveCount(4)
    await expect(error).toHaveCount(0)
  })
}

test('GET /api/books cu 401 pentru un token respins: mesajul serverului, nu pagină albă', async ({ page }) => {
  // Arrange
  const { catalog, keycloak } = await setup(page)
  await page.goto('/')
  await signIn(page, member)
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  catalog.booksProblem = invalidToken

  // Act
  await page.getByTestId('search-input').fill('ion')
  await page.getByTestId('search-submit').click()

  // Assert
  await expect(page.getByTestId('catalog-error').getByRole('alert')).toHaveText(invalidToken.detail)
  await expect(page.getByTestId('book-list')).toHaveCount(0)
  await expect(page.getByTestId('search-input')).toBeVisible()
  expect(catalog.bookRequests.at(-1)?.authorization).toBe(`Bearer ${keycloak.accessToken}`)
})

test('vizitatorul anonim: catalogul nu are acțiunile din U-b', async ({ page }) => {
  // Arrange
  await setup(page)

  // Act
  await page.goto('/')
  await expect(page.getByTestId('login-link')).toBeVisible()

  // Assert: listele complete de butoane și de legături (nici „Carte nouă”, nici împrumut)
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  await expect(page.getByRole('button')).toHaveText(['Autentificare', 'Caută', 'Înapoi', 'Înainte'])
  await expect(page.getByRole('link')).toHaveCount(0)
  await expect(page.getByText(/Carte nouă|Împrumut/i)).toHaveCount(0)
  await expect(page.getByTestId('login-link')).toHaveCount(1)
  await expect(page.getByTestId('user-name')).toHaveCount(0)
})

test('MEMBER: „Catalog”, „Împrumuturile mele”, câte un „Împrumută” pe carte și nicio „Carte nouă”', async ({
  page,
}) => {
  // Arrange
  await setup(page)
  await page.goto('/')

  // Act
  await signIn(page, member)

  // Assert: listele complete de butoane și de legături, cu țintele lor
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  await expect(page.getByRole('button')).toHaveText([
    'Ieși din cont',
    'Caută',
    ...firstPageTitles.map(() => 'Împrumută'),
    'Înapoi',
    'Înainte',
  ])
  await expect(page.getByRole('link')).toHaveCount(2)
  await expect(page.getByRole('link', { name: 'Catalog', exact: true })).toHaveAttribute('href', '/')
  await expect(page.getByRole('link', { name: 'Împrumuturile mele', exact: true })).toHaveAttribute('href', '/loans')
  for (const item of books.slice(0, 12)) {
    await expect(card(page, item.title).getByRole('button')).toHaveText(['Împrumută'])
  }
  await expect(page.getByText(/Carte nouă|Editează/i)).toHaveCount(0)
  await expect(page.getByTestId('login-link')).toHaveCount(0)
  await expect(page.getByTestId('user-name')).toHaveCount(1)
})

test('LIBRARIAN: „Catalog”, „Carte nouă”, „Toate împrumuturile”, câte un „Editează” pe carte și nimic de membru', async ({
  page,
}) => {
  // Arrange
  await setup(page, books, librarian)
  await page.goto('/')

  // Act
  await signIn(page, librarian)

  // Assert: lista completă de butoane și de legături, cu țintele lor
  await expect(cardTitles(page)).toHaveText(firstPageTitles)
  await expect(page.getByRole('button')).toHaveText(['Ieși din cont', 'Caută', 'Înapoi', 'Înainte'])
  await expect(page.getByRole('link')).toHaveCount(15)
  await expect(page.getByRole('link', { name: 'Catalog', exact: true })).toHaveAttribute('href', '/')
  await expect(page.getByRole('link', { name: 'Carte nouă', exact: true })).toHaveAttribute('href', '/books/new')
  await expect(page.getByRole('link', { name: 'Toate împrumuturile', exact: true })).toHaveAttribute(
    'href',
    '/admin/loans',
  )
  for (const item of books.slice(0, 12)) {
    const link = card(page, item.title).getByRole('link')
    await expect(link).toHaveText(['Editează'])
    await expect(link).toHaveAttribute('href', `/books/${item.id}/edit`)
  }
  await expect(page.getByRole('button', { name: /Împrumută/i })).toHaveCount(0)
  await expect(page.getByRole('link', { name: 'Împrumuturile mele' })).toHaveCount(0)
  // Singurul text despre împrumuturi este linkul de meniu al bibliotecarului.
  await expect(
    page.getByText(/Împrumut/i).and(page.locator(':not([data-testid="nav-admin-loans"])')),
  ).toHaveCount(0)
})
