export function FormSkeleton() {
  return (
    <div className="max-w-xl space-y-4" data-testid="book-form-loading" aria-busy="true">
      {Array.from({ length: 5 }, (_, index) => (
        <div key={index} className="h-10 animate-pulse rounded-md border border-border bg-muted" />
      ))}
    </div>
  )
}

export function FieldError({ field, message }: { field: string; message: string | undefined }) {
  if (message === undefined) {
    return null
  }
  return (
    <p id={`error-${field}`} role="alert" className="text-sm text-destructive" data-testid={`error-${field}`}>
      {message}
    </p>
  )
}
