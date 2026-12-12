import { useState } from 'react'
import { useLocation } from 'react-router-dom'
import { authClient } from '@/features/auth/authClient'
import { useAuth } from '@/features/auth/useAuth'
import { isApiError } from '@/lib/api'
import { useAsync } from '@/lib/useAsync'
import { getMyLoans, renewLoan } from './api'
import { describeLoanFailure, formatDay } from './format'
import { LoanList } from './LoanList'
import { LoanOutcomeAlert } from './LoanOutcomeAlert'
import type { Loan, LoanOutcome } from './types'

export function MyLoansPage() {
  const { user, login } = useAuth()
  // Reținută la randare: după pierderea sesiunii, garda mută adresa în catalog.
  const { pathname } = useLocation()
  const [reloadKey, setReloadKey] = useState(0)
  const [busy, setBusy] = useState(false)
  const [outcome, setOutcome] = useState<LoanOutcome | null>(null)

  // Un 401 duce la autentificare, apoi înapoi pe același ecran.
  const loans = useAsync(
    async (signal) => {
      // Sesiunea pierdută scoate pagina și anulează cererea înainte să vină 401.
      let sessionLost = false
      const unsubscribe = authClient.onSessionLost(() => {
        sessionLost = true
      })
      try {
        return await getMyLoans(signal)
      } catch (error) {
        if (sessionLost || (isApiError(error) && error.status === 401)) {
          await login(pathname)
        }
        throw error
      } finally {
        unsubscribe()
      }
    },
    [reloadKey],
  )

  const reload = () => setReloadKey((key) => key + 1)

  const renew = async (loan: Loan) => {
    setBusy(true)
    setOutcome(null)
    try {
      const renewed = await renewLoan(loan.id)
      setOutcome({
        ok: true,
        message: `Împrumutul cărții „${renewed.bookTitle}” a fost prelungit până la ${formatDay(renewed.dueDate)}.`,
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
      <h1 className="text-2xl font-bold tracking-tight">Împrumuturile mele</h1>
      {outcome !== null && <LoanOutcomeAlert outcome={outcome} testId="renew" />}
      <LoanList
        loading={loans.loading}
        error={loans.error}
        loans={loans.data}
        canRenew={user?.authorities.includes('LOAN_CREATE') ?? false}
        busy={busy}
        onRetry={reload}
        onRenew={renew}
      />
    </section>
  )
}
