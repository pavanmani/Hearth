import { addDays, format, parseISO, startOfWeek } from 'date-fns'

/** Dates are stored as local calendar days: 'yyyy-MM-dd'. */
export const iso = (d: Date) => format(d, 'yyyy-MM-dd')
export const todayISO = () => iso(new Date())
export const parse = (s: string) => parseISO(s)
export const shift = (s: string, days: number) => iso(addDays(parseISO(s), days))
export const weekdayOf = (s: string) => parseISO(s).getDay()

export function weekDates(anyDay: string): string[] {
  const start = startOfWeek(parseISO(anyDay), { weekStartsOn: 1 })
  return Array.from({ length: 7 }, (_, i) => iso(addDays(start, i)))
}

export const fmt = (s: string, pattern: string) => format(parseISO(s), pattern)
