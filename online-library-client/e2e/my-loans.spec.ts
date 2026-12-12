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

const librarian = {
  ...member,
  email: 'bib@example.com',
  fullName: 'Bogdan Bibliotecaru',
  roles: ['LIBRARIAN'],
  authorities: ['BOOK_WRITE', 'AUTHOR_WRITE', 'LOAN_READ_ALL', 'LOAN_MANAGE'],
}

// LoanResponse din openapi.yaml și api-contract.md; datele sunt zile, fără oră.
interface Loan {
  id: number
  status: 'ACTIVE' | 'OVERDUE' | 'RETURNED'
  borrowedAt: string
  dueDate: string
  returnedAt: string | null
  renewed: boolean
  daysLate: number
  fine: number
  memberEmail: string
  memberName: string
  bookId: number
  bookTitle: string
}

function loan(id: number, bookTitle: string, overrides: Partial<Loan> = {}): Loan {
  return {
    id,
    status: 'ACTIVE',
    borrowedAt: '2026-12-01',
    dueDate: '2026-12-15',
    returnedAt: null,
    renewed: false,
    daysLate: 0,
    fine: 0,
    memberEmail: member.email,
    memberName: member.fullName,
    bookId: books.find((item) => item.title === bookTitle)!.id,
    bookTitle,
    ...overrides,
  }
}

const serverError = { status: 500, title: 'Internal Server Error', detail: 'Unexpected server error' }
const invalidToken = { status: 401, title: 'Unauthorized', detail: 'Token invalid sau expirat' }
const forbidden = { status: 403, title: 'Forbidden', detail: 'Access Denied' }
const conflict = (detail: string) => ({ status: 409, title: 'Conflict', detail })

interface LoanRequestSeen {
  method: string
  path: string
  authorization: string | undefined
  contentType: string | undefined
  /** Corpul brut; null când cererea nu are corp. */
  body: string | null
}

interface LoansMock {
  requests: LoanRequestSeen[]
  /** Împrumuturile membrului, cele mai noi primele (ca la GET /api/loans). */
  loans: Loan[]
  listProblem: Problem | null
  borrowProblem: Problem | null
  renewProblem: Problem | null
  listGate: Promise<void> | null
  writeGate: Promise<void> | null
}

/** Se apelează după mockCatalog: ruta înregistrată ultima are prioritate. */
async function mockLoans(page: Page, initial: Loan[], catalog: typeof books): Promise<LoansMock> {
  const mock: LoansMock = {
    requests: [],
    loans: initial.map((item) => ({ ...item })),
    listProblem: null,
    borrowProblem: null,
    renewProblem: null,
    listGate: null,
    writeGate: null,
  }

  await page.route(
    (url) => url.origin === API_URL && (url.pathname === '/api/loans' || url.pathname.startsWith('/api/loans/')),
    async (route) => {
      const request = route.request()
      const method = request.method()
      if (method === 'OPTIONS') {
        return route.fallback()
      }
      const path = new URL(request.url()).pathname
      mock.requests.push({
        method,
        path,
        authorization: request.headers()['authorization'],
        contentType: request.headers()['content-type'],
        body: request.postData(),
      })
      const problem = (value: Problem) =>
        jsonResponse(route, value.status, value, { 'content-type': 'application/problem+json' })
      // Ca API-ul real: fără token, 401.
      if (!request.headers()['authorization']) {
        return problem(invalidToken)
      }

      if (method === 'GET' && path === '/api/loans') {
        await mock.listGate
        return mock.listProblem ? problem(mock.listProblem) : jsonResponse(route, 200, mock.loans)
      }
      if (method === 'POST' && path === '/api/loans') {
        await mock.writeGate
        if (mock.borrowProblem) {
          return problem(mock.borrowProblem)
        }
        const { bookId } = request.postDataJSON() as { bookId: number }
        const book = catalog.find((item) => item.id === bookId)!
        book.availableCopies -= 1
        const created = loan(100, book.title, { borrowedAt: '2026-12-12', dueDate: '2026-12-26' })
        mock.loans.unshift(created)
        return jsonResponse(route, 201, created, { location: `${API_URL}/api/loans/${created.id}` })
      }
      const renew = /^\/api\/loans\/(\d+)\/renew$/.exec(path)
      if (method === 'PATCH' && renew) {
        await mock.writeGate
        if (mock.renewProblem) {
          return problem(mock.renewProblem)
        }
        const found = mock.loans.find((item) => item.id === Number(renew[1]))!
        // Regula din contract: o singură prelungire, cu 14 zile.
        if (found.renewed) {
          return problem(conflict(`Loan ${found.id} was already renewed once`))
        }
        found.renewed = true
        found.dueDate = '2026-12-29'
        return jsonResponse(route, 200, found)
      }
      return problem({ status: 404, title: 'Not Found', detail: 'Rută neașteptată în test' })
    },
  )
  return mock
}

