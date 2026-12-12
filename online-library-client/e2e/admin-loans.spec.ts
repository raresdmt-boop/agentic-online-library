import { expect, test, type Page } from '@playwright/test'
import {
  API_URL,
  KEYCLOAK_AUTH_URL,
  TEST_PASSWORD,
  jsonResponse,
  member,
  mockApi,
  mockConfig,
} from './mock-api.ts'
import { books, mockCatalog, type Problem } from './mock-catalog.ts'
import { mockKeycloak } from './mock-keycloak.ts'

const APP = 'http://localhost:5178'
/** Ziua curentă pe serverul simulat. */
const TODAY = '2026-12-12'

const librarian = {
  ...member,
  email: 'bib@example.com',
  fullName: 'Bogdan Bibliotecaru',
  roles: ['LIBRARIAN'],
  authorities: ['BOOK_WRITE', 'AUTHOR_WRITE', 'LOAN_READ_ALL', 'LOAN_MANAGE'],
}

// Mesajele sunt cele din online-library-api (security, system, loans/exceptions).
const serverError = { status: 500, title: 'Internal Server Error', detail: 'Unexpected server error' }
const unauthorized = { status: 401, title: 'Unauthorized', detail: 'Authentication is required to access this resource' }
const forbidden = { status: 403, title: 'Forbidden', detail: 'You do not have permission to access this resource' }
const notFound = (id: number) => ({ status: 404, title: 'Not Found', detail: `Loan with id ${id} was not found` })
const alreadyReturned = (id: number) => ({ status: 409, title: 'Conflict', detail: `Loan ${id} was already returned` })

type Status = 'ACTIVE' | 'OVERDUE' | 'RETURNED'

/** Ce ține serverul; starea, întârzierea și penalizarea se calculează din el. */
interface Stored {
  id: number
  bookTitle: string
  memberName: string
  memberEmail: string
  borrowedAt: string
  dueDate: string
  returnedAt: string | null
  renewed: boolean
}

const DAY_MS = 86_400_000
const addDays = (day: string, count: number) => new Date(Date.parse(day) + count * DAY_MS).toISOString().slice(0, 10)

/** Termenul este la 14 zile de la împrumut, la 28 dacă a fost prelungit. */
function stored(id: number, bookTitle: string, borrowedAt: string, overrides: Partial<Stored> = {}): Stored {
  return {
    id,
    bookTitle,
    memberName: member.fullName,
    memberEmail: member.email,
    borrowedAt,
    dueDate: addDays(borrowedAt, overrides.renewed ? 28 : 14),
    returnedAt: null,
    renewed: false,
    ...overrides,
  }
}

/** Termen 15.12: activ. */
const active = (id = 1, title = 'Ion') => stored(id, title, '2026-12-01')
/** Termen 09.12: 3 zile de întârziere, 6 lei. */
const overdue = (id = 2, title = 'Gorila') => stored(id, title, '2026-11-25')
/** Termen 15.10, returnat 20.10: 5 zile, 10 lei. */
const returned = (id = 3, title = 'Huliganii') => stored(id, title, '2026-10-01', { returnedAt: '2026-10-20' })

/** LoanResponse din openapi.yaml, după regulile din api-contract.md. */
function toResponse(item: Stored, today: string) {
  const end = item.returnedAt ?? today
  const daysLate = Math.max(0, (Date.parse(end) - Date.parse(item.dueDate)) / DAY_MS)
  const status: Status = item.returnedAt !== null ? 'RETURNED' : today > item.dueDate ? 'OVERDUE' : 'ACTIVE'
  return { ...item, status, daysLate, fine: daysLate * 2, bookId: item.id }
}

interface Seen {
  method: string
  path: string
  query: Record<string, string>
  authorization: string | undefined
  contentType: string | undefined
  /** Corpul brut; null când cererea nu are corp. */
  body: string | null
}

interface AdminMock {
  requests: Seen[]
  loans: Stored[]
  today: string
  listProblem: Problem | null
  returnProblem: Problem | null
  listGate: Promise<void> | null
  writeGate: Promise<void> | null
}

