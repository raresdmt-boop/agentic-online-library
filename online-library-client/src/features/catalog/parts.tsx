import { Button } from '@/components/ui/button'
import type { PageResponse } from './types'

interface PaginationProps {
  page: PageResponse<unknown>
  onPageChange: (page: number) => void
}

export function Pagination({ page, onPageChange }: PaginationProps) {
  return (
    <nav className="flex items-center justify-between gap-2" aria-label="Paginare">
      <Button variant="outline" size="sm" disabled={page.page <= 0} onClick={() => onPageChange(page.page - 1)}>
        Înapoi
      </Button>
      <span className="text-center text-sm text-muted-foreground" data-testid="page-info">
        Pagina {page.page + 1} din {page.totalPages} · Total: {page.totalElements}
      </span>
      <Button
        variant="outline"
        size="sm"
        disabled={page.page + 1 >= page.totalPages}
        onClick={() => onPageChange(page.page + 1)}
      >
        Înainte
      </Button>
    </nav>
  )
}

export function CatalogSkeleton({ testId = 'catalog-loading' }: { testId?: string }) {
  return (
    <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" data-testid={testId} aria-busy="true">
      {Array.from({ length: 6 }, (_, index) => (
        <li key={index} className="h-36 animate-pulse rounded-lg border border-border bg-muted" />
      ))}
    </ul>
  )
}

interface ReadErrorProps {
  message: string
  testId: string
  onRetry: () => void
}

export function ReadError({ message, testId, onRetry }: ReadErrorProps) {
  return (
    <div className="flex flex-wrap items-center gap-3" data-testid={testId}>
      <p role="alert" className="text-sm text-destructive">
        {message}
      </p>
      <Button variant="outline" size="sm" onClick={onRetry}>
        Încearcă din nou
      </Button>
    </div>
  )
}

export function EmptyBox({ children, testId = 'catalog-empty' }: { children: string; testId?: string }) {
  return (
    <div
      className="rounded-lg border border-dashed border-border p-10 text-center text-sm text-muted-foreground"
      data-testid={testId}
    >
      {children}
    </div>
  )
}