async function setup(
  page: Page,
  { user = member, loans = [] as Loan[], accessLifetime = undefined as number | undefined } = {},
) {
  const catalog = books.map((item) => ({ ...item }))
  await mockConfig(page)
  await mockApi(page, user)
  await mockCatalog(page, catalog)
  const api = await mockLoans(page, loans, catalog)
  const keycloak = await mockKeycloak(page, { accessLifetime })
  return { api, keycloak }
}

async function signIn(page: Page, user: typeof member = member) {
  await page.goto('/')
  await page.getByTestId('login-link').click()
  await page.getByLabel('Email').fill(user.email)
  await page.getByLabel('Parolă').fill(TEST_PASSWORD)
  await page.getByRole('button', { name: 'Sign In' }).click()
  await expect(page.getByTestId('user-name')).toHaveText(user.fullName)
}

async function openMyLoans(page: Page) {
  await signIn(page)
  await page.getByTestId('nav-my-loans').click()
  await expect(page).toHaveURL(`${APP}/loans`)
}

function gate() {
  let release = () => {}
  const promise = new Promise<void>((resolve) => {
    release = resolve
  })
  return { promise, release: () => release() }
}

const bookCard = (page: Page, title: string) =>
  page.getByTestId('book-card').filter({ has: page.getByRole('heading', { name: title, exact: true }) })
const loanCard = (page: Page, title: string) =>
  page.getByTestId('loan-card').filter({ has: page.getByRole('heading', { name: title, exact: true }) })
const writes = (api: LoansMock) => api.requests.filter((request) => request.method !== 'GET')
const reads = (api: LoansMock) => api.requests.filter((request) => request.method === 'GET')

// --- Acces pe rol -----------------------------------------------------------------------------

for (const visitor of [
  { name: 'vizitatorul anonim', user: null },
  { name: 'LIBRARIAN', user: librarian },
]) {
  test(`${visitor.name}: fără link, fără „Împrumută”, iar /loans direct duce în catalog`, async ({ page }) => {
    // Arrange
    const { api } = await setup(page, { user: visitor.user ?? member, loans: [loan(1, 'Ion')] })
    if (visitor.user) {
      await signIn(page, visitor.user)
    } else {
      await page.goto('/')
    }
    await expect(page.getByTestId('book-list')).toBeVisible()
    await expect(page.getByTestId('nav-my-loans')).toHaveCount(0)
    await expect(page.getByTestId('borrow-book')).toHaveCount(0)

    // Act
    await page.goto('/loans')

    // Assert
    await expect(page).toHaveURL(`${APP}/`)
    await expect(page.getByTestId('book-list')).toBeVisible()
    await expect(page.getByTestId(visitor.user ? 'user-name' : 'login-link')).toBeVisible()
    await expect(page.getByTestId('nav-my-loans')).toHaveCount(0)
    await expect(page.getByTestId('borrow-book')).toHaveCount(0)
    await expect(page.getByTestId('loan-list')).toHaveCount(0)
    await expect(page.getByTestId('renew-loan')).toHaveCount(0)
    expect(api.requests).toEqual([])
  })
}