/** Se apelează după mockCatalog: ruta înregistrată ultima are prioritate. */
async function mockAdminLoans(page: Page, initial: Stored[]): Promise<AdminMock> {
  const mock: AdminMock = {
    requests: [],
    loans: initial.map((item) => ({ ...item })),
    today: TODAY,
    listProblem: null,
    returnProblem: null,
    listGate: null,
    writeGate: null,
  }

  await page.route(
    (url) => url.origin === API_URL && url.pathname.startsWith('/api/admin/loans'),
    async (route) => {
      const request = route.request()
      const method = request.method()
      if (method === 'OPTIONS') {
        return route.fallback()
      }
      const url = new URL(request.url())
      const query = Object.fromEntries(url.searchParams)
      mock.requests.push({
        method,
        path: url.pathname,
        query,
        authorization: request.headers()['authorization'],
        contentType: request.headers()['content-type'],
        body: request.postData(),
      })
      const problem = (value: Problem) =>
        jsonResponse(route, value.status, value, { 'content-type': 'application/problem+json' })
      // Ca API-ul real: fără token, 401.
      if (!request.headers()['authorization']) {
        return problem(unauthorized)
      }

      if (method === 'GET' && url.pathname === '/api/admin/loans') {
        await mock.listGate
        if (mock.listProblem) {
          return problem(mock.listProblem)
        }
        const found = mock.loans
          .map((item) => toResponse(item, mock.today))
          .filter((item) => query.status === undefined || item.status === query.status)
          // Ca serverul: cele mai noi primele.
          .sort((a, b) => b.borrowedAt.localeCompare(a.borrowedAt) || b.id - a.id)
        const index = Number(query.page ?? 0)
        const size = Number(query.size ?? 12)
        return jsonResponse(route, 200, {
          content: found.slice(index * size, (index + 1) * size),
          page: index,
          size,
          totalElements: found.length,
          totalPages: Math.ceil(found.length / size),
        })
      }

      const giveBack = /^\/api\/admin\/loans\/(\d+)\/return$/.exec(url.pathname)
      if (method === 'PATCH' && giveBack) {
        await mock.writeGate
        if (mock.returnProblem) {
          return problem(mock.returnProblem)
        }
        const id = Number(giveBack[1])
        const found = mock.loans.find((item) => item.id === id)
        if (!found) {
          return problem(notFound(id))
        }
        if (found.returnedAt !== null) {
          return problem(alreadyReturned(id))
        }
        found.returnedAt = mock.today
        return jsonResponse(route, 200, toResponse(found, mock.today))
      }
      return problem({ status: 404, title: 'Not Found', detail: 'Rută neașteptată în test' })
    },
  )
  return mock
}

async function setup(
  page: Page,
  { user = librarian, loans = [] as Stored[], accessLifetime = undefined as number | undefined } = {},
) {
  await mockConfig(page)
  await mockApi(page, user)
  await mockCatalog(page, books)
  const api = await mockAdminLoans(page, loans)
  const keycloak = await mockKeycloak(page, { accessLifetime })
  return { api, keycloak }
}

async function fillKeycloakForm(page: Page, user: typeof member) {
  await page.getByLabel('Email').fill(user.email)
  await page.getByLabel('Parolă').fill(TEST_PASSWORD)
  await page.getByRole('button', { name: 'Sign In' }).click()
}

async function signIn(page: Page, user: typeof member = librarian) {
  await page.goto('/')
  await page.getByTestId('login-link').click()
  await fillKeycloakForm(page, user)
  await expect(page.getByTestId('user-name')).toHaveText(user.fullName)
}

async function openAdminLoans(page: Page, user: typeof member = librarian) {
  await signIn(page, user)
  await page.getByTestId('nav-admin-loans').click()
  await expect(page).toHaveURL(`${APP}/admin/loans`)
}

function gate() {
  let release = () => {}
  const promise = new Promise<void>((resolve) => {
    release = resolve
  })
  return { promise, release: () => release() }
}

const cards = (page: Page) => page.getByTestId('loan-card')
const loanCard = (page: Page, title: string) =>
  cards(page).filter({ has: page.getByRole('heading', { name: title, exact: true }) })
