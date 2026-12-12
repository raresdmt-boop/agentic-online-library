import { isApiError } from '@/lib/api'
import type { LoanFailure, LoanStatus } from './types'

export const STATUS_LABELS: Record<LoanStatus, string> = {
  ACTIVE: 'Activ',
  OVERDUE: 'Întârziat',
  RETURNED: 'Returnat',
}

const FINE_FORMAT = new Intl.NumberFormat('ro-RO', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

/** Fără `Date`: ziua vine de la server și nu trebuie mutată de fusul orar. */
export function formatDay(day: string) {
  return day.split('-').reverse().join('.')
}

export function formatFine(fine: number) {
  return `${FINE_FORMAT.format(fine)} lei`
}

const FAILURE_TITLES: Record<number, string> = {
  400: 'Date invalide',
  403: 'Acces interzis',
  404: 'Nu a fost găsit',
  409: 'Conflict',
}

export function describeLoanFailure(error: unknown): LoanFailure {
  if (!isApiError(error)) {
    return { title: 'Eroare', message: 'A apărut o eroare neașteptată.', details: [] }
  }
  return {
    title: FAILURE_TITLES[error.status] ?? 'Eroare',
    message: error.detail,
    details: Object.entries(error.errors).map(([field, message]) => `${field}: ${message}`),
  }
}