test('MEMBER: linkul din meniu și adresa directă deschid ecranul, cu GET autentificat', async ({ page }) => {
  // Arrange
  const { api, keycloak } = await setup(page, { loans: [loan(1, 'Ion')] })
  await signIn(page)
  await expect(page.getByTestId('borrow-book')).toHaveCount(12)

  // Act
  await page.getByTestId('nav-my-loans').click()

  // Assert
  await expect(page).toHaveURL(`${APP}/loans`)
  await expect(loanCard(page, 'Ion')).toBeVisible()
  expect(reads(api).length).toBeGreaterThan(0)

  // Act: adresa directă, cu sesiunea deja deschisă
  await page.goto('/loans')

  // Assert
  await expect(loanCard(page, 'Ion')).toBeVisible()
  await expect(page).toHaveURL(`${APP}/loans`)
  expect(reads(api).every((request) => request.path === '/api/loans')).toBe(true)
  expect(reads(api).every((request) => request.authorization === `Bearer ${keycloak.accessToken}`)).toBe(true)
  expect(writes(api)).toEqual([])
})

// --- Împrumut ---------------------------------------------------------------------------------

test('împrumut reușit: un singur POST cu {bookId}, confirmare și cartea în „Împrumuturile mele”', async ({
  page,
}) => {
  // Arrange
  const { api, keycloak } = await setup(page)
  await signIn(page)
  await expect(bookCard(page, 'Ciuleandra').getByTestId('available-copies')).toHaveText(
    'Exemplare disponibile: 1 din 4',
  )

  // Act
  await bookCard(page, 'Ciuleandra').getByTestId('borrow-book').click()

  // Assert
  await expect(page.getByTestId('borrow-success')).toContainText('Ciuleandra')
  await expect(page.getByTestId('borrow-success')).toContainText('26.12.2026')
  await expect(page.getByTestId('borrow-error')).toHaveCount(0)
  await expect(bookCard(page, 'Ciuleandra').getByTestId('available-copies')).toHaveText(
    'Exemplare disponibile: 0 din 4',
  )
  expect(writes(api)).toEqual([
    {
      method: 'POST',
      path: '/api/loans',
      authorization: `Bearer ${keycloak.accessToken}`,
      contentType: 'application/json',
      body: JSON.stringify({ bookId: 2 }),
    },
  ])

  // Act
  await page.getByTestId('nav-my-loans').click()

  // Assert
  await expect(loanCard(page, 'Ciuleandra').getByTestId('loan-due-date')).toHaveText('Termen: 26.12.2026')
  await expect(loanCard(page, 'Ciuleandra')).toHaveAttribute('data-status', 'ACTIVE')
})

// Mesajele sunt cele din excepțiile online-library-api (loans/exceptions).
for (const refusal of [
  // Fără exemplare libere butonul rămâne: refuzul vine de la server.
  { title: 'Adam și Eva', detail: "Book 'Adam și Eva' has no copy available" },
  { title: 'Ion', detail: 'You already have 3 loans not returned' },
  { title: 'Ion', detail: 'You have an overdue loan and cannot borrow another book' },
  { title: 'Ion', detail: "You have already borrowed the book 'Ion' and have not returned it" },
]) {
  test(`împrumut refuzat cu 409: ${refusal.detail}`, async ({ page }) => {
    // Arrange
    const { api } = await setup(page)
    api.borrowProblem = conflict(refusal.detail)
    await signIn(page)

    // Act
    await bookCard(page, refusal.title).getByTestId('borrow-book').click()

    // Assert
    await expect(page.getByTestId('borrow-error')).toContainText(refusal.detail)
    await expect(page.getByTestId('borrow-success')).toHaveCount(0)
    await expect(page.getByTestId('book-list')).toBeVisible()
    await expect(bookCard(page, refusal.title).getByTestId('borrow-book')).toBeEnabled()
    expect(writes(api)).toHaveLength(1)
  })
}

