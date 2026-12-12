import { useState, type FormEvent } from 'react'
import { Button } from '@/components/ui/button'
import { useAuth } from '@/features/auth/useAuth'
import { borrowBook } from '@/features/myLoans/api'
import { describeLoanFailure, formatDay } from '@/features/myLoans/format'
import { LoanOutcomeAlert } from '@/features/myLoans/LoanOutcomeAlert'
import type { LoanOutcome } from '@/features/myLoans/types'
import { isApiError } from '@/lib/api'
import { useAsync } from '@/lib/useAsync'
import { getAuthors, getBooks } from './api'
import { BookList } from './BookList'
import { ReadError } from './parts'
import type { Book } from './types'

export function CatalogPage() {
  const { user, login } = useAuth()
  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [authorId, setAuthorId] = useState<number | null>(null)
  const [pageIndex, setPageIndex] = useState(0)
  const [booksReloadKey, setBooksReloadKey] = useState(0)
  const [authorsReloadKey, setAuthorsReloadKey] = useState(0)

  const [busy, setBusy] = useState(false)
  const [outcome, setOutcome] = useState<LoanOutcome | null>(null)
  const canBorrow = user?.authorities.includes('LOAN_CREATE') ?? false

  const books = useAsync((signal) => getBooks({ search, authorId, page: pageIndex }, signal), [
    search,
    authorId,
    pageIndex,
    booksReloadKey,
  ])
  const authors = useAsync((signal) => getAuthors(signal), [authorsReloadKey])

  // Lista s-a scurtat între timp: pagina cerută nu mai există, se cere ultima validă.
  const loaded = books.data
  if (loaded !== null && loaded.page > 0 && loaded.page >= loaded.totalPages) {
    setPageIndex(Math.max(loaded.totalPages - 1, 0))
  }

  const submitSearch = (event: FormEvent) => {
    event.preventDefault()
    setSearch(searchInput)
    setPageIndex(0)
  }

  const chooseAuthor = (value: string) => {
    setAuthorId(value === '' ? null : Number(value))
    setPageIndex(0)
  }

  const borrow = async (book: Book) => {
    setBusy(true)
    setOutcome(null)
    try {
      const loan = await borrowBook(book.id)
      setOutcome({
        ok: true,
        message: `Ai împrumutat cartea „${loan.bookTitle}”. Termen: ${formatDay(loan.dueDate)}.`,
      })
    } catch (error) {
      if (isApiError(error) && error.status === 401) {
        await login()
      } else {
        setOutcome({ ok: false, failure: describeLoanFailure(error) })
      }
    } finally {
      setBusy(false)
      setBooksReloadKey((key) => key + 1)
    }
  }

  return (
    <section className="space-y-4">
      <h1 className="text-2xl font-bold tracking-tight">Catalog</h1>
      <form className="flex flex-wrap items-end gap-3" onSubmit={submitSearch} role="search">
        <label className="flex flex-col gap-1 text-sm">
          Caută în titlu
          <input
            type="search"
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
            className="h-9 w-64 max-w-full rounded-md border border-border bg-background px-3"
            data-testid="search-input"
          />
        </label>
        <label className="flex flex-col gap-1 text-sm">
          Autor
          <select
            value={authorId === null ? '' : String(authorId)}
            onChange={(event) => chooseAuthor(event.target.value)}
            className="h-9 max-w-full rounded-md border border-border bg-background px-3"
            data-testid="author-filter"
          >
            <option value="">Toți autorii</option>
            {authors.data?.map((author) => (
              <option key={author.id} value={author.id}>
                {author.fullName}
              </option>
            ))}
          </select>
        </label>
        <Button type="submit" data-testid="search-submit">
          Caută
        </Button>
      </form>
      {authors.error !== null && (
        <ReadError
          message={`Autorii nu au putut fi încărcați: ${authors.error}`}
          testId="authors-error"
          onRetry={() => setAuthorsReloadKey((key) => key + 1)}
        />
      )}
      {canBorrow && outcome !== null && <LoanOutcomeAlert outcome={outcome} testId="borrow" />}
      <BookList
        loading={books.loading}
        error={books.error}
        page={books.data}
        canEdit={user?.authorities.includes('BOOK_WRITE') ?? false}
        canBorrow={canBorrow}
        busy={busy}
        onBorrow={borrow}
        onRetry={() => setBooksReloadKey((key) => key + 1)}
        onPageChange={setPageIndex}
      />
    </section>
  )
}
