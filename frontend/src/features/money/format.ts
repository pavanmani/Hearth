// Display-only helpers. All money rules live in the API (backend/Hearth.Api/Money); amounts arrive
// as whole paise and go back as whole paise.

const whole = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 })
const exact = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: 2 })

/** ₹1,23,456 (no decimals when whole) or ₹1,234.50. Negative amounts get a minus sign. */
export function formatRupees(paise: number): string {
  const abs = Math.abs(paise)
  const text = abs % 100 === 0 ? whole.format(abs / 100) : exact.format(abs / 100)
  return paise < 0 ? `−${text}` : text
}

/** Short form for tight spaces: ₹1.2L, ₹45.6K, ₹820. */
export function formatRupeesShort(paise: number): string {
  const r = Math.abs(paise) / 100
  const sign = paise < 0 ? '−' : ''
  if (r >= 1_00_00_000) return `${sign}₹${trim(r / 1_00_00_000)}Cr`
  if (r >= 1_00_000) return `${sign}₹${trim(r / 1_00_000)}L`
  if (r >= 1_000) return `${sign}₹${trim(r / 1_000)}K`
  return `${sign}₹${Math.round(r)}`
}

const trim = (n: number) => (n >= 100 ? Math.round(n).toString() : n.toFixed(1).replace(/\.0$/, ''))

/**
 * What the user typed in an amount field ("1,234.50", "₹ 500", ".5") as paise, or null if it
 * isn't a valid non-negative amount with at most two decimals. No floating point is involved.
 */
export function parseRupees(input: string): number | null {
  const s = input.replace(/[₹,\s]/g, '')
  const m = /^(\d*)(?:\.(\d{0,2}))?$/.exec(s)
  if (!m || (m[1] === '' && !m[2])) return null
  const rupees = m[1] === '' ? 0 : Number(m[1])
  const paise = Number((m[2] ?? '').padEnd(2, '0'))
  const total = rupees * 100 + paise
  return Number.isSafeInteger(total) ? total : null
}

/** Paise to the text an amount field starts with: 1234.5 → "1234.50", whole → "1234". */
export function paiseToInput(paise: number | null | undefined): string {
  if (paise == null) return ''
  const abs = Math.abs(paise)
  return abs % 100 === 0 ? String(abs / 100) : `${Math.floor(abs / 100)}.${String(abs % 100).padStart(2, '0')}`
}