for (const problem of [
  forbidden,
  { status: 404, title: 'Not Found', detail: 'Book with id 7 was not found' },
  serverError,
]) {
  test(`împrumut cu ${problem.status}: mesajul serverului, fără confirmare`, async ({ page }) => {
    // Arrange
    const { api } = await setup(page)
    api.borrowProblem = problem
    await signIn(page)

    // Act
    await bookCard(page, 'Ion').getByTestId('borrow-book').click()

    // Assert
    await expect(page.getByTestId('borrow-error')).toContainText(problem.detail)
    await expect(page.getByTestId('borrow-success')).toHaveCount(0)
    await expect(page.getByTestId('book-list')).toBeVisible()
  })
}

test('cât timp împrumutul e în curs, butoanele sunt dezactivate și pleacă o singură cerere', async ({ page }) => {
  // Arrange
  const { api } = await setup(page)
  const saving = gate()
  api.writeGate = saving.promise
  await signIn(page)

  // Act
  await bookCard(page, 'Ion').getByTestId('borrow-book').click()

  // Assert
  await expect.poll(() => writes(api).length).toBe(1)
  for (const button of await page.getByTestId('borrow-book').all()) {
    await expect(button).toBeDisabled()
  }

  // Act
  saving.release()

  // Assert
  await expect(page.getByTestId('borrow-success')).toBeVisible()
  await expect(bookCard(page, 'Ion').getByTestId('borrow-book')).toBeEnabled()
  expect(writes(api)).toHaveLength(1)
})

test('POST /api/loans cu 401: trimite la autentificare, cu întoarcere în catalog', async ({ page }) => {
  // Arrange
  const { api, keycloak } = await setup(page)
  api.borrowProblem = invalidToken
  await signIn(page)

  // Act
  await bookCard(page, 'Ion').getByTestId('borrow-book').click()

  // Assert
  await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
  expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(`${APP}/`)
})

// --- Lista ------------------------------------------------------------------------------------

test('lista: ordinea serverului, termen, stare, penalizare și întârzierea marcată vizibil', async ({ page }) => {
  // Arrange
  await setup(page, {
    loans: [
      loan(4, 'Ion'),
      loan(3, 'Gorila', {
        status: 'OVERDUE',
        borrowedAt: '2026-11-25',
        dueDate: '2026-12-09',
        daysLate: 3,
        fine: 6,
      }),
      loan(2, 'Huliganii', {
        status: 'RETURNED',
        borrowedAt: '2026-10-01',
        dueDate: '2026-10-15',
        returnedAt: '2026-10-20',
        daysLate: 5,
        fine: 10,
      }),
      loan(1, 'Maitreyi', {
        status: 'RETURNED',
        borrowedAt: '2026-09-01',
        dueDate: '2026-09-29',
        returnedAt: '2026-09-20',
        renewed: true,
      }),
    ],
  })

  // Act
  await openMyLoans(page)

  // Assert
  await expect(page.getByTestId('loan-list')).toBeVisible()
  await expect(page.getByTestId('loan-card').getByRole('heading')).toHaveText([
    'Ion',
    'Gorila',
    'Huliganii',
    'Maitreyi',
  ])

  const expected = [
    { title: 'Ion', status: 'ACTIVE', label: 'Activ', due: '15.12.2026', returned: null, late: 0, fine: '0' },
    { title: 'Gorila', status: 'OVERDUE', label: 'Întârziat', due: '09.12.2026', returned: null, late: 3, fine: '6' },
    {
      title: 'Huliganii',
      status: 'RETURNED',
      label: 'Returnat',
      due: '15.10.2026',
      returned: '20.10.2026',
      late: 5,
      fine: '10',
    },
    {
      title: 'Maitreyi',
      status: 'RETURNED',
      label: 'Returnat',
      due: '29.09.2026',
      returned: '20.09.2026',
      late: 0,
      fine: '0',
    },
  ]
  for (const item of expected) {
    const card = loanCard(page, item.title)
    await expect(card).toHaveAttribute('data-status', item.status)
    await expect(card.getByTestId('loan-status')).toHaveText(item.label)
    await expect(card.getByTestId('loan-due-date')).toHaveText(`Termen: ${item.due}`)
    await expect(card.getByTestId('loan-fine')).toHaveText(new RegExp(`^Penalizare: ${item.fine}[,.]00 lei$`))
    if (item.returned) {
      await expect(card.getByTestId('loan-returned-at')).toContainText(item.returned)
    } else {
      await expect(card.getByTestId('loan-returned-at')).toHaveCount(0)
    }
    if (item.late > 0) {
      await expect(card.getByTestId('loan-days-late')).toContainText(String(item.late))
    } else {
      await expect(card.getByTestId('loan-days-late')).toHaveCount(0)
    }
  }
  await expect(loanCard(page, 'Maitreyi').getByTestId('loan-renewed')).toBeVisible()
  await expect(page.getByTestId('loan-renewed')).toHaveCount(1)
  await expect(loanCard(page, 'Ion').getByTestId('renew-loan')).toHaveText('Prelungește')

  // Întârzierea se vede și fără a citi textul: chenarul diferă de al unui împrumut activ.
  // tsc verifică e2e fără tipurile DOM: getComputedStyle se declară aici.
  const activeBorder = await loanCard(page, 'Ion').evaluate((element) => {
    const browser = globalThis as unknown as { getComputedStyle: (target: unknown) => { borderTopColor: string } }
    return browser.getComputedStyle(element).borderTopColor
  })
  await expect(loanCard(page, 'Gorila')).not.toHaveCSS('border-top-color', activeBorder)
})

