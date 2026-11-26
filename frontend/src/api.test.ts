import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError, setAccessToken } from './api'

function jsonResponse<T>(data: T, status = 200) {
  return new Response(JSON.stringify({ success: status < 400, data, timestamp: '2025-01-01T00:00:00Z' }), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('StockLock API client', () => {
  afterEach(() => {
    setAccessToken(null)
    vi.unstubAllGlobals()
  })

  it('sends paging parameters and unwraps the backend response envelope', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({ content: [], page: 2, size: 5, totalElements: 0, totalPages: 0, last: true }))
    vi.stubGlobal('fetch', fetchMock)

    const result = await api.products(2, 5)

    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringMatching(/\/products\?page=2&size=5$/),
      expect.objectContaining({ headers: expect.any(Headers) }),
    )
    expect(result).toMatchObject({ content: [], page: 2, size: 5 })
  })

  it('sends bearer auth and a stable caller-supplied idempotency key', async () => {
    setAccessToken('access-token')
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({ id: 'reservation-1' }))
    vi.stubGlobal('fetch', fetchMock)

    await api.createReservation(7, 3, 'retry-key')

    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    const headers = new Headers(init.headers)
    expect(headers.get('Authorization')).toBe('Bearer access-token')
    expect(headers.get('Idempotency-Key')).toBe('retry-key')
    expect(JSON.parse(String(init.body))).toEqual({ productId: 7, quantity: 3 })
  })

  it('updates products through the admin PUT endpoint using the backend DTO shape', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({ id: 7, name: 'Updated product' }))
    vi.stubGlobal('fetch', fetchMock)

    await api.updateProduct(7, { name: 'Updated product', price: 12.5, active: true })

    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toMatch(/\/products\/7$/)
    expect(init.method).toBe('PUT')
    expect(JSON.parse(String(init.body))).toEqual({ name: 'Updated product', price: 12.5, active: true })
  })

  it('preserves backend validation details in typed errors', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({
        success: false,
        message: 'Validation failed',
        data: { email: 'must be valid' },
        timestamp: '2025-01-01T00:00:00Z',
      }), { status: 400 }),
    )
    vi.stubGlobal('fetch', fetchMock)

    await expect(api.login('bad', 'password')).rejects.toMatchObject({
      name: 'ApiError',
      status: 400,
      message: 'Validation failed',
      details: { email: 'must be valid' },
    } satisfies Partial<ApiError>)
  })

  it('clears the token and dispatches a session-expired event on 401', async () => {
    setAccessToken('expired-token')
    const dispatchEvent = vi.fn()
    vi.stubGlobal('window', { dispatchEvent })
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(jsonResponse({}, 401))
      .mockResolvedValueOnce(jsonResponse({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0, last: true }))
    vi.stubGlobal('fetch', fetchMock)

    await expect(api.reservations()).rejects.toMatchObject({ status: 401 })
    expect(dispatchEvent).toHaveBeenCalledWith(expect.any(Event))
    expect(dispatchEvent.mock.calls[0][0].type).toBe('stocklock:unauthorized')

    await api.products()
    const [, nextRequest] = fetchMock.mock.calls[1] as [string, RequestInit]
    expect(new Headers(nextRequest.headers).has('Authorization')).toBe(false)
  })
})
