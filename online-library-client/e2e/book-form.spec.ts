import { expect, test, type Page, type Route } from '@playwright/test'
import { API_URL, KEYCLOAK_AUTH_URL, TEST_PASSWORD, jsonResponse, member, mockApi, mockConfig } from './mock-api.ts'
import { authors, books, mockCatalog } from './mock-catalog.ts'
import { mockKeycloak } from './mock-keycloak.ts'

const APP = 'http://localhost:5178'

const librarian = {
  ...member,
  email: 'bib@example.com',
  fullName: 'Bogdan Bibliotecaru',
  roles: ['LIBRARIAN'],
  authorities: ['BOOK_WRITE', 'AUTHOR_WRITE', 'LOAN_READ_ALL', 'LOAN_MANAGE'],
}

// Cartea cu doi autori: Mircea Eliade (3) și Ioan Petru Culianu (1).
const existing = books[2]

const newBook = { isbn: '9789734612345', title: 'Nuntă în cer', year: '1938', copies: '4' }

const serverError = { status: 500, title: 'Internal Server Error', detail: 'Unexpected server error' }
const invalidToken = { status: 401, title: 'Unauthorized', detail: 'Authentication is required to access this resource' }
const duplicateIsbn = {
  status: 409,
  title: 'Conflict',
  detail: `Book with ISBN '${newBook.isbn}' already exists`,
}

interface Problem {
  status: number
  title: string
  detail: string
  errors?: Record<string, string>
}

interface Write {
  method: string
  path: string
  authorization: string | undefined
  body: unknown
}

interface FormMock {
  writes: Write[]
  /** Căile cererilor GET /api/books/{id}. */
  bookReads: string[]
  saveProblem: Problem | null
  saveGate: Promise<void> | null
  bookProblem: Problem | null
  bookGate: Promise<void> | null
  authorList: typeof authors
  authorsProblem: Problem | null
  authorsGate: Promise<void> | null
}

/** Se apelează după mockCatalog: ruta înregistrată ultima are prioritate. */
async function mockBookForm(page: Page): Promise<FormMock> {
  const mock: FormMock = {
    writes: [],
    bookReads: [],
    saveProblem: null,
    saveGate: null,
    bookProblem: null,
    bookGate: null,
    authorList: authors,
    authorsProblem: null,
    authorsGate: null,
  }

  const answer = (route: Route, problem: Problem | null, status: number, body: unknown) =>
    problem ? jsonResponse(route, problem.status, problem) : jsonResponse(route, status, body)

  await page.route(
    (url) => url.origin === API_URL && /^\/api\/(authors|books(\/[^/]+)?)$/.test(url.pathname),
    async (route) => {
      const request = route.request()
      const method = request.method()
      const path = new URL(request.url()).pathname

      if (method === 'POST' || method === 'PUT') {
        mock.writes.push({
          method,
          path,
          authorization: request.headers()['authorization'],
          body: request.postDataJSON(),
        })
        await mock.saveGate
        return answer(route, mock.saveProblem, method === 'POST' ? 201 : 200, existing)
      }
      if (method === 'GET' && path === '/api/authors') {
        await mock.authorsGate
        return answer(route, mock.authorsProblem, 200, mock.authorList)
      }
      if (method === 'GET' && path.startsWith('/api/books/')) {
        mock.bookReads.push(path)
        await mock.bookGate
        const found = books.find((item) => path === `/api/books/${item.id}`)
        const id = path.slice('/api/books/'.length)
        const missing = { status: 404, title: 'Not Found', detail: `Book with id ${id} was not found` }
        return answer(route, mock.bookProblem ?? (found ? null : missing), 200, found)
      }
      return route.fallback()
    },
  )
  return mock
}

function gate() {
  let release = () => {}
  const promise = new Promise<void>((resolve) => {
    release = resolve
  })
  return { promise, release: () => release() }
}

async function setup(page: Page, user: typeof member = librarian) {
  await mockConfig(page)
  await mockApi(page, user)
  await mockCatalog(page)
  const form = await mockBookForm(page)
  const keycloak = await mockKeycloak(page)
  return { form, keycloak }
}

async function signIn(page: Page, user: typeof member = librarian) {
  await page.goto('/')
  await page.getByTestId('login-link').click()
  await page.getByLabel('Email').fill(user.email)
  await page.getByLabel('Parolă').fill(TEST_PASSWORD)
  await page.getByRole('button', { name: 'Sign In' }).click()
  await expect(page.getByTestId('user-name')).toHaveText(user.fullName)
}