// --- Prelungire -------------------------------------------------------------------------------

test('prelungire: PATCH fără corp, termen nou; a doua încercare arată mesajul 409', async ({ page }) => {
  // Arrange
  const { api, keycloak } = await setup(page, { loans: [loan(1, 'Ion')] })
  await openMyLoans(page)
  const card = loanCard(page, 'Ion')
  await expect(card.getByTestId('loan-due-date')).toHaveText('Termen: 15.12.2026')
  await expect(card.getByTestId('loan-renewed')).toHaveCount(0)

  // Act
  await card.getByTestId('renew-loan').click()

  // Assert
  await expect(page.getByTestId('renew-success')).toContainText('29.12.2026')
  await expect(page.getByTestId('renew-error')).toHaveCount(0)
  await expect(card.getByTestId('loan-due-date')).toHaveText('Termen: 29.12.2026')
  await expect(card.getByTestId('loan-renewed')).toBeVisible()
  await expect(card.getByTestId('renew-loan')).toBeEnabled()
  const patch = {
    method: 'PATCH',
    path: '/api/loans/1/renew',
    authorization: `Bearer ${keycloak.accessToken}`,
    contentType: undefined,
    body: null,
  }
  expect(writes(api)).toEqual([patch])

  // Act: a doua prelungire
  await card.getByTestId('renew-loan').click()

  // Assert
  await expect(page.getByTestId('renew-error')).toContainText('Loan 1 was already renewed once')
  await expect(page.getByTestId('renew-success')).toHaveCount(0)
  await expect(card.getByTestId('loan-due-date')).toHaveText('Termen: 29.12.2026')
  await expect(card.getByTestId('renew-loan')).toBeEnabled()
  expect(writes(api)).toEqual([patch, patch])
})

