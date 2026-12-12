import type { Book } from '@/features/catalog/types'
import { request } from '@/lib/api'
import type { BookRequest } from './types'

export function getBook(id: number, signal?: AbortSignal) {
  return request<Book>(`/api/books/${id}`, { signal })
}

export function createBook(body: BookRequest) {
  return request<Book>('/api/books', { method: 'POST', body })
}

export function updateBook(id: number, body: BookRequest) {
  return request<Book>(`/api/books/${id}`, { method: 'PUT', body })
}