async function fillNewBook(page: Page) {
  await page.getByTestId('book-form-isbn').fill(newBook.isbn)
  await page.getByTestId('book-form-title').fill(newBook.title)
  await page.getByTestId('book-form-year').fill(newBook.year)
  await page.getByTestId('book-form-copies').fill(newBook.copies)
  await page.getByLabel('Mircea Eliade').check()
}

async function expectNewBookValues(page: Page) {
  await expect(page.getByTestId('book-form-isbn')).toHaveValue(newBook.isbn)
  await expect(page.getByTestId('book-form-title')).toHaveValue(newBook.title)
  await expect(page.getByTestId('book-form-year')).toHaveValue(newBook.year)
  await expect(page.getByTestId('book-form-copies')).toHaveValue(newBook.copies)
  await expect(page.getByLabel('Mircea Eliade')).toBeChecked()
  await expect(page.getByLabel('Liviu Rebreanu')).not.toBeChecked()
}

const newBookBody = {
  isbn: newBook.isbn,
  title: newBook.title,
  publishedYear: 1938,
  totalCopies: 4,
  authorIds: [3],
}

const sortedIds = (body: unknown) => [...(body as { authorIds: number[] }).authorIds].sort((a, b) => a - b)

test('LIBRARIAN: ajunge la formular din „Carte nouă”, din „Editează” și prin adresă directă', async ({ page }) => {
  // Arrange
  await setup(page)
  await signIn(page)

  // Act
  await page.getByTestId('nav-new-book').click()

  // Assert
  await expect(page).toHaveURL(`${APP}/books/new`)
  await expect(page.getByTestId('book-form')).toBeVisible()
  await expect(page.getByTestId('book-form-isbn')).toHaveValue('')

  // Act
  await page.goto('/')
  await page
    .getByTestId('book-card')
    .filter({ has: page.getByRole('heading', { name: existing.title, exact: true }) })
    .getByTestId('edit-book')
    .click()

  // Assert
  await expect(page).toHaveURL(`${APP}/books/${existing.id}/edit`)
  await expect(page.getByTestId('book-form-title')).toHaveValue(existing.title)

  // Act: reîncărcare pe adresa de creare
  await page.goto('/books/new')

  // Assert
  await expect(page.getByTestId('book-form')).toBeVisible()
  await expect(page).toHaveURL(`${APP}/books/new`)

  // Act: reîncărcare pe adresa de editare
  await page.goto(`/books/${existing.id}/edit`)

  // Assert
  await expect(page.getByTestId('book-form-title')).toHaveValue(existing.title)
  await expect(page).toHaveURL(`${APP}/books/${existing.id}/edit`)
})

test('adresă directă: cât timp profilul se încarcă se așteaptă, fără redirecționare', async ({ page }) => {
  // Arrange
  await setup(page)
  await signIn(page)
  const me = gate()
  await page.route(`${API_URL}/api/users/me`, async (route) => {
    await me.promise
    return route.fallback()
  })

  // Act
  await page.goto('/books/new')

  // Assert
  await expect(page.getByTestId('session-loading')).toBeVisible()
  await expect(page.getByTestId('book-form')).toHaveCount(0)
  await expect(page).toHaveURL(`${APP}/books/new`)

  // Act
  me.release()

  // Assert
  await expect(page.getByTestId('book-form')).toBeVisible()
  await expect(page.getByTestId('session-loading')).toHaveCount(0)
  await expect(page).toHaveURL(`${APP}/books/new`)
})

for (const visitor of [
  { name: 'vizitatorul anonim', user: null },
  { name: 'MEMBER', user: member },
]) {
  for (const path of ['/books/new', `/books/${existing.id}/edit`]) {
    test(`${visitor.name}: fără legături și fără formular la adresa directă ${path}`, async ({ page }) => {
      // Arrange
      const { form } = await setup(page, member)
      if (visitor.user) {
        await signIn(page, visitor.user)
      }

      // Act
      await page.goto(path)

      // Assert: ajunge în catalog
      await expect(page).toHaveURL(`${APP}/`)
      await expect(page.getByTestId('book-list')).toBeVisible()
      await expect(page.getByTestId(visitor.user ? 'user-name' : 'login-link')).toBeVisible()
      await expect(page.getByTestId('book-form')).toHaveCount(0)
      await expect(page.getByTestId('nav-new-book')).toHaveCount(0)
      await expect(page.getByTestId('edit-book')).toHaveCount(0)
      expect(form.bookReads).toEqual([])
      expect(form.writes).toEqual([])
    })
  }
}

