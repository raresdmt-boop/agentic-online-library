import { Button } from '@/components/ui/button'
import { CatalogSkeleton, EmptyBox, ReadError } from '@/features/catalog/parts'
import { cn } from '@/lib/utils'
import { formatDay, formatFine } from './format'
import type { Loan, LoanStatus } from './types'

const STATUS_LABELS: Record<LoanStatus, string> = {
  ACTIVE: 'Activ',
  OVERDUE: 'Întârziat',
  RETURNED: 'Returnat',
}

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
      {loans.map((loan) => {
        const overdue = loan.status === 'OVERDUE'
        return (
          <li
            key={loan.id}
            className={cn(
              'flex flex-col gap-2 rounded-lg border border-border p-4 text-sm',
              overdue && 'border-2 border-destructive bg-red-50',
            )}
            data-testid="loan-card"
            data-status={loan.status}
          >
            <div className="flex flex-wrap items-start justify-between gap-2">
              <h2 className="text-base font-semibold">{loan.bookTitle}</h2>
              <span
                className={cn(
                  'rounded-md bg-muted px-2 py-0.5 text-xs font-medium',
                  overdue && 'bg-destructive text-white',
                )}
                data-testid="loan-status"
              >
                {STATUS_LABELS[loan.status]}
              </span>
            </div>
            <p>Împrumutată la {formatDay(loan.borrowedAt)}</p>
            <p className="font-medium" data-testid="loan-due-date">
              Termen: {formatDay(loan.dueDate)}
            </p>
            {loan.returnedAt !== null && (
              <p data-testid="loan-returned-at">Returnată la {formatDay(loan.returnedAt)}</p>
            )}
            {loan.renewed && (
              <p className="text-muted-foreground" data-testid="loan-renewed">
                Prelungit
              </p>
            )}
            {loan.daysLate > 0 && (
              <p className="font-medium text-destructive" data-testid="loan-days-late">
                Zile de întârziere: {loan.daysLate}
              </p>
            )}
            <p className={cn(loan.fine > 0 && 'font-medium text-destructive')} data-testid="loan-fine">
              Penalizare: {formatFine(loan.fine)}
            </p>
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
          </li>
        )
      })}
    </ul>
  )
}
