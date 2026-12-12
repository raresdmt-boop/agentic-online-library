import { request } from '@/lib/api'
import type { Author, Book, PageResponse } from './types'

export interface BookSearch {
  search: string
  authorId: number | null
  page: number
}

export function getBooks({ search, authorId, page }: BookSearch, signal?: AbortSignal) {
  const params = new URLSearchParams()
  const text = search.trim()
  if (text !== '') {
    params.set('search', text)
  }
  if (authorId !== null) {
    params.set('authorId', String(authorId))
  }
  params.set('page', String(page))
  return request<PageResponse<Book>>(`/api/books?${params.toString()}`, { signal })
}

export function getAuthors(signal?: AbortSignal) {
  return request<Author[]>('/api/authors', { signal })
}