const writes = (api: AdminMock) => api.requests.filter((request) => request.method !== 'GET')
const reads = (api: AdminMock) => api.requests.filter((request) => request.method === 'GET')
// StrictMode poate trimite aceeași cerere de două ori: se comprimă repetările consecutive.
const queries = (api: AdminMock) =>
  reads(api)
    .map((request) => JSON.stringify(request.query))
    .filter((query, index, all) => query !== all[index - 1])
    .map((query) => JSON.parse(query) as Record<string, string>)

const statusFilter = (page: Page) => page.getByTestId('status-filter')
const fine = (lei: number) => new RegExp(`^Penalizare: ${lei}[,.]00 lei$`)

// --- Acces pe rol -----------------------------------------------------------------------------

for (const visitor of [
  { name: 'vizitatorul anonim', user: null },
  { name: 'MEMBER', user: member },
]) {
  test(`${visitor.name}: fără link, iar /admin/loans direct duce în catalog, fără cereri`, async ({ page }) => {
    // Arrange
    const { api } = await setup(page, { user: visitor.user ?? member, loans: [active()] })
    if (visitor.user) {
      await signIn(page, visitor.user)
    } else {
      await page.goto('/')
    }
    await expect(page.getByTestId('book-list')).toBeVisible()
    await expect(page.getByTestId('nav-admin-loans')).toHaveCount(0)

    // Act
    await page.goto('/admin/loans')

    // Assert
    await expect(page).toHaveURL(`${APP}/`)
    await expect(page.getByTestId('book-list')).toBeVisible()
    await expect(page.getByTestId(visitor.user ? 'user-name' : 'login-link')).toBeVisible()
    await expect(page.getByTestId('nav-admin-loans')).toHaveCount(0)
    await expect(statusFilter(page)).toHaveCount(0)
    await expect(cards(page)).toHaveCount(0)
    await expect(page.getByTestId('return-loan')).toHaveCount(0)
    expect(api.requests).toEqual([])
  })
}

test('LIBRARIAN: linkul din meniu și adresa directă deschid ecranul, cu GET autentificat', async ({ page }) => {
  // Arrange
  const { api, keycloak } = await setup(page, { loans: [active()] })
  await signIn(page)

  // Act
  await page.getByTestId('nav-admin-loans').click()

  // Assert
  await expect(page).toHaveURL(`${APP}/admin/loans`)
  await expect(loanCard(page, 'Ion')).toBeVisible()
  await expect(statusFilter(page)).toHaveValue('')

  // Act: adresa directă, cu sesiunea deja deschisă
  await page.goto('/admin/loans')

  // Assert
  await expect(loanCard(page, 'Ion')).toBeVisible()
  await expect(page).toHaveURL(`${APP}/admin/loans`)
  expect(queries(api)).toEqual([{ page: '0' }])
  expect(reads(api).every((request) => request.path === '/api/admin/loans')).toBe(true)
  expect(reads(api).every((request) => request.authorization === `Bearer ${keycloak.accessToken}`)).toBe(true)
  expect(writes(api)).toEqual([])
})

// Rolul LIBRARIAN are ambele permisiuni; contul de aici există doar ca să le separe.
test('cu LOAN_READ_ALL dar fără LOAN_MANAGE: lista se vede, fără „Returnează”', async ({ page }) => {
  // Arrange
  const reader = { ...librarian, authorities: ['LOAN_READ_ALL'] }
  const { api } = await setup(page, { user: reader, loans: [active(), overdue()] })

  // Act
  await openAdminLoans(page, reader)

  // Assert
  await expect(cards(page)).toHaveCount(2)
  await expect(page.getByTestId('return-loan')).toHaveCount(0)
  expect(writes(api)).toEqual([])
})

// --- Lista, filtru, paginare ------------------------------------------------------------------

