import { useState } from 'react'
import { useLocation } from 'react-router-dom'
import { guardRead } from '@/features/auth/guardRead'
import { useAuth } from '@/features/auth/useAuth'
import { describeLoanFailure, formatFine, STATUS_LABELS } from '@/features/myLoans/format'
import { LoanOutcomeAlert } from '@/features/myLoans/LoanOutcomeAlert'
import type { Loan, LoanOutcome, LoanStatus } from '@/features/myLoans/types'
import { isApiError } from '@/lib/api'
import { useAsync } from '@/lib/useAsync'
import { AdminLoanList } from './AdminLoanList'
import { getAllLoans, returnLoan } from './api'

export function AdminLoansPage() {
  const { user, login } = useAuth()
  // Reținută la randare: după pierderea sesiunii, garda mută adresa în catalog.
  const { pathname } = useLocation()
  const [status, setStatus] = useState<LoanStatus | null>(null)
  const [pageIndex, setPageIndex] = useState(0)
  const [reloadKey, setReloadKey] = useState(0)
  const [busy, setBusy] = useState(false)
  // Stă în afara listei: rezultatul returului rămâne și când filtrul scoate împrumutul din ea.
  const [outcome, setOutcome] = useState<LoanOutcome | null>(null)

  const loans = useAsync(
    (signal) => guardRead(() => getAllLoans({ status, page: pageIndex }, signal), () => login(pathname)),
    [status, pageIndex, reloadKey],
  )

  // Lista s-a scurtat între timp: pagina cerută nu mai există, se cere ultima validă.
  const loaded = loans.data
  if (loaded !== null && loaded.page > 0 && loaded.page >= loaded.totalPages) {
    setPageIndex(Math.max(loaded.totalPages - 1, 0))
  }

  const reload = () => setReloadKey((key) => key + 1)

  const chooseStatus = (value: string) => {
    setStatus(value === '' ? null : (value as LoanStatus))
    setPageIndex(0)
  }

  const registerReturn = async (loan: Loan) => {
    setBusy(true)
    setOutcome(null)
    try {
      const returned = await returnLoan(loan.id)
      setOutcome({
        ok: true,
        message:
          `Returul cărții „${returned.bookTitle}” (${returned.memberName}) a fost înregistrat. ` +
          `Stare: ${STATUS_LABELS[returned.status]} (${returned.status}). ` +
          `Penalizare: ${formatFine(returned.fine)}.`,
      })
    } catch (error) {
      if (isApiError(error) && error.status === 401) {
        await login(pathname)
      } else {
        setOutcome({ ok: false, failure: describeLoanFailure(error) })
      }
    } finally {
      setBusy(false)
      reload()
    }
  }

  return (
    <section className="space-y-4">
      <h1 className="text-2xl font-bold tracking-tight">Toate împrumuturile</h1>
      <label className="flex w-fit flex-col gap-1 text-sm">
        Stare
        <select
          value={status ?? ''}
          onChange={(event) => chooseStatus(event.target.value)}
          className="h-9 max-w-full rounded-md border border-border bg-background px-3"
          data-testid="status-filter"
        >
          <option value="">Toate stările</option>
          {Object.entries(STATUS_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </label>
      {outcome !== null && <LoanOutcomeAlert outcome={outcome} testId="return" />}
      <AdminLoanList
        loading={loans.loading}
        error={loans.error}
        page={loans.data}
        canReturn={user?.authorities.includes('LOAN_MANAGE') ?? false}
        busy={busy}
        onRetry={reload}
        onReturn={registerReturn}
        onPageChange={setPageIndex}
      />
    </section>
  )
}
