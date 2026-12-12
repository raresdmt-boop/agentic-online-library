import { Button } from '@/components/ui/button'
import { CatalogSkeleton, EmptyBox, ReadError } from '@/features/catalog/parts'
import { LoanCard } from './LoanCard'
import type { Loan } from './types'

interface LoanListProps {
  loading: boolean
  error: string | null
  loans: Loan[] | null
  canRenew: boolean
  busy: boolean
  onRetry: () => void
  onRenew: (loan: Loan) => void
}

export function LoanList({ loading, error, loans, canRenew, busy, onRetry, onRenew }: LoanListProps) {
  if (loading) {
    return <CatalogSkeleton testId="loans-loading" />
  }
  if (error !== null) {
    return <ReadError message={error} testId="loans-error" onRetry={onRetry} />
  }
  if (loans === null || loans.length === 0) {
    return <EmptyBox testId="loans-empty">Nu ai niciun împrumut.</EmptyBox>
  }

  return (
    <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" data-testid="loan-list">
      {loans.map((loan) => (
        <LoanCard key={loan.id} loan={loan}>
          {/* Și după prelungire butonul rămâne: a doua o refuză serverul (409), cu mesajul lui. */}
          {canRenew && loan.status === 'ACTIVE' && (
            <Button
              variant="outline"
              size="sm"
              className="mt-auto self-start"
              disabled={busy}
              onClick={() => onRenew(loan)}
              data-testid="renew-loan"
            >
              Prelungește
            </Button>
          )}
        </LoanCard>
      ))}
    </ul>
  )
}
