import { afterEach, describe, expect, it, vi } from 'vitest'
import { getConfig, loadConfig } from './config'

const valid = {
  apiUrl: 'http://localhost:8070',
  aiUrl: 'http://localhost:8085',
  keycloakUrl: 'http://localhost:8170',
  realm: 'online-library',
  clientId: 'online-library-client',
}

function stubFetch(response: Response) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => response),
  )
}

describe('loadConfig', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('citește config.json și îl pune la dispoziție', async () => {
    // Arrange
    stubFetch(new Response(JSON.stringify(valid)))

    // Act
    const config = await loadConfig()

    // Assert
    expect(config).toEqual(valid)
    expect(getConfig()).toEqual(valid)
  })

  it('dă mesaj clar când fișierul lipsește', async () => {
    // Arrange
    stubFetch(new Response('', { status: 404 }))

    // Act + Assert
    await expect(loadConfig()).rejects.toThrow('Nu am putut încărca config.json (404).')
  })

  it('dă mesaj clar când o cheie lipsește', async () => {
    // Arrange
    stubFetch(new Response(JSON.stringify({ ...valid, realm: undefined })))

    // Act + Assert
    await expect(loadConfig()).rejects.toThrow('config.json este invalid')
  })

  it('respinge o cheie goală', async () => {
    // Arrange
    stubFetch(new Response(JSON.stringify({ ...valid, apiUrl: '' })))

    // Act + Assert
    await expect(loadConfig()).rejects.toThrow('config.json este invalid')
  })

  it('dă mesaj clar când răspunsul nu e JSON', async () => {
    // Arrange
    stubFetch(new Response('<html></html>'))

    // Act + Assert
    await expect(loadConfig()).rejects.toThrow('config.json este invalid')
  })
})
