import { describe, expect, it } from 'vitest'
import { hasCallbackParams, stripCallbackParams } from './callback'

describe('hasCallbackParams', () => {
  it('recunoaște întoarcerea de la Keycloak cu cod în fragment', () => {
    // Arrange
    const url = new URL('http://localhost:5177/books#state=s1&session_state=x&code=c1')

    // Act + Assert
    expect(hasCallbackParams(url)).toBe(true)
  })

  it('recunoaște întoarcerea cu eroare în query', () => {
    // Arrange
    const url = new URL('http://localhost:5177/books?state=s1&error=access_denied')

    // Act + Assert
    expect(hasCallbackParams(url)).toBe(true)
  })

  it('ignoră o adresă obișnuită sau fără state', () => {
    // Arrange
    const plain = new URL('http://localhost:5177/books?page=2')
    const noState = new URL('http://localhost:5177/books#code=c1')

    // Act + Assert
    expect(hasCallbackParams(plain)).toBe(false)
    expect(hasCallbackParams(noState)).toBe(false)
  })
})

describe('stripCallbackParams', () => {
  it('scoate fragmentul și parametrii OAuth, păstrând restul query-ului', () => {
    // Arrange
    const url = new URL('http://localhost:5177/books?page=2&state=s1&code=c1#state=s1&code=c1')

    // Act
    const result = stripCallbackParams(url)

    // Assert
    expect(result).toBe('/books?page=2')
  })
})