test('creare cu mai mulți autori: un singur POST cu corpul din contract', async ({ page }) => {
  // Arrange
  const { form, keycloak } = await setup(page)
  await signIn(page)
  await page.getByTestId('nav-new-book').click()

  // Act: trei autori bifați, unul debifat
  await fillNewBook(page)
  await page.getByLabel('Liviu Rebreanu').check()
  await page.getByLabel('Ioan Petru Culianu').check()
  await page.getByLabel('Liviu Rebreanu').uncheck()
  await page.getByTestId('book-save').click()

  // Assert
  await expect(page).toHaveURL(`${APP}/`)
  await expect(page.getByTestId('book-list')).toBeVisible()
  expect(form.writes).toHaveLength(1)
  const [write] = form.writes
  expect(write.method).toBe('POST')
  expect(write.path).toBe('/api/books')
  expect(write.authorization).toBe(`Bearer ${keycloak.accessToken}`)
  expect({ ...(write.body as object), authorIds: sortedIds(write.body) }).toEqual({
    ...newBookBody,
    authorIds: [1, 3],
  })
})

test('editare: câmpurile și autorii cărții sunt completați, apoi un PUT cu valorile noi', async ({ page }) => {
  // Arrange
  const { form, keycloak } = await setup(page)
  await signIn(page)

  // Act
  await page.goto(`/books/${existing.id}/edit`)

  // Assert
  await expect(page.getByTestId('book-form-isbn')).toHaveValue(existing.isbn)
  await expect(page.getByTestId('book-form-title')).toHaveValue(existing.title)
  await expect(page.getByTestId('book-form-year')).toHaveValue(String(existing.publishedYear))
  await expect(page.getByTestId('book-form-copies')).toHaveValue(String(existing.totalCopies))
  await expect(page.getByLabel('Mircea Eliade')).toBeChecked()
  await expect(page.getByLabel('Ioan Petru Culianu')).toBeChecked()
  await expect(page.getByLabel('Liviu Rebreanu')).not.toBeChecked()

  // Act
  await page.getByTestId('book-form-title').fill('Titlu revizuit')
  await page.getByTestId('book-form-copies').fill('7')
  await page.getByLabel('Ioan Petru Culianu').uncheck()
  await page.getByLabel('Liviu Rebreanu').check()
  await page.getByTestId('book-save').click()

  // Assert
  await expect(page).toHaveURL(`${APP}/`)
  expect(form.writes).toHaveLength(1)
  const [write] = form.writes
  expect(write.method).toBe('PUT')
  expect(write.path).toBe(`/api/books/${existing.id}`)
  expect(write.authorization).toBe(`Bearer ${keycloak.accessToken}`)
  expect({ ...(write.body as object), authorIds: sortedIds(write.body) }).toEqual({
    isbn: existing.isbn,
    title: 'Titlu revizuit',
    publishedYear: existing.publishedYear,
    totalCopies: 7,
    authorIds: [2, 3],
  })
})

test('400: fiecare eroare din `errors` apare la câmpul ei, apoi salvarea corectată reușește', async ({ page }) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)
  await page.getByTestId('nav-new-book').click()
  await fillNewBook(page)
  const errors = {
    isbn: 'must have exactly 13 digits',
    title: 'must not be blank',
    publishedYear: 'must be between 1450 and the current year',
    totalCopies: 'must be greater than or equal to 1',
    authorIds: 'must not be empty',
  }
  form.saveProblem = { status: 400, title: 'Bad Request', detail: 'Request validation failed', errors }

  // Act
  await page.getByTestId('book-save').click()

  // Assert
  for (const [field, message] of Object.entries(errors)) {
    await expect(page.getByTestId(`error-${field}`)).toHaveText(message)
  }
  await expect(page.getByTestId('book-save-error')).toContainText('Request validation failed')
  await expect(page).toHaveURL(`${APP}/books/new`)
  await expectNewBookValues(page)

  // Act: serverul mai respinge un singur câmp
  form.saveProblem = { ...form.saveProblem, errors: { isbn: errors.isbn } }
  await page.getByTestId('book-save').click()

  // Assert: erorile vechi dispar
  await expect(page.getByTestId('error-title')).toHaveCount(0)
  await expect(page.getByTestId('error-publishedYear')).toHaveCount(0)
  await expect(page.getByTestId('error-totalCopies')).toHaveCount(0)
  await expect(page.getByTestId('error-authorIds')).toHaveCount(0)
  await expect(page.getByTestId('error-isbn')).toHaveText(errors.isbn)

  // Act
  form.saveProblem = null
  await page.getByTestId('book-save').click()

  // Assert
  await expect(page).toHaveURL(`${APP}/`)
  expect(form.writes).toHaveLength(3)
})

