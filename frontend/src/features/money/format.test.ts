import { describe, expect, it } from 'vitest'
import { formatRupees, formatRupeesShort, paiseToInput, parseRupees } from './format'

describe('formatRupees', () => {
  it('uses Indian grouping and drops decimals when whole', () => {
    expect(formatRupees(1_23_456_00)).toBe('₹1,23,456')
    expect(formatRupees(1_234_50)).toBe('₹1,234.50')
    expect(formatRupees(0)).toBe('₹0')
    expect(formatRupees(-500_00)).toBe('−₹500')
  })

  it('has a short form', () => {
    expect(formatRupeesShort(1_25_000_00)).toBe('₹1.3L')
    expect(formatRupeesShort(45_600_00)).toBe('₹45.6K')
    expect(formatRupeesShort(820_00)).toBe('₹820')
    expect(formatRupeesShort(2_00_00_000_00)).toBe('₹2Cr')
  })
})

describe('parseRupees', () => {
  it('reads what people type', () => {
    expect(parseRupees('1,234.50')).toBe(1_234_50)
    expect(parseRupees('₹ 500')).toBe(500_00)
    expect(parseRupees('.5')).toBe(50)
    expect(parseRupees('12.')).toBe(12_00)
    expect(parseRupees('0.07')).toBe(7)
  })

  it('rejects anything else', () => {
    for (const bad of ['', '-5', '1.234', 'abc', '1e5', '.', '₹']) expect(parseRupees(bad)).toBeNull()
  })

  it('round-trips with paiseToInput', () => {
    for (const p of [0, 7, 50, 1_234_50, 99_999_00]) expect(parseRupees(paiseToInput(p))).toBe(p)
  })
})
