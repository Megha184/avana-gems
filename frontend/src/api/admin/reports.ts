import { api } from '../client'
import { queryString } from './query'

/**
 * Admin report clients, mirroring ReportController (`/api/admin/reports`).
 * All dates are ISO strings (yyyy-MM-dd) and are required by the backend;
 * malformed params surface as `REPORT_PARAMS_INVALID` via ApiClientError.
 */

export type Granularity = 'day' | 'week' | 'month'
export type BestSellerMetric = 'quantity' | 'revenue'

export interface SalesTotals {
  orderCount: number
  revenue: number
  gstTotal: number
  averageOrderValue: number
  refundedCount: number
  refundedRevenue: number
}

export interface RevenuePoint {
  /** First day (UTC) of the period bucket, ISO date. */
  periodStart: string
  revenue: number
}

export interface BestSeller {
  productId: number
  productName: string
  totalQuantity: number
  totalRevenue: number
}

export interface PaymentSplit {
  codOrderCount: number
  codRevenue: number
  prepaidOrderCount: number
  prepaidRevenue: number
}

export function getSalesTotals(from: string, to: string): Promise<SalesTotals> {
  return api<SalesTotals>(`/api/admin/reports/sales-totals${queryString({ from, to })}`)
}

export function getRevenueOverTime(
  from: string,
  to: string,
  granularity: Granularity = 'day',
): Promise<RevenuePoint[]> {
  return api<RevenuePoint[]>(
    `/api/admin/reports/revenue-over-time${queryString({ from, to, granularity })}`,
  )
}

export function getBestSellers(
  from: string,
  to: string,
  options: { metric?: BestSellerMetric; limit?: number } = {},
): Promise<BestSeller[]> {
  return api<BestSeller[]>(
    `/api/admin/reports/best-sellers${queryString({ from, to, ...options })}`,
  )
}

export function getCodVsPrepaid(from: string, to: string): Promise<PaymentSplit> {
  return api<PaymentSplit>(`/api/admin/reports/cod-vs-prepaid${queryString({ from, to })}`)
}

export interface TopPage {
  path: string
  views: number
}

export interface VisitorStats {
  totalViews: number
  uniqueVisitors: number
  todayViews: number
  topPages: TopPage[]
}

export interface LowStockItem {
  productId: number
  productName: string
  productSlug: string
  sku: string
  variantLabel: string
  stockQty: number
}

export function getVisitorStats(from: string, to: string): Promise<VisitorStats> {
  return api<VisitorStats>(`/api/admin/reports/visitors${queryString({ from, to })}`)
}

export function getLowStock(): Promise<LowStockItem[]> {
  return api<LowStockItem[]>('/api/admin/reports/low-stock')
}