test('409 ISBN duplicat la creare: mesajul serverului, valorile rămân și se poate reîncerca', async ({ page }) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)
  await page.getByTestId('nav-new-book').click()
  await fillNewBook(page)
  form.saveProblem = duplicateIsbn

  // Act
  await page.getByTestId('book-save').click()

  // Assert
  await expect(page.getByTestId('book-save-error')).toContainText(duplicateIsbn.detail)
  await expect(page).toHaveURL(`${APP}/books/new`)
  await expectNewBookValues(page)
  await expect(page.getByTestId('book-save')).toBeEnabled()

  // Act
  form.saveProblem = null
  await page.getByTestId('book-form-isbn').fill('9789734612346')
  await page.getByTestId('book-save').click()

  // Assert
  await expect(page).toHaveURL(`${APP}/`)
  expect(form.writes.map((write) => write.body)).toEqual([
    newBookBody,
    { ...newBookBody, isbn: '9789734612346' },
  ])
})

const updateConflicts = [
  duplicateIsbn,
  { status: 409, title: 'Conflict', detail: 'Total copies 1 is below the 2 copies not returned' },
]

for (const problem of updateConflicts) {
  test(`409 la editare (${problem.detail}): mesajul serverului, valorile rămân`, async ({ page }) => {
    // Arrange
    const { form } = await setup(page)
    await signIn(page)
    await page.goto(`/books/${existing.id}/edit`)
    await page.getByTestId('book-form-isbn').fill(newBook.isbn)
    await page.getByTestId('book-form-copies').fill('1')
    form.saveProblem = problem

    // Act
    await page.getByTestId('book-save').click()

    // Assert
    await expect(page.getByTestId('book-save-error')).toContainText(problem.detail)
    await expect(page).toHaveURL(`${APP}/books/${existing.id}/edit`)
    await expect(page.getByTestId('book-form-isbn')).toHaveValue(newBook.isbn)
    await expect(page.getByTestId('book-form-copies')).toHaveValue('1')
    await expect(page.getByTestId('book-form-title')).toHaveValue(existing.title)
    await expect(page.getByLabel('Mircea Eliade')).toBeChecked()
    await expect(page.getByLabel('Ioan Petru Culianu')).toBeChecked()
  })
}

const saveFailures = [
  { status: 403, title: 'Forbidden', detail: 'You do not have permission to access this resource' },
  { status: 404, title: 'Not Found', detail: 'Author with id 3 was not found' },
  serverError,
]

for (const problem of saveFailures) {
  test(`POST cu ${problem.status}: mesajul serverului, valorile rămân`, async ({ page }) => {
    // Arrange
    const { form } = await setup(page)
    await signIn(page)
    await page.getByTestId('nav-new-book').click()
    await fillNewBook(page)
    form.saveProblem = problem

    // Act
    await page.getByTestId('book-save').click()

    // Assert
    await expect(page.getByTestId('book-save-error')).toContainText(problem.detail)
    await expect(page).toHaveURL(`${APP}/books/new`)
    await expectNewBookValues(page)
    await expect(page.getByTestId('book-save')).toBeEnabled()
    expect(form.writes).toHaveLength(1)
  })
}

test('POST cu 401: trimite la autentificare, cu întoarcere pe același ecran', async ({ page }) => {
  // Arrange
  const { form, keycloak } = await setup(page)
  await signIn(page)
  await page.getByTestId('nav-new-book').click()
  await fillNewBook(page)
  form.saveProblem = invalidToken

  // Act
  await page.getByTestId('book-save').click()

  // Assert
  await expect(page).toHaveURL(new RegExp(`^${KEYCLOAK_AUTH_URL}\\?`))
  await expect(page.getByRole('heading', { name: 'Autentificare Keycloak' })).toBeVisible()
  expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(`${APP}/books/new`)
})

test('cât timp salvarea e în curs, butonul e dezactivat și pleacă o singură cerere', async ({ page }) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)
  await page.getByTestId('nav-new-book').click()
  await fillNewBook(page)
  const saving = gate()
  form.saveGate = saving.promise

  // Act
  await page.getByTestId('book-save').click()

  // Assert
  await expect(page.getByTestId('book-save')).toBeDisabled()
  await expect.poll(() => form.writes.length).toBe(1)

  // Act
  saving.release()

  // Assert
  await expect(page).toHaveURL(`${APP}/`)
  expect(form.writes).toHaveLength(1)
})

