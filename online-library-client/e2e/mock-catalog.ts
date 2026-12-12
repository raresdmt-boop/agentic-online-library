import type { Page } from '@playwright/test'
import { API_URL, jsonResponse } from './mock-api.ts'

// Forme din openapi.yaml: AuthorResponse, BookResponse, PageResponseBookResponse, ProblemDetail.
export const authors = [
  { id: 1, fullName: 'Ioan Petru Culianu' },
  { id: 2, fullName: 'Liviu Rebreanu' },
  { id: 3, fullName: 'Mircea Eliade' },
]

const [culianu, rebreanu, eliade] = authors

function book(id: number, title: string, writers: typeof authors, availableCopies = 2, totalCopies = 3) {
  return {
    id,
    isbn: `97897300000${String(id).padStart(2, '0')}`,
    title,
    publishedYear: 1900 + id,
    totalCopies,
    availableCopies,
    createdAt: '2026-01-15T10:00:00Z',
    authors: writers,
  }
}

/** 13 cărți sortate după titlu: cu size implicit 12 ies exact două pagini. */
export const books = [
  book(1, 'Adam și Eva', [rebreanu], 0, 2),
  book(2, 'Ciuleandra', [rebreanu], 1, 4),
  book(3, 'Dicționar al religiilor', [eliade, culianu]),
  book(4, 'Domnișoara Christina', [eliade]),
  book(5, 'Gorila', [rebreanu]),
  book(6, 'Huliganii', [eliade]),
  book(7, 'Ion', [rebreanu]),
  book(8, 'Isabel și apele diavolului', [eliade]),
  book(9, 'Maitreyi', [eliade]),
  book(10, 'Noaptea de Sânziene', [eliade]),
  book(11, 'Pădurea spânzuraților', [rebreanu]),
  book(12, 'Răscoala', [rebreanu]),
  book(13, 'Șarpele', [eliade]),
]

export interface Problem {
  status: number
  title: string
  detail: string
}

export interface CatalogMock {
  /** Parametrii și antetul Authorization ai fiecărui GET /api/books. */
  bookRequests: { query: Record<string, string>; authorization: string | undefined }[]
  /** Antetul Authorization al fiecărui GET /api/authors. */
  authorRequests: (string | undefined)[]
  /** Cât e setată, ruta răspunde cu această problemă în locul datelor. */
  booksProblem: Problem | null
  authorsProblem: Problem | null
  /** GET /api/books răspunde abia după această promisiune. */
  booksGate: Promise<void> | null
}

/** Se apelează după mockApi: ruta înregistrată ultima are prioritate. */
export async function mockCatalog(page: Page, data: typeof books = books): Promise<CatalogMock> {
  const mock: CatalogMock = {
    bookRequests: [],
    authorRequests: [],
    booksProblem: null,
    authorsProblem: null,
    booksGate: null,
  }

  await page.route(
    (url) => url.origin === API_URL && ['/api/books', '/api/authors'].includes(url.pathname),
    async (route) => {
      const request = route.request()
      if (request.method() !== 'GET') {
        return route.fallback()
      }
      const url = new URL(request.url())
      const authorization = request.headers()['authorization']

      if (url.pathname === '/api/authors') {
        mock.authorRequests.push(authorization)
        const problem = mock.authorsProblem
        return problem ? jsonResponse(route, problem.status, problem) : jsonResponse(route, 200, authors)
      }

      const query = Object.fromEntries(url.searchParams)
      mock.bookRequests.push({ query, authorization })
      await mock.booksGate
      const problem = mock.booksProblem
      if (problem) {
        return jsonResponse(route, problem.status, problem)
      }
      const text = (query.search ?? '').toLowerCase()
      const found = data.filter(
        (item) =>
          item.title.toLowerCase().includes(text) &&
          (query.authorId === undefined || item.authors.some((author) => String(author.id) === query.authorId)),
      )
      const index = Number(query.page ?? 0)
      const size = Number(query.size ?? 12)
      return jsonResponse(route, 200, {
        content: found.slice(index * size, (index + 1) * size),
        page: index,
        size,
        totalElements: found.length,
        totalPages: Math.ceil(found.length / size),
      })
    },
  )
  return mock
}
