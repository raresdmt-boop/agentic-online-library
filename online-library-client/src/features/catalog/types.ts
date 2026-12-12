export interface Author {
  id: number
  fullName: string
}

export interface Book {
  id: number
  isbn: string
  title: string
  publishedYear: number
  totalCopies: number
  availableCopies: number
  createdAt: string
  authors: Author[]
}

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}