// Azi, pe serverul simulat, este 12.12.2026. La OVERDUE lista a fost încărcată în ziua termenului
// (11.12), iar prelungirea vine a doua zi: termenul rămâne același, cu o zi de întârziere.
for (const refusal of [
  {
    problem: conflict('Loan 1 is overdue and cannot be renewed'),
    shown: { borrowedAt: '2026-11-27', dueDate: '2026-12-11' },
    now: { status: 'OVERDUE' as const, daysLate: 1, fine: 2 },
  },
  {
    problem: conflict('Loan 1 was already returned'),
    shown: {},
    now: { status: 'RETURNED' as const, returnedAt: '2026-12-12' },
  },
]) {
  test(`prelungire refuzată cu 409: ${refusal.problem.detail}, iar lista se actualizează`, async ({ page }) => {
    // Arrange
    const { api } = await setup(page, { loans: [loan(1, 'Ion', refusal.shown)] })
    await openMyLoans(page)
    await expect(loanCard(page, 'Ion')).toHaveAttribute('data-status', 'ACTIVE')
    // Starea s-a schimbat pe server după ce lista a fost afișată.
    Object.assign(api.loans[0], refusal.now)
    api.renewProblem = refusal.problem

    // Act
    await loanCard(page, 'Ion').getByTestId('renew-loan').click()

    // Assert
    await expect(page.getByTestId('renew-error')).toContainText(refusal.problem.detail)
    await expect(page.getByTestId('renew-success')).toHaveCount(0)
    await expect(loanCard(page, 'Ion')).toHaveAttribute('data-status', refusal.now.status)
    if (refusal.now.status === 'OVERDUE') {
      await expect(loanCard(page, 'Ion').getByTestId('loan-due-date')).toHaveText('Termen: 11.12.2026')
      await expect(loanCard(page, 'Ion').getByTestId('loan-days-late')).toContainText('1')
      await expect(loanCard(page, 'Ion').getByTestId('loan-fine')).toHaveText(/^Penalizare: 2[,.]00 lei$/)
    }
    expect(writes(api)).toHaveLength(1)
  })
}

for (const problem of [
  forbidden,
  { status: 404, title: 'Not Found', detail: 'Loan with id 1 was not found' },
  serverError,
]) {
  test(`prelungire cu ${problem.status}: mesajul serverului, termenul rămâne`, async ({ page }) => {
    // Arrange
    const { api } = await setup(page, { loans: [loan(1, 'Ion')] })
    api.renewProblem = problem
    await openMyLoans(page)

    // Act
    await loanCard(page, 'Ion').getByTestId('renew-loan').click()

    // Assert
    await expect(page.getByTestId('renew-error')).toContainText(problem.detail)
    await expect(page.getByTestId('renew-success')).toHaveCount(0)
    await expect(loanCard(page, 'Ion').getByTestId('loan-due-date')).toHaveText('Termen: 15.12.2026')
  })
}

test('cât timp prelungirea e în curs, butonul e dezactivat și pleacă o singură cerere', async ({ page }) => {
  // Arrange
  const { api } = await setup(page, { loans: [loan(1, 'Ion')] })
  const saving = gate()
  api.writeGate = saving.promise
  await openMyLoans(page)

  // Act
  await loanCard(page, 'Ion').getByTestId('renew-loan').click()

  // Assert
  await expect.poll(() => writes(api).length).toBe(1)
  await expect(loanCard(page, 'Ion').getByTestId('renew-loan')).toBeDisabled()

  // Act
  saving.release()

  // Assert
  await expect(page.getByTestId('renew-success')).toBeVisible()
  expect(writes(api)).toHaveLength(1)
})

test('PATCH renew cu 401: trimite la autentificare, cu întoarcere la /loans', async ({ page }) => {
  // Arrange
  const { api, keycloak } = await setup(page, { loans: [loan(1, 'Ion')] })
  api.renewProblem = invalidToken
  await openMyLoans(page)

  // Act
  await loanCard(page, 'Ion').getByTestId('renew-loan').click()

  // Assert
  await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
  expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(`${APP}/loans`)
})

// --- Stările listei ---------------------------------------------------------------------------

