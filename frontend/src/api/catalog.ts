import { api } from './client'

export type CollectionType = 'STONE' | 'PURPOSE' | 'ZODIAC' | 'CURATED'

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface ProductSummary {
  id: number
  name: string
  slug: string
  imageUrl: string | null
  mrp: number
  sellingPrice: number
  discountPercent: number
  avgRating: number
  reviewCount: number
  sellingFast: boolean
  soldOut: boolean
}

export interface VariantDto {
  id: number
  label: string
  mrp: number
  sellingPrice: number
  discountPercent: number
  stockQty: number
  sku: string
  soldOut: boolean
}

export interface ImageDto {
  url: string
  sortOrder: number
}

export interface CollectionDto {
  id: number
  name: string
  slug: string
  collectionType: CollectionType
  sortOrder: number
}

export interface ProductDetail {
  id: number
  name: string
  slug: string
  description: string | null
  certificationLabel: string | null
  avgRating: number
  reviewCount: number
  sellingFast: boolean
  soldOut: boolean
  images: ImageDto[]
  variants: VariantDto[]
  collections: CollectionDto[]
  related: ProductSummary[]
}

export interface CollectionDetailResponse {
  collection: CollectionDto
  products: PageResponse<ProductSummary>
}

export interface ProductListParams {
  collection?: string
  minPrice?: number
  maxPrice?: number
  inStock?: boolean
  q?: string
  sort?: 'newest' | 'price_asc' | 'price_desc' | 'rating'
  page?: number
  size?: number
}

function queryString(params: Record<string, unknown>): string {
  const parts: string[] = []
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      parts.push(`${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`)
    }
  }
  return parts.length ? `?${parts.join('&')}` : ''
}

export function listProducts(params: ProductListParams = {}): Promise<PageResponse<ProductSummary>> {
  return api<PageResponse<ProductSummary>>(`/api/products${queryString({ ...params })}`)
}

export function getProduct(slug: string): Promise<ProductDetail> {
  return api<ProductDetail>(`/api/products/${slug}`)
}

export function listCollections(): Promise<CollectionDto[]> {
  return api<CollectionDto[]>('/api/collections')
}

export function getCollection(
  slug: string,
  params: Pick<ProductListParams, 'sort' | 'page' | 'size'> = {},
): Promise<CollectionDetailResponse> {
  return api<CollectionDetailResponse>(`/api/collections/${slug}${queryString({ ...params })}`)
}
