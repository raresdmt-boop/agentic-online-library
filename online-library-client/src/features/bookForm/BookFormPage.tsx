import { useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '@/features/auth/useAuth'
import { getAuthors } from '@/features/catalog/api'
import { ReadError } from '@/features/catalog/parts'
import { isApiError } from '@/lib/api'
import { useAsync } from '@/lib/useAsync'
import { createBook, getBook, updateBook } from './api'
import { BookForm } from './BookForm'
import { describeFailure, EMPTY_VALUES, valuesFromBook } from './form'
import { FormSkeleton } from './parts'
import type { BookRequest, SaveFailure } from './types'

export function BookFormPage() {
  const { id } = useParams()
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const { login } = useAuth()
  const [bookReloadKey, setBookReloadKey] = useState(0)
  const [authorsReloadKey, setAuthorsReloadKey] = useState(0)
  const [busy, setBusy] = useState(false)
  const [failure, setFailure] = useState<SaveFailure | null>(null)

  const editing = id !== undefined
  const bookId = id !== undefined && /^[1-9]\d*$/.test(id) ? Number(id) : null

  // Un 401 duce la autentificare, apoi înapoi pe același ecran.
  const guardRead =
    <T,>(read: (signal: AbortSignal) => Promise<T>) =>
    async (signal: AbortSignal) => {
      try {
        return await read(signal)
      } catch (error) {
        if (isApiError(error) && error.status === 401) {
          await login(pathname)
        }
        throw error
      }
    }

  const book = useAsync(bookId === null ? null : guardRead((signal) => getBook(bookId, signal)), [
    bookId,
    bookReloadKey,
  ])
  const authors = useAsync(guardRead((signal) => getAuthors(signal)), [authorsReloadKey])

  const retryAuthors = () => setAuthorsReloadKey((key) => key + 1)

  const save = async (request: BookRequest) => {
    setBusy(true)
    setFailure(null)
    try {
      if (bookId === null) {
        await createBook(request)
      } else {
        await updateBook(bookId, request)
      }
      navigate('/')
    } catch (error) {
      if (!isApiError(error)) {
        setFailure({ title: 'Eroare', message: 'A apărut o eroare neașteptată.', fieldErrors: {}, details: [] })
      } else if (error.status === 401) {
        await login(pathname)
      } else {
        setFailure(describeFailure(error.status, error.detail, error.errors))
        // Un autor șters între timp: lista se cere din nou.
        if (error.status === 404) {
          retryAuthors()
        }
      }
    } finally {
      setBusy(false)
    }
  }

  let body
  if (editing && bookId === null) {
    body = (
      <p className="text-sm text-muted-foreground" data-testid="book-form-invalid">
        Cartea cerută nu există.
      </p>
    )
  } else if (editing && book.error !== null) {
    body = (
      <ReadError
        message={book.error}
        testId="book-form-load-error"
        onRetry={() => setBookReloadKey((key) => key + 1)}
      />
    )
  } else if (editing && book.data === null) {
    body = <FormSkeleton />
  } else {
    body = (
      <BookForm
        key={book.data?.id ?? 'new'}
        initial={book.data === null ? EMPTY_VALUES : valuesFromBook(book.data)}
        authors={authors.data}
        authorsLoading={authors.loading}
        authorsError={authors.error}
        busy={busy}
        failure={failure}
        submitLabel={editing ? 'Salvează' : 'Creează cartea'}
        onRetryAuthors={retryAuthors}
        onSubmit={save}
      />
    )
  }

  return (
    <section className="space-y-4">
      <h1 className="text-2xl font-bold tracking-tight">{editing ? 'Editează cartea' : 'Carte nouă'}</h1>
      {body}
    </section>
  )
}
