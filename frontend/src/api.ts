import type {
  ApiResponse,
  AuthResponse,
  CreateProductRequest,
  Inventory,
  Page,
  Product,
  Reservation,
  UpdateProductRequest,
} from './types'

export const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080/api/v1'
).replace(/\/+$/, '')

let accessToken: string | null = null

export function setAccessToken(token: string | null) {
  accessToken = token
}

export class ApiError extends Error {
  readonly status: number
  readonly details?: Record<string, string>

  constructor(
    message: string,
    status: number,
    details?: Record<string, string>,
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.details = details
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (init.body) headers.set('Content-Type', 'application/json')
  if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`)

  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, { ...init, headers })
  } catch {
    throw new ApiError('Could not reach StockLock. Check that the backend is running.', 0)
  }

  const payload = (await response.json().catch(() => null)) as ApiResponse<T> | null
  if (!response.ok || payload?.success === false) {
    const data = payload?.data
    const details =
      data && typeof data === 'object' && !Array.isArray(data)
        ? Object.fromEntries(
            Object.entries(data).filter((entry): entry is [string, string] => typeof entry[1] === 'string'),
          )
        : undefined
    const message = payload?.message || defaultErrorMessage(response.status)
    if (response.status === 401) {
      accessToken = null
      window.dispatchEvent(new Event('stocklock:unauthorized'))
    }
    throw new ApiError(message, response.status, details)
  }

  if (!payload || !('data' in payload)) {
    throw new ApiError('The server returned an unexpected response.', response.status)
  }
  return payload.data as T
}

function defaultErrorMessage(status: number) {
  if (status === 401) return 'Your session has expired. Please sign in again.'
  if (status === 403) return 'You do not have permission to do that.'
  if (status === 404) return 'This item could not be found.'
  if (status === 409) return 'This request conflicts with the current stock or reservation state.'
  if (status === 400) return 'Please check the information and try again.'
  return 'Something went wrong. Please try again.'
}

export const api = {
  login: (username: string, password: string) =>
    request<AuthResponse>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    }),

  register: (username: string, email: string, password: string) =>
    request<AuthResponse>('/auth/register', {
      method: 'POST',
      body: JSON.stringify({ username, email, password }),
    }),

  products: (page = 0, size = 20) =>
    request<Page<Product>>(`/products?page=${page}&size=${size}`),

  product: (id: number) => request<Product>(`/products/${id}`),

  inventory: (productId: number) =>
    request<Inventory>(`/products/${productId}/inventory`),

  reservations: (page = 0, size = 10) =>
    request<Page<Reservation>>(`/reservations?page=${page}&size=${size}`),

  createReservation: (productId: number, quantity: number, idempotencyKey: string) =>
    request<Reservation>('/reservations', {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey },
      body: JSON.stringify({ productId, quantity }),
    }),

  confirmReservation: (id: string) =>
    request<Reservation>(`/reservations/${id}/confirm`, { method: 'POST' }),

  cancelReservation: (id: string) =>
    request<Reservation>(`/reservations/${id}/cancel`, { method: 'POST' }),

  createProduct: (body: CreateProductRequest) =>
    request<Product>('/products', { method: 'POST', body: JSON.stringify(body) }),

  updateProduct: (id: number, body: UpdateProductRequest) =>
    request<Product>(`/products/${id}`, { method: 'PUT', body: JSON.stringify(body) }),

  adjustInventory: (productId: number, totalQuantity: number) =>
    request<Inventory>(`/products/${productId}/inventory`, {
      method: 'PUT',
      body: JSON.stringify({ totalQuantity }),
    }),
}