test('lista: ordinea serverului, membru, termen, stare, penalizare; „Returnează” doar pe nereturnate', async ({
  page,
}) => {
  // Arrange
  await setup(page, {
    loans: [
      stored(4, 'Ion', '2026-12-01', { memberName: 'Mihai Ionescu', memberEmail: 'mihai@example.com' }),
      overdue(3),
      returned(2),
      stored(1, 'Maitreyi', '2026-09-01', { returnedAt: '2026-09-20', renewed: true }),
    ],
  })

  // Act
  await openAdminLoans(page)

  // Assert
  await expect(page.getByTestId('admin-loan-list')).toBeVisible()
  await expect(cards(page).getByRole('heading')).toHaveText(['Ion', 'Gorila', 'Huliganii', 'Maitreyi'])
  const ana = `${member.fullName} · ${member.email}`
  const expected = [
    { title: 'Ion', who: 'Mihai Ionescu · mihai@example.com', status: 'ACTIVE', label: 'Activ', due: '15.12.2026', back: null, late: 0, lei: 0 },
    { title: 'Gorila', who: ana, status: 'OVERDUE', label: 'Întârziat', due: '09.12.2026', back: null, late: 3, lei: 6 },
    { title: 'Huliganii', who: ana, status: 'RETURNED', label: 'Returnat', due: '15.10.2026', back: '20.10.2026', late: 5, lei: 10 },
    { title: 'Maitreyi', who: ana, status: 'RETURNED', label: 'Returnat', due: '29.09.2026', back: '20.09.2026', late: 0, lei: 0 },
  ]
  for (const item of expected) {
    const card = loanCard(page, item.title)
    await expect(card).toHaveAttribute('data-status', item.status)
    await expect(card.getByTestId('loan-status')).toHaveText(item.label)
    await expect(card.getByTestId('loan-member')).toHaveText(item.who)
    await expect(card.getByTestId('loan-due-date')).toHaveText(`Termen: ${item.due}`)
    await expect(card.getByTestId('loan-fine')).toHaveText(fine(item.lei))
    if (item.back) {
      await expect(card.getByTestId('loan-returned-at')).toContainText(item.back)
      await expect(card.getByTestId('return-loan')).toHaveCount(0)
    } else {
      await expect(card.getByTestId('loan-returned-at')).toHaveCount(0)
      await expect(card.getByTestId('return-loan')).toHaveText('Returnează')
    }
    if (item.late > 0) {
      await expect(card.getByTestId('loan-days-late')).toContainText(String(item.late))
    } else {
      await expect(card.getByTestId('loan-days-late')).toHaveCount(0)
    }
  }
  await expect(page.getByTestId('loan-renewed')).toHaveCount(1)
  await expect(loanCard(page, 'Maitreyi').getByTestId('loan-renewed')).toBeVisible()
})

/** `count` împrumuturi în aceeași stare, cu titluri și id-uri distincte. */
const many = (count: number, firstId: number, borrowedAt: string, overrides: Partial<Stored> = {}) =>
  Array.from({ length: count }, (_, index) =>
    stored(firstId + index, `Cartea ${firstId + index}`, borrowedAt, overrides),
  )

/** 14 active (două pagini), 13 întârziate (două pagini), 2 returnate. */
const manyLoans = [
  ...many(14, 100, '2026-12-01'),
  ...many(13, 200, '2026-11-20'),
  ...many(2, 300, '2026-10-01', { returnedAt: '2026-10-10' }),
]

