import type { PageResponse } from '@/features/catalog/types'
import type { Loan, LoanStatus } from '@/features/myLoans/types'
import { request } from '@/lib/api'

export interface LoanSearch {
  status: LoanStatus | null
  page: number
}

export function getAllLoans({ status, page }: LoanSearch, signal?: AbortSignal) {
  const params = new URLSearchParams()
  if (status !== null) {
    params.set('status', status)
  }
  params.set('page', String(page))
  return request<PageResponse<Loan>>(`/api/admin/loans?${params.toString()}`, { signal })
}

export function returnLoan(id: number) {
  return request<Loan>(`/api/admin/loans/${id}/return`, { method: 'PATCH' })
}
