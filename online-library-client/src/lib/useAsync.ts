import { useEffect, useRef, useState } from 'react'
import { errorMessage } from '@/lib/api'

interface Settled<T> {
  key: string
  data: T | null
  error: string | null
}

export interface AsyncState<T> {
  data: T | null
  loading: boolean
  error: string | null
}

export function useAsync<T>(load: ((signal: AbortSignal) => Promise<T>) | null, deps: unknown[]): AsyncState<T> {
  const key = JSON.stringify(deps)
  const enabled = load !== null
  const loadRef = useRef(load)
  const [settled, setSettled] = useState<Settled<T> | null>(null)

  useEffect(() => {
    loadRef.current = load
  })

  useEffect(() => {
    const run = loadRef.current
    if (run === null) {
      return
    }
    const controller = new AbortController()
    run(controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) {
          setSettled({ key, data, error: null })
        }
      },
      (error: unknown) => {
        if (!controller.signal.aborted) {
          setSettled({ key, data: null, error: errorMessage(error) })
        }
      },
    )
    return () => {
      controller.abort()
      setSettled(null)
    }
  }, [key, enabled])

  const current = settled !== null && settled.key === key ? settled : null
  return {
    data: current?.data ?? null,
    error: current?.error ?? null,
    loading: enabled && current === null,
  }
}