test('filtrul pe stare și paginarea trimit status și page; schimbarea filtrului revine la pagina 0', async ({
  page,
}) => {
  // Arrange
  const { api } = await setup(page, { loans: manyLoans })
  const info = page.getByTestId('page-info')
  const previous = page.getByRole('button', { name: 'Înapoi' })
  const next = page.getByRole('button', { name: 'Înainte' })

  // Act
  await openAdminLoans(page)

  // Assert
  await expect(statusFilter(page).locator('option')).toHaveCount(4)
  expect(
    await statusFilter(page)
      .locator('option')
      .evaluateAll((options) => options.map((option) => (option as unknown as { value: string }).value)),
  ).toEqual(['', 'ACTIVE', 'OVERDUE', 'RETURNED'])
  await expect(info).toHaveText('Pagina 1 din 3 · Total: 29')
  await expect(cards(page)).toHaveCount(12)
  await expect(previous).toBeDisabled()

  // Act
  await next.click()

  // Assert
  await expect(info).toHaveText('Pagina 2 din 3 · Total: 29')
  await expect(cards(page)).toHaveCount(12)

  // Act: filtru nou de pe pagina a doua
  await statusFilter(page).selectOption('OVERDUE')

  // Assert
  await expect(info).toHaveText('Pagina 1 din 2 · Total: 13')
  await expect(page.locator('[data-testid="loan-card"][data-status="OVERDUE"]')).toHaveCount(12)
  await expect(cards(page)).toHaveCount(12)

  // Act
  await next.click()

  // Assert
  await expect(info).toHaveText('Pagina 2 din 2 · Total: 13')
  await expect(cards(page).getByRole('heading')).toHaveText(['Cartea 200'])
  await expect(next).toBeDisabled()

  // Act
  await statusFilter(page).selectOption('ACTIVE')

  // Assert
  await expect(info).toHaveText('Pagina 1 din 2 · Total: 14')
  await expect(page.locator('[data-testid="loan-card"][data-status="ACTIVE"]')).toHaveCount(12)

  // Act
  await next.click()
  await expect(info).toHaveText('Pagina 2 din 2 · Total: 14')
  await previous.click()

  // Assert
  await expect(info).toHaveText('Pagina 1 din 2 · Total: 14')

  // Act
  await statusFilter(page).selectOption('RETURNED')

  // Assert
  await expect(info).toHaveText('Pagina 1 din 1 · Total: 2')
  await expect(page.locator('[data-testid="loan-card"][data-status="RETURNED"]')).toHaveCount(2)
  await expect(page.getByTestId('return-loan')).toHaveCount(0)

  // Act
  await statusFilter(page).selectOption('')

  // Assert
  await expect(info).toHaveText('Pagina 1 din 3 · Total: 29')
  expect(queries(api)).toEqual([
    { page: '0' },
    { page: '1' },
    { status: 'OVERDUE', page: '0' },
    { status: 'OVERDUE', page: '1' },
    { status: 'ACTIVE', page: '0' },
    { status: 'ACTIVE', page: '1' },
    { status: 'ACTIVE', page: '0' },
    { status: 'RETURNED', page: '0' },
    { page: '0' },
  ])
})

// --- Retur ------------------------------------------------------------------------------------

for (const scenario of [
  { name: 'activ, fără penalizare', loan: active(1, 'Ion'), returnedOn: TODAY, late: 0, lei: 0 },
  { name: 'întârziat', loan: overdue(1, 'Ion'), returnedOn: TODAY, late: 3, lei: 6 },
  // Ziua de pe server s-a schimbat după afișarea listei: contează penalizarea din răspuns, nu cea de pe card.
  { name: 'întârziat, returnat a doua zi', loan: overdue(1, 'Ion'), returnedOn: '2026-12-13', late: 4, lei: 8 },
]) {
  test(`retur reușit (${scenario.name}): PATCH fără corp, RETURNED și penalizarea de la API`, async ({ page }) => {
    // Arrange
    const { api, keycloak } = await setup(page, { loans: [scenario.loan] })
    await openAdminLoans(page)
    const card = loanCard(page, 'Ion')
    await expect(card.getByTestId('return-loan')).toBeVisible()
    api.today = scenario.returnedOn

    // Act
    await card.getByTestId('return-loan').click()

    // Assert
    const success = page.getByTestId('return-success')
    await expect(success).toContainText('Ion')
    await expect(success).toContainText(member.fullName)
    await expect(success).toContainText('RETURNED')
    await expect(success).toContainText(new RegExp(`Penalizare: ${scenario.lei}[,.]00 lei`))
    await expect(page.getByTestId('return-error')).toHaveCount(0)
    await expect(card).toHaveAttribute('data-status', 'RETURNED')
    await expect(card.getByTestId('loan-returned-at')).toContainText(scenario.returnedOn.split('-').reverse().join('.'))
    await expect(card.getByTestId('loan-fine')).toHaveText(fine(scenario.lei))
    if (scenario.late > 0) {
      await expect(card.getByTestId('loan-days-late')).toContainText(String(scenario.late))
    }
    await expect(card.getByTestId('return-loan')).toHaveCount(0)
    expect(writes(api)).toEqual([
      {
        method: 'PATCH',
        path: '/api/admin/loans/1/return',
        query: {},
        authorization: `Bearer ${keycloak.accessToken}`,
        contentType: undefined,
        body: null,
      },
    ])
  })
}

