import { isApiError } from '@/lib/api'
import { authClient } from './authClient'

/** O citire cu 401 sau cu sesiunea pierdută cheamă `onUnauthorized`; eroarea merge mai departe. */
export async function guardRead<T>(read: () => Promise<T>, onUnauthorized: () => Promise<void>): Promise<T> {
  // Sesiunea pierdută scoate pagina și anulează cererea înainte să vină 401.
  let sessionLost = false
  const unsubscribe = authClient.onSessionLost(() => {
    sessionLost = true
  })
  try {
    return await read()
  } catch (error) {
    if (sessionLost || (isApiError(error) && error.status === 401)) {
      await onUnauthorized()
    }
    throw error
  } finally {
    unsubscribe()
  }
}
