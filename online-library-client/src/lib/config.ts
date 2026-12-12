export interface AppConfig {
  apiUrl: string
  aiUrl: string
  keycloakUrl: string
  realm: string
  clientId: string
}

const KEYS: (keyof AppConfig)[] = ['apiUrl', 'aiUrl', 'keycloakUrl', 'realm', 'clientId']

let current: AppConfig | null = null

function isAppConfig(value: unknown): value is AppConfig {
  if (typeof value !== 'object' || value === null) {
    return false
  }
  const record = value as Record<string, unknown>
  return KEYS.every((key) => typeof record[key] === 'string' && record[key] !== '')
}

export async function loadConfig(): Promise<AppConfig> {
  const response = await fetch('/config.json', { cache: 'no-store' })
  if (!response.ok) {
    throw new Error(`Nu am putut încărca config.json (${response.status}).`)
  }
  const body: unknown = await response.json().catch(() => null)
  if (!isAppConfig(body)) {
    throw new Error(`config.json este invalid: trebuie să conțină ${KEYS.join(', ')}.`)
  }
  current = body
  return body
}

export function getConfig(): AppConfig {
  if (current === null) {
    throw new Error('Configurarea nu a fost încărcată.')
  }
  return current
}