test('retur sub filtru: rândul iese din listă, confirmarea rămâne', async ({ page }) => {
  // Arrange
  const { api } = await setup(page, { loans: [overdue(2, 'Gorila'), overdue(1, 'Ion')] })
  await openAdminLoans(page)
  await statusFilter(page).selectOption('OVERDUE')
  await expect(cards(page)).toHaveCount(2)

  // Act
  await loanCard(page, 'Gorila').getByTestId('return-loan').click()

  // Assert
  await expect(page.getByTestId('return-success')).toContainText('Gorila')
  await expect(page.getByTestId('return-success')).toContainText(/Penalizare: 6[,.]00 lei/)
  await expect(cards(page).getByRole('heading')).toHaveText(['Ion'])
  await expect(statusFilter(page)).toHaveValue('OVERDUE')
  expect(queries(api).at(-1)).toEqual({ status: 'OVERDUE', page: '0' })

  // Act: și ultimul rând
  await loanCard(page, 'Ion').getByTestId('return-loan').click()

  // Assert
  await expect(page.getByTestId('admin-loans-empty')).toBeVisible()
  await expect(page.getByTestId('admin-loan-list')).toHaveCount(0)
  await expect(page.getByTestId('return-success')).toContainText('Ion')
})

test('retur pe ultimul rând al ultimei pagini: pagina dispare și se afișează cea anterioară', async ({ page }) => {
  // Arrange
  const { api } = await setup(page, { loans: manyLoans })
  await openAdminLoans(page)
  await statusFilter(page).selectOption('OVERDUE')
  await expect(page.getByTestId('page-info')).toHaveText('Pagina 1 din 2 · Total: 13')
  await page.getByRole('button', { name: 'Înainte' }).click()
  await expect(cards(page).getByRole('heading')).toHaveText(['Cartea 200'])

  // Act
  await loanCard(page, 'Cartea 200').getByTestId('return-loan').click()

  // Assert
  await expect(page.getByTestId('page-info')).toHaveText('Pagina 1 din 1 · Total: 12')
  await expect(cards(page)).toHaveCount(12)
  await expect(loanCard(page, 'Cartea 200')).toHaveCount(0)
  await expect(page.getByTestId('admin-loans-empty')).toHaveCount(0)
  await expect(page.getByTestId('return-success')).toContainText('Cartea 200')
  expect(queries(api).at(-1)).toEqual({ status: 'OVERDUE', page: '0' })
  expect(writes(api)).toHaveLength(1)
})

test('retur refuzat cu 409: mesajul serverului, iar lista arată împrumutul deja returnat', async ({ page }) => {
  // Arrange
  const { api } = await setup(page, { loans: [active(1, 'Ion')] })
  await openAdminLoans(page)
  await expect(loanCard(page, 'Ion')).toHaveAttribute('data-status', 'ACTIVE')
  // Altcineva a înregistrat returul după ce lista a fost afișată.
  api.loans[0].returnedAt = TODAY

  // Act
  await loanCard(page, 'Ion').getByTestId('return-loan').click()

  // Assert
  await expect(page.getByTestId('return-error')).toContainText(alreadyReturned(1).detail)
  await expect(page.getByTestId('return-success')).toHaveCount(0)
  await expect(loanCard(page, 'Ion')).toHaveAttribute('data-status', 'RETURNED')
  await expect(loanCard(page, 'Ion').getByTestId('return-loan')).toHaveCount(0)
  expect(writes(api)).toHaveLength(1)
})

