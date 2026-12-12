/** BookRequest din contract. `null` pentru un număr necompletat: serverul răspunde cu eroarea lui pe câmp. */
export interface BookRequest {
  isbn: string
  title: string
  publishedYear: number | null
  totalCopies: number | null
  authorIds: number[]
}

export interface BookFormValues {
  isbn: string
  title: string
  publishedYear: string
  totalCopies: string
  authorIds: number[]
}

export type BookFormField = keyof BookFormValues

export interface SaveFailure {
  title: string
  message: string
  fieldErrors: Partial<Record<BookFormField, string>>
  /** Erorile din `errors` care nu țin de un câmp al formularului. */
  details: string[]
}
