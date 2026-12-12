import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { ReadError } from '@/features/catalog/parts'
import type { Author } from '@/features/catalog/types'
import { toRequest } from './form'
import { FieldError } from './parts'
import type { BookFormValues, BookRequest, SaveFailure } from './types'

interface BookFormProps {
  initial: BookFormValues
  authors: Author[] | null
  authorsLoading: boolean
  authorsError: string | null
  busy: boolean
  failure: SaveFailure | null
  submitLabel: string
  onRetryAuthors: () => void
  onSubmit: (request: BookRequest) => void
}

type TextField = 'isbn' | 'title' | 'publishedYear' | 'totalCopies'

const TEXT_FIELDS: { field: TextField; label: string; type: 'text' | 'number'; testId: string }[] = [
  { field: 'isbn', label: 'ISBN (13 cifre)', type: 'text', testId: 'book-form-isbn' },
  { field: 'title', label: 'Titlu', type: 'text', testId: 'book-form-title' },
  { field: 'publishedYear', label: 'Anul apariției', type: 'number', testId: 'book-form-year' },
  { field: 'totalCopies', label: 'Număr de exemplare', type: 'number', testId: 'book-form-copies' },
]

export function BookForm({
  initial,
  authors,
  authorsLoading,
  authorsError,
  busy,
  failure,
  submitLabel,
  onRetryAuthors,
  onSubmit,
}: BookFormProps) {
  const [values, setValues] = useState<BookFormValues>(initial)
  const errors = failure?.fieldErrors ?? {}

  const change = (field: TextField, value: string) => {
    setValues((current) => ({ ...current, [field]: value }))
  }

  const toggleAuthor = (id: number, checked: boolean) => {
    setValues((current) => ({
      ...current,
      authorIds: checked ? [...current.authorIds, id] : current.authorIds.filter((other) => other !== id),
    }))
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    // Se trimit doar autorii bifați care mai există în listă: unul dispărut nu mai poate fi debifat.
    const listed = values.authorIds.filter((id) => authors?.some((author) => author.id === id))
    onSubmit(toRequest({ ...values, authorIds: listed }))
  }

  return (
    <form className="max-w-xl space-y-4" onSubmit={submit} data-testid="book-form">
      {TEXT_FIELDS.map(({ field, label, type, testId }) => (
        <div key={field} className="flex flex-col gap-1 text-sm">
          <label htmlFor={`book-${field}`}>{label}</label>
          <input
            id={`book-${field}`}
            type={type}
            step={type === 'number' ? 1 : undefined}
            value={values[field]}
            onChange={(event) => change(field, event.target.value)}
            className="h-9 w-full rounded-md border border-border bg-background px-3"
            aria-invalid={errors[field] !== undefined}
            aria-describedby={errors[field] === undefined ? undefined : `error-${field}`}
            data-testid={testId}
          />
          <FieldError field={field} message={errors[field]} />
        </div>
      ))}
      <fieldset
        className="space-y-1 text-sm"
        aria-describedby={errors.authorIds === undefined ? undefined : 'error-authorIds'}
        data-testid="book-form-authors"
      >
        <legend className="mb-1">Autori</legend>
        {authorsLoading && (
          <p role="status" className="text-muted-foreground" data-testid="book-form-authors-loading">
            Se încarcă lista de autori...
          </p>
        )}
        {authorsError !== null && (
          <ReadError
            message={`Autorii nu au putut fi încărcați: ${authorsError}`}
            testId="authors-error"
            onRetry={onRetryAuthors}
          />
        )}
        {authors?.length === 0 && (
          <p className="text-muted-foreground" data-testid="book-form-authors-empty">
            Nu există autori.
          </p>
        )}
        {authors !== null && authors.length > 0 && (
          <div className="max-h-56 space-y-1 overflow-y-auto rounded-md border border-border p-3">
            {authors.map((author) => (
              <label key={author.id} className="flex items-center gap-2">
                <input
                  type="checkbox"
                  checked={values.authorIds.includes(author.id)}
                  onChange={(event) => toggleAuthor(author.id, event.target.checked)}
                />
                {author.fullName}
              </label>
            ))}
          </div>
        )}
        <FieldError field="authorIds" message={errors.authorIds} />
      </fieldset>
      {failure && (
        <Alert variant="destructive" data-testid="book-save-error">
          <p className="font-medium">{failure.title}</p>
          <p>{failure.message}</p>
          {failure.details.length > 0 && (
            <ul className="mt-1 list-disc pl-5">
              {failure.details.map((detail) => (
                <li key={detail}>{detail}</li>
              ))}
            </ul>
          )}
        </Alert>
      )}
      <div className="flex items-center gap-2">
        {/* Fără lista de autori, cererea ar pleca fără autorii cărții. */}
        <Button type="submit" disabled={busy || authors === null} data-testid="book-save">
          {submitLabel}
        </Button>
        <Button variant="outline" asChild>
          <Link to="/">Renunță</Link>
        </Button>
      </div>
    </form>
  )
}
