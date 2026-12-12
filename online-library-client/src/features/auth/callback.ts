const CALLBACK_KEYS = ['code', 'state', 'error', 'error_description', 'session_state', 'iss']

function collect(url: URL): URLSearchParams {
  const params = new URLSearchParams(url.search)
  new URLSearchParams(url.hash.replace(/^#/, '')).forEach((value, key) => params.set(key, value))
  return params
}

export function hasCallbackParams(url: URL): boolean {
  const params = collect(url)
  return params.has('state') && (params.has('code') || params.has('error'))
}

export function stripCallbackParams(url: URL): string {
  const search = new URLSearchParams(url.search)
  CALLBACK_KEYS.forEach((key) => search.delete(key))
  const query = search.toString()
  return `${url.pathname}${query === '' ? '' : `?${query}`}`
}
