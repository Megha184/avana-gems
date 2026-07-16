import { describe, expect, it } from 'vitest'
import { formatInr, hasDiscount } from './format'

describe('formatInr', () => {
  it('formats with Indian grouping and no paise', () => {
    expect(formatInr(1499)).toBe('₹1,499')
    expect(formatInr(149900)).toBe('₹1,49,900')
    expect(formatInr(0)).toBe('₹0')
  })
})

describe('hasDiscount', () => {
  it('is true only for positive percentages', () => {
    expect(hasDiscount(25)).toBe(true)
    expect(hasDiscount(0)).toBe(false)
  })
})
