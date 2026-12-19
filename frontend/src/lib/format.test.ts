import { describe, expect, it } from 'vitest'
import { formatInr, hasDiscount } from './format'

describe('formatInr', () => {
  it('formats whole rupee amounts with Indian grouping and no paise', () => {
    expect(formatInr(1499)).toBe('₹1,499')
    expect(formatInr(149900)).toBe('₹1,49,900')
    expect(formatInr(0)).toBe('₹0')
  })

  it('preserves paise so displayed totals match Razorpay amounts', () => {
    expect(formatInr(949.05)).toBe('₹949.05')
    expect(formatInr(854.5)).toBe('₹854.50')
  })
})

describe('hasDiscount', () => {
  it('is true only for positive percentages', () => {
    expect(hasDiscount(25)).toBe(true)
    expect(hasDiscount(0)).toBe(false)
  })
})
