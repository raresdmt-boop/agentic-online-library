import { Link } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { CatalogSkeleton, EmptyBox, Pagination, ReadError } from './parts'
import type { Book, PageResponse } from './types'

interface BookListProps {
  loading: boolean
  error: string | null
  page: PageResponse<Book> | null
  canEdit: boolean
  canBorrow: boolean
  busy: boolean
  onBorrow: (book: Book) => void
  onRetry: () => void
  onPageChange: (page: number) => void
}

export function BookList({
  loading,
  error,
  page,
  canEdit,
  canBorrow,
  busy,
  onBorrow,
  onRetry,
  onPageChange,
}: BookListProps) {
  if (loading) {
    return <CatalogSkeleton />
  }
  if (error !== null) {
    return <ReadError message={error} testId="catalog-error" onRetry={onRetry} />
  }
  const books = page?.content ?? []

  return (
    <div className="space-y-4">
      {books.length === 0 && <EmptyBox>Nu există cărți pentru criteriile alese.</EmptyBox>}
      {books.length > 0 && (
        <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" data-testid="book-list">
          {books.map((book) => (
            <li
              key={book.id}
              className="flex flex-col gap-2 rounded-lg border border-border p-4"
              data-testid="book-card"
            >
              <h2 className="text-base font-semibold">{book.title}</h2>
              <p className="text-sm text-muted-foreground" data-testid="book-authors">
                {book.authors.map((author) => author.fullName).join(', ')}
              </p>
              <div className="mt-auto flex flex-wrap items-center justify-between gap-2 pt-2 text-sm">
                <span>Anul {book.publishedYear}</span>
                <span data-testid="available-copies">
                  Exemplare disponibile: {book.availableCopies} din {book.totalCopies}
                </span>
              </div>
              {/* Și fără exemplare libere butonul rămâne: refuzul (409) e al serverului. */}
              {canBorrow && (
                <Button
                  size="sm"
                  className="self-start"
                  disabled={busy}
                  onClick={() => onBorrow(book)}
                  data-testid="borrow-book"
                >
                  Împrumută
                </Button>
              )}
              {canEdit && (
                <Button variant="outline" size="sm" className="self-start" asChild>
                  <Link to={`/books/${book.id}/edit`} data-testid="edit-book">
                    Editează
                  </Link>
                </Button>
              )}
            </li>
          ))}
        </ul>
      )}
      {page !== null && (books.length > 0 || page.page > 0) && (
        <Pagination page={page} onPageChange={onPageChange} />
      )}
    </div>
  )
}
