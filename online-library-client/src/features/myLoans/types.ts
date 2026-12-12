export type LoanStatus = 'ACTIVE' | 'OVERDUE' | 'RETURNED'

/** LoanResponse din contract. Datele sunt zile, fără oră: `2026-12-01`. */
export interface Loan {
  id: number
  status: LoanStatus
  borrowedAt: string
  dueDate: string
  returnedAt: string | null
  renewed: boolean
  daysLate: number
  fine: number
  memberEmail: string
  memberName: string
  bookId: number
  bookTitle: string
}

export interface LoanFailure {
  title: string
  message: string
  details: string[]
}

export type LoanOutcome = { ok: true; message: string } | { ok: false; failure: LoanFailure }
