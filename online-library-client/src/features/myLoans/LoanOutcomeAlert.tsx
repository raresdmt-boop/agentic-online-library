import { Alert } from '@/components/ui/alert'
import type { LoanOutcome } from './types'

export function LoanOutcomeAlert({ outcome, testId }: { outcome: LoanOutcome; testId: string }) {
  if (outcome.ok) {
    return (
      <Alert role="status" data-testid={`${testId}-success`}>
        {outcome.message}
      </Alert>
    )
  }
  const { title, message, details } = outcome.failure

  return (
    <Alert variant="destructive" data-testid={`${testId}-error`}>
      <p className="font-medium">{title}</p>
      <p>{message}</p>
      {details.length > 0 && (
        <ul className="mt-1 list-disc pl-5">
          {details.map((detail) => (
            <li key={detail}>{detail}</li>
          ))}
        </ul>
      )}
    </Alert>
  )
}
