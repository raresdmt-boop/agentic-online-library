import { request } from '@/lib/api'
import type { Loan } from './types'

export function getMyLoans(signal?: AbortSignal) {
  return request<Loan[]>('/api/loans', { signal })
}

export function borrowBook(bookId: number) {
  return request<Loan>('/api/loans', { method: 'POST', body: { bookId } })
}

export function renewLoan(id: number) {
  return request<Loan>(`/api/loans/${id}/renew`, { method: 'PATCH' })
}
