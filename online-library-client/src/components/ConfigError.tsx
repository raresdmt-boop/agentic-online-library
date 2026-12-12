export function ConfigError({ message }: { message: string }) {
  return (
    <div role="alert" data-testid="config-error" className="mx-auto max-w-xl p-8">
      <h1 className="text-xl font-semibold text-destructive">Aplicația nu a putut porni</h1>
      <p className="mt-2 text-sm">{message}</p>
    </div>
  )
}