test('retur cu 404: mesajul serverului, iar împrumutul dispărut iese din listă', async ({ page }) => {
  // Arrange
  const { api } = await setup(page, { loans: [active(1, 'Ion')] })
  await openAdminLoans(page)
  await expect(loanCard(page, 'Ion')).toBeVisible()
  api.loans.length = 0

  // Act
  await page.getByTestId('return-loan').click()

  // Assert
  await expect(page.getByTestId('return-error')).toContainText(notFound(1).detail)
  await expect(page.getByTestId('return-success')).toHaveCount(0)
  await expect(page.getByTestId('admin-loans-empty')).toBeVisible()
  expect(writes(api)).toHaveLength(1)
})

for (const problem of [forbidden, serverError]) {
  test(`retur cu ${problem.status}: mesajul serverului, împrumutul rămâne nereturnat`, async ({ page }) => {
    // Arrange
    const { api } = await setup(page, { loans: [active(1, 'Ion')] })
    api.returnProblem = problem
    await openAdminLoans(page)

    // Act
    await loanCard(page, 'Ion').getByTestId('return-loan').click()

    // Assert
    await expect(page.getByTestId('return-error')).toContainText(problem.detail)
    await expect(page.getByTestId('return-success')).toHaveCount(0)
    await expect(loanCard(page, 'Ion')).toHaveAttribute('data-status', 'ACTIVE')
    await expect(loanCard(page, 'Ion').getByTestId('return-loan')).toBeEnabled()
    await expect(page).toHaveURL(`${APP}/admin/loans`)
    expect(writes(api)).toHaveLength(1)
  })
}

test('cât timp returul e în curs, butoanele sunt dezactivate și pleacă o singură cerere', async ({ page }) => {
  // Arrange
  const { api } = await setup(page, { loans: [active(1, 'Ion'), overdue(2, 'Gorila')] })
  const saving = gate()
  api.writeGate = saving.promise
  await openAdminLoans(page)

  // Act
  await loanCard(page, 'Ion').getByTestId('return-loan').click()

  // Assert
  await expect.poll(() => writes(api).length).toBe(1)
  await expect(loanCard(page, 'Ion').getByTestId('return-loan')).toBeDisabled()
  await expect(loanCard(page, 'Gorila').getByTestId('return-loan')).toBeDisabled()

  // Act
  saving.release()

  // Assert
  await expect(page.getByTestId('return-success')).toBeVisible()
  await expect(loanCard(page, 'Gorila').getByTestId('return-loan')).toBeEnabled()
  expect(writes(api)).toHaveLength(1)
})

// --- Stările listei ---------------------------------------------------------------------------

test('cât timp lista se încarcă apare starea de încărcare, nu lista goală', async ({ page }) => {
  // Arrange
  const { api } = await setup(page, { loans: [active()] })
  const loading = gate()
  api.listGate = loading.promise

  // Act
  await openAdminLoans(page)

  // Assert
  await expect(page.getByTestId('admin-loans-loading')).toBeVisible()
  await expect(page.getByTestId('admin-loan-list')).toHaveCount(0)
  await expect(page.getByTestId('admin-loans-empty')).toHaveCount(0)
  await expect(page.getByTestId('admin-loans-error')).toHaveCount(0)

  // Act
  loading.release()

  // Assert
  await expect(loanCard(page, 'Ion')).toBeVisible()
  await expect(page.getByTestId('admin-loans-loading')).toHaveCount(0)
})

test('lista goală: mesaj, și fără filtru, și cu un filtru fără rezultate', async ({ page }) => {
  // Arrange
  const { api } = await setup(page)

  // Act
  await openAdminLoans(page)

  // Assert
  await expect(page.getByTestId('admin-loans-empty')).toBeVisible()
  await expect(page.getByTestId('admin-loan-list')).toHaveCount(0)
  await expect(page.getByTestId('admin-loans-loading')).toHaveCount(0)
  await expect(page.getByTestId('admin-loans-error')).toHaveCount(0)

  // Act
  await statusFilter(page).selectOption('OVERDUE')

  // Assert
  await expect(page.getByTestId('admin-loans-empty')).toBeVisible()
  await expect(statusFilter(page)).toHaveValue('OVERDUE')
  expect(queries(api)).toEqual([{ page: '0' }, { status: 'OVERDUE', page: '0' }])
})

