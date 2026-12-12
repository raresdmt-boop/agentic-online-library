import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'
import { formatDay, formatFine, STATUS_LABELS } from './format'
import type { Loan } from './types'

interface LoanCardProps {
  loan: Loan
  /** Numele și emailul membrului: utile doar când lista are împrumuturile tuturor. */
  showMember?: boolean
  /** Acțiunea cardului, dacă există. */
  children?: ReactNode
}

export function LoanCard({ loan, showMember = false, children }: LoanCardProps) {
  const overdue = loan.status === 'OVERDUE'

  return (
    <li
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
          className={cn('rounded-md bg-muted px-2 py-0.5 text-xs font-medium', overdue && 'bg-destructive text-white')}
          data-testid="loan-status"
        >
          {STATUS_LABELS[loan.status]}
        </span>
      </div>
      {showMember && (
        <p className="break-words text-muted-foreground" data-testid="loan-member">
          {loan.memberName} · {loan.memberEmail}
        </p>
      )}
      <p>Împrumutată la {formatDay(loan.borrowedAt)}</p>
      <p className="font-medium" data-testid="loan-due-date">
        Termen: {formatDay(loan.dueDate)}
      </p>
      {loan.returnedAt !== null && <p data-testid="loan-returned-at">Returnată la {formatDay(loan.returnedAt)}</p>}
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
      {children}
    </li>
  )
}
