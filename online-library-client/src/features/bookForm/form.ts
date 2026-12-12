import type { Book } from '@/features/catalog/types'
import type { BookFormField, BookFormValues, BookRequest, SaveFailure } from './types'

export const EMPTY_VALUES: BookFormValues = {
  isbn: '',
  title: '',
  publishedYear: '',
  totalCopies: '',
  authorIds: [],
}

export function valuesFromBook(book: Book): BookFormValues {
  return {
    isbn: book.isbn,
    title: book.title,
    publishedYear: String(book.publishedYear),
    totalCopies: String(book.totalCopies),
    authorIds: book.authors.map((author) => author.id),
  }
}

function toNumber(text: string) {
  return text === '' ? null : Number(text)
}

export function toRequest(values: BookFormValues): BookRequest {
  return {
    isbn: values.isbn,
    title: values.title,
    publishedYear: toNumber(values.publishedYear),
    totalCopies: toNumber(values.totalCopies),
    authorIds: values.authorIds,
  }
}

const FIELDS: BookFormField[] = ['isbn', 'title', 'publishedYear', 'totalCopies', 'authorIds']

const FAILURE_TITLES: Record<number, string> = {
  400: 'Date invalide',
  403: 'Acces interzis',
  404: 'Nu a fost găsit',
  409: 'Conflict',
}

export function describeFailure(status: number, detail: string, errors: Record<string, string>): SaveFailure {
  const fieldErrors: SaveFailure['fieldErrors'] = {}
  const details: string[] = []
  for (const [key, message] of Object.entries(errors)) {
    // Un element de listă vine ca `authorIds[0]`: se arată la câmpul listei.
    const field = FIELDS.find((name) => key === name || key.startsWith(`${name}[`))
    if (field === undefined) {
      details.push(`${key}: ${message}`)
    } else {
      fieldErrors[field] = message
    }
  }
  return { title: FAILURE_TITLES[status] ?? 'Eroare', message: detail, fieldErrors, details }
}