test('editare: cât timp cartea se încarcă apare scheletul, nu formularul gol', async ({ page }) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)
  const loading = gate()
  form.bookGate = loading.promise

  // Act
  await page.goto(`/books/${existing.id}/edit`)

  // Assert
  await expect(page.getByTestId('book-form-loading')).toBeVisible()
  await expect(page.getByTestId('book-form')).toHaveCount(0)

  // Act
  loading.release()

  // Assert
  await expect(page.getByTestId('book-form-title')).toHaveValue(existing.title)
  await expect(page.getByTestId('book-form-loading')).toHaveCount(0)
})

test('editare: carte inexistentă (404) arată mesajul serverului, fără formular', async ({ page }) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)

  // Act
  await page.goto('/books/999/edit')

  // Assert
  await expect(page.getByTestId('book-form-load-error')).toContainText('Book with id 999 was not found')
  await expect(page.getByTestId('book-form')).toHaveCount(0)
  await expect(page.getByTestId('book-form-loading')).toHaveCount(0)
  expect(form.writes).toEqual([])
})

test('editare: GET cu 500 arată mesajul serverului, apoi „Încearcă din nou” completează formularul', async ({
  page,
}) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)
  form.bookProblem = serverError
  await page.goto(`/books/${existing.id}/edit`)
  const error = page.getByTestId('book-form-load-error')
  await expect(error).toContainText(serverError.detail)
  await expect(page.getByTestId('book-form')).toHaveCount(0)

  // Act
  form.bookProblem = null
  await error.getByRole('button', { name: 'Încearcă din nou' }).click()

  // Assert
  await expect(page.getByTestId('book-form-title')).toHaveValue(existing.title)
  await expect(error).toHaveCount(0)
})

test('editare: GET cu 401 trimite la autentificare, cu întoarcere pe același ecran', async ({ page }) => {
  // Arrange
  const { form, keycloak } = await setup(page)
  await signIn(page)
  form.bookProblem = invalidToken

  // Act
  await page.goto(`/books/${existing.id}/edit`)

  // Assert
  await expect(page.getByRole('heading', { name: 'Autentificare Keycloak' })).toBeVisible()
  expect(new URL(keycloak.authNavigations.at(-1)!).searchParams.get('redirect_uri')).toBe(
    `${APP}/books/${existing.id}/edit`,
  )
})

test('editare cu id nevalid în adresă: mesaj, fără formular și fără cerere pentru carte', async ({ page }) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)

  // Act
  await page.goto('/books/abc/edit')

  // Assert
  await expect(page.getByTestId('book-form-invalid')).toBeVisible()
  await expect(page.getByTestId('book-form')).toHaveCount(0)
  expect(form.bookReads).toEqual([])
})

test('cât timp autorii se încarcă apare starea lor și nu se poate salva', async ({ page }) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)
  const loading = gate()
  form.authorsGate = loading.promise

  // Act
  await page.goto('/books/new')

  // Assert
  await expect(page.getByTestId('book-form-authors-loading')).toBeVisible()
  await expect(page.getByTestId('book-save')).toBeDisabled()
  await expect(page.getByTestId('book-form-authors-empty')).toHaveCount(0)

  // Act
  loading.release()

  // Assert
  await expect(page.getByTestId('book-form-authors').getByRole('checkbox')).toHaveCount(authors.length)
  await expect(page.getByTestId('book-form-authors-loading')).toHaveCount(0)
  await expect(page.getByTestId('book-save')).toBeEnabled()
})

test('fără niciun autor: mesajul de listă goală, fără căsuțe', async ({ page }) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)
  form.authorList = []

  // Act
  await page.goto('/books/new')

  // Assert
  await expect(page.getByTestId('book-form-authors-empty')).toBeVisible()
  await expect(page.getByTestId('book-form-authors').getByRole('checkbox')).toHaveCount(0)
  await expect(page.getByTestId('authors-error')).toHaveCount(0)
})

test('GET /api/authors cu 500: mesajul serverului, fără salvare, apoi reîncercare cu valorile păstrate', async ({
  page,
}) => {
  // Arrange
  const { form } = await setup(page)
  await signIn(page)
  form.authorsProblem = serverError
  await page.goto('/books/new')
  const error = page.getByTestId('authors-error')
  await expect(error).toContainText(serverError.detail)
  await expect(page.getByTestId('book-save')).toBeDisabled()
  await page.getByTestId('book-form-title').fill(newBook.title)

  // Act
  form.authorsProblem = null
  await error.getByRole('button', { name: 'Încearcă din nou' }).click()

  // Assert
  await expect(page.getByTestId('book-form-authors').getByRole('checkbox')).toHaveCount(authors.length)
  await expect(error).toHaveCount(0)
  await expect(page.getByTestId('book-form-title')).toHaveValue(newBook.title)
  await expect(page.getByTestId('book-save')).toBeEnabled()
  expect(form.writes).toEqual([])
})
