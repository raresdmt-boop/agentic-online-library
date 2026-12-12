import { authClient } from '@/features/auth/authClient'
import { getConfig } from '@/lib/config'

export interface ApiError extends Error {
  status: number
  detail: string
  errors: Record<string, string>
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof Error && 'status' in error && 'detail' in error
}

export function errorMessage(error: unknown) {
  return isApiError(error) ? error.detail : 'A apărut o eroare neașteptată.'
}

interface RequestOptions {
  method?: string
  body?: unknown
  baseUrl?: 'api' | 'ai'
  signal?: AbortSignal
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, baseUrl = 'api', signal } = options
  const config = getConfig()
  const base = baseUrl === 'ai' ? config.aiUrl : config.apiUrl
  const headers: Record<string, string> = {}
  const token = await authClient.getToken()
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }

  let response: Response
  try {
    response = await fetch(`${base}${path}`, {
      method,
      headers,
      signal,
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch (error) {
    if (signal?.aborted) {
      throw error
    }
    throw Object.assign(new Error('Serverul nu răspunde.'), {
      status: 0,
      detail: 'Serverul nu răspunde.',
      errors: {},
    })
  }

  if (!response.ok) {
    const problem = await response.json().catch(() => ({}))
    const detail = problem.detail ?? `Eroare ${response.status}`
    throw Object.assign(new Error(detail), {
      status: response.status,
      detail,
      errors: problem.errors ?? {},
    })
  }

  if (response.status === 204) {
    return undefined as T
  }
  return response.json()
}