for (const problem of [forbidden, serverError]) {
  test(`GET /api/admin/loans cu ${problem.status}: mesajul serverului, apoi „Încearcă din nou” cu același filtru`, async ({
    page,
  }) => {
    // Arrange
    const { api } = await setup(page, { loans: [overdue(1, 'Ion')] })
    await openAdminLoans(page)
    await expect(loanCard(page, 'Ion')).toBeVisible()
    api.listProblem = problem

    // Act
    await statusFilter(page).selectOption('OVERDUE')

    // Assert
    const error = page.getByTestId('admin-loans-error')
    await expect(error.getByRole('alert')).toHaveText(problem.detail)
    await expect(page.getByTestId('admin-loan-list')).toHaveCount(0)
    await expect(page.getByTestId('admin-loans-empty')).toHaveCount(0)
    await expect(page.getByTestId('admin-loans-loading')).toHaveCount(0)

    // Act
    api.listProblem = null
    const before = reads(api).length
    await error.getByRole('button', { name: 'Încearcă din nou' }).click()

    // Assert
    await expect(loanCard(page, 'Ion')).toBeVisible()
    await expect(error).toHaveCount(0)
    expect(reads(api).length).toBeGreaterThan(before)
    expect(reads(api).at(-1)!.query).toEqual({ status: 'OVERDUE', page: '0' })
  })
}

// --- Sesiune pierdută și 401 ------------------------------------------------------------------

test('GET /api/admin/loans cu 401: trimite la autentificare, cu întoarcere la /admin/loans', async ({ page }) => {
  // Arrange
  const { api, keycloak } = await setup(page)
  api.listProblem = unauthorized
  await signIn(page)

  // Act
  await page.getByTestId('nav-admin-loans').click()

  // Assert
  await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
  expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(`${APP}/admin/loans`)
})

test('PATCH return cu 401: trimite la autentificare, cu întoarcere la /admin/loans', async ({ page }) => {
  // Arrange
  const { api, keycloak } = await setup(page, { loans: [active()] })
  api.returnProblem = unauthorized
  await openAdminLoans(page)

  // Act
  await page.getByTestId('return-loan').click()

  // Assert
  await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
  expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(`${APP}/admin/loans`)
  expect(api.loans[0].returnedAt).toBeNull()
})

// Reîmprospătarea tokenului este refuzată în timp ce bibliotecarul stă pe ecran.
for (const action of [
  {
    name: '„Returnează”',
    listProblem: null,
    act: (page: Page) => page.getByTestId('return-loan').click(),
  },
  {
    name: '„Încearcă din nou”',
    listProblem: serverError,
    act: (page: Page) => page.getByRole('button', { name: 'Încearcă din nou' }).click(),
  },
  {
    name: 'schimbarea filtrului',
    listProblem: null,
    act: async (page: Page) => {
      await statusFilter(page).selectOption('OVERDUE')
    },
  },
]) {
  test(`sesiune pierdută, apoi ${action.name}: autentificare, cu întoarcere la /admin/loans`, async ({ page }) => {
    // Arrange: token scurt, deci fiecare cerere încearcă mai întâi reîmprospătarea.
    const { api, keycloak } = await setup(page, { loans: [active()], accessLifetime: 25 })
    api.listProblem = action.listProblem
    await openAdminLoans(page)
    await expect(
      action.listProblem ? page.getByTestId('admin-loans-error') : page.getByTestId('admin-loan-list'),
    ).toBeVisible()
    keycloak.refreshRefused = true
    const tokenRequestsBefore = keycloak.tokenRequests.length

    // Act
    await action.act(page)

    // Assert
    await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
    expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(`${APP}/admin/loans`)
    expect(keycloak.tokenRequests.slice(tokenRequestsBefore).map((form) => form.get('grant_type'))).toContain(
      'refresh_token',
    )
    expect(api.loans[0].returnedAt).toBeNull()

    // Act: autentificare din nou
    keycloak.refreshRefused = false
    api.listProblem = null
    await fillKeycloakForm(page, librarian)

    // Assert
    await expect(page).toHaveURL(`${APP}/admin/loans`)
    await expect(loanCard(page, 'Ion')).toBeVisible()
  })
}
