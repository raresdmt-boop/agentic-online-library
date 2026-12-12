import { Button } from '@/components/ui/button'
import { CatalogSkeleton, EmptyBox, Pagination, ReadError } from '@/features/catalog/parts'
import type { PageResponse } from '@/features/catalog/types'
import { LoanCard } from '@/features/myLoans/LoanCard'
import type { Loan } from '@/features/myLoans/types'

interface AdminLoanListProps {
  loading: boolean
  error: string | null
  page: PageResponse<Loan> | null
  canReturn: boolean
  busy: boolean
  onRetry: () => void
  onReturn: (loan: Loan) => void
  onPageChange: (page: number) => void
}

export function AdminLoanList({
  loading,
  error,
  page,
  canReturn,
  busy,
  onRetry,
  onReturn,
  onPageChange,
}: AdminLoanListProps) {
  if (loading) {
    return <CatalogSkeleton testId="admin-loans-loading" />
  }
  if (error !== null) {
    return <ReadError message={error} testId="admin-loans-error" onRetry={onRetry} />
  }
  const loans = page?.content ?? []

  return (
    <div className="space-y-4">
      {loans.length === 0 && <EmptyBox testId="admin-loans-empty">Nu există împrumuturi de afișat.</EmptyBox>}
      {loans.length > 0 && (
        <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" data-testid="admin-loan-list">
          {loans.map((loan) => (
            <LoanCard key={loan.id} loan={loan} showMember>
              {canReturn && loan.status !== 'RETURNED' && (
                <Button
                  variant="outline"
                  size="sm"
                  className="mt-auto self-start"
                  disabled={busy}
                  onClick={() => onReturn(loan)}
                  data-testid="return-loan"
                >
                  Returnează
                </Button>
              )}
            </LoanCard>
          ))}
        </ul>
      )}
      {page !== null && (loans.length > 0 || page.page > 0) && (
        <Pagination page={page} onPageChange={onPageChange} />
      )}
    </div>
  )
}
