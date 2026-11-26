export interface ApiResponse<T> {
  success: boolean
  message?: string
  data?: T
  timestamp: string
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  last: boolean
}

export interface AuthResponse {
  accessToken: string
  tokenType: string
  expiresInMs: number
  username: string
  role: string
}

export interface Session extends AuthResponse {
  expiresAt: number
}

export interface Product {
  id: number
  sku: string
  name: string
  description: string | null
  price: number
  imageUrl: string | null
  active: boolean
  createdAt: string
  updatedAt: string
}

export interface Inventory {
  id: number
  productId: number
  productName: string
  productSku: string
  totalQuantity: number
  availableQuantity: number
  reservedQuantity: number
  soldQuantity: number
  updatedAt: string
}

export type ReservationStatus = 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED'

export interface Reservation {
  id: string
  productId: number
  productSku: string
  productName: string
  quantity: number
  status: ReservationStatus
  expiresAt: string
  createdAt: string
  updatedAt: string
}

export interface CreateProductRequest {
  sku: string
  name: string
  description?: string
  price: number
  imageUrl?: string
  active: boolean
}

export interface UpdateProductRequest {
  name?: string
  description?: string
  price?: number
  imageUrl?: string
  active?: boolean
}