test('cât timp lista se încarcă apare starea de încărcare, nu lista goală', async ({ page }) => {
  // Arrange
  const { api } = await setup(page, { loans: [loan(1, 'Ion')] })
  const loading = gate()
  api.listGate = loading.promise

  // Act
  await openMyLoans(page)

  // Assert
  await expect(page.getByTestId('loans-loading')).toBeVisible()
  await expect(page.getByTestId('loan-list')).toHaveCount(0)
  await expect(page.getByTestId('loans-empty')).toHaveCount(0)
  await expect(page.getByTestId('loans-error')).toHaveCount(0)

  // Act
  loading.release()

  // Assert
  await expect(loanCard(page, 'Ion')).toBeVisible()
  await expect(page.getByTestId('loans-loading')).toHaveCount(0)
})

test('fără împrumuturi: mesajul de listă goală', async ({ page }) => {
  // Arrange
  await setup(page)

  // Act
  await openMyLoans(page)

  // Assert
  await expect(page.getByTestId('loans-empty')).toBeVisible()
  await expect(page.getByTestId('loan-list')).toHaveCount(0)
  await expect(page.getByTestId('loans-loading')).toHaveCount(0)
  await expect(page.getByTestId('loans-error')).toHaveCount(0)
})

for (const problem of [forbidden, serverError]) {
  test(`GET /api/loans cu ${problem.status}: mesajul serverului, apoi „Încearcă din nou”`, async ({ page }) => {
    // Arrange
    const { api } = await setup(page, { loans: [loan(1, 'Ion')] })
    api.listProblem = problem

    // Act
    await openMyLoans(page)

    // Assert
    const error = page.getByTestId('loans-error')
    await expect(error.getByRole('alert')).toHaveText(problem.detail)
    await expect(page.getByTestId('loan-list')).toHaveCount(0)
    await expect(page.getByTestId('loans-empty')).toHaveCount(0)
    await expect(page.getByTestId('loans-loading')).toHaveCount(0)

    // Act
    api.listProblem = null
    const before = reads(api).length
    await error.getByRole('button', { name: 'Încearcă din nou' }).click()

    // Assert
    await expect(loanCard(page, 'Ion')).toBeVisible()
    await expect(error).toHaveCount(0)
    expect(reads(api).length).toBeGreaterThan(before)
  })
}

// Sesiune pierdută: reîmprospătarea tokenului este refuzată în timp ce membrul stă pe /loans.
for (const action of [
  { button: 'Prelungește', listProblem: null },
  { button: 'Încearcă din nou', listProblem: serverError },
]) {
  test(`sesiune pierdută, apoi „${action.button}”: autentificare, cu întoarcere la /loans`, async ({ page }) => {
    // Arrange: token scurt, deci fiecare cerere încearcă mai întâi reîmprospătarea.
    const { api, keycloak } = await setup(page, { loans: [loan(1, 'Ion')], accessLifetime: 25 })
    api.listProblem = action.listProblem
    await openMyLoans(page)
    const button = page.getByRole('button', { name: action.button })
    await expect(button).toBeVisible()
    keycloak.refreshRefused = true
    const tokenRequestsBefore = keycloak.tokenRequests.length

    // Act
    await button.click()

    // Assert
    await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
    expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(`${APP}/loans`)
    expect(keycloak.tokenRequests.slice(tokenRequestsBefore).map((form) => form.get('grant_type'))).toContain(
      'refresh_token',
    )
    expect(api.loans[0].renewed).toBe(false)

    // Act: autentificare din nou
    keycloak.refreshRefused = false
    api.listProblem = null
    await page.getByLabel('Email').fill(member.email)
    await page.getByLabel('Parolă').fill(TEST_PASSWORD)
    await page.getByRole('button', { name: 'Sign In' }).click()

    // Assert
    await expect(page).toHaveURL(`${APP}/loans`)
    await expect(loanCard(page, 'Ion')).toBeVisible()
  })
}

test('GET /api/loans cu 401: trimite la autentificare, cu întoarcere la /loans', async ({ page }) => {
  // Arrange
  const { api, keycloak } = await setup(page)
  api.listProblem = invalidToken
  await signIn(page)

  // Act
  await page.getByTestId('nav-my-loans').click()

  // Assert
  await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
  expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(`${APP}/loans`)
})
