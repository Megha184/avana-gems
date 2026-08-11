import { api } from '../client'
import type { CollectionDto, CollectionType, ProductDetail } from '../catalog'

/**
 * Admin catalog clients (products, collections, inventory).
 *
 * Mirrors AdminCatalogController (`/api/admin/products`) and
 * AdminCollectionController (`/api/admin/collections`). Inventory is managed
 * through `ProductWriteRequest.variants[].stockQty` on product update.
 * Errors surface as ApiClientError with the backend's `{code, message}` body.
 */

export interface VariantWrite {
  label: string
  mrp: number
  sellingPrice: number
  stockQty: number
  sku: string
}

export interface ImageWrite {
  url: string
  sortOrder: number
}

export interface ProductWriteRequest {
  name: string
  slug: string
  description?: string | null
  certificationLabel?: string | null
  sellingFast: boolean
  active: boolean
  collectionSlugs?: string[]
  images?: ImageWrite[]
  variants: VariantWrite[]
  taxCategory?: string | null
}

export interface CollectionWriteRequest {
  name: string
  slug: string
  collectionType: CollectionType
  sortOrder: number
  active: boolean
}

export function createProduct(req: ProductWriteRequest): Promise<ProductDetail> {
  return api<ProductDetail>('/api/admin/products', { method: 'POST', body: req })
}

export function updateProduct(id: number, req: ProductWriteRequest): Promise<ProductDetail> {
  return api<ProductDetail>(`/api/admin/products/${id}`, { method: 'PUT', body: req })
}

export function createCollection(req: CollectionWriteRequest): Promise<CollectionDto> {
  return api<CollectionDto>('/api/admin/collections', { method: 'POST', body: req })
}

export function updateCollection(id: number, req: CollectionWriteRequest): Promise<CollectionDto> {
  return api<CollectionDto>(`/api/admin/collections/${id}`, { method: 'PUT', body: req })
}
