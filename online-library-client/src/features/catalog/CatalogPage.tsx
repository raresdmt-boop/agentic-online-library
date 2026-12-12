import { useState, type FormEvent } from 'react'
import { Button } from '@/components/ui/button'
import { useAuth } from '@/features/auth/useAuth'
import { useAsync } from '@/lib/useAsync'
import { getAuthors, getBooks } from './api'
import { BookList } from './BookList'
import { ReadError } from './parts'

export function CatalogPage() {
  const { user } = useAuth()
  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [authorId, setAuthorId] = useState<number | null>(null)
  const [pageIndex, setPageIndex] = useState(0)
  const [booksReloadKey, setBooksReloadKey] = useState(0)
  const [authorsReloadKey, setAuthorsReloadKey] = useState(0)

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
      <BookList
        loading={books.loading}
        error={books.error}
        page={books.data}
        canEdit={user?.authorities.includes('BOOK_WRITE') ?? false}
        onRetry={() => setBooksReloadKey((key) => key + 1)}
        onPageChange={setPageIndex}
      />
    </section>
  )
}
