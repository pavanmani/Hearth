import { addMinutes, format, parseISO } from 'date-fns'

export interface CalendarEvent {
  title: string
  details?: string | null
  date: string // yyyy-MM-dd
  time?: string | null // HH:mm
  durationMinutes?: number
  timeZone?: string
}

/** A Google Calendar "create event" link, pre-filled. No API access needed. */
export function googleCalendarUrl(e: CalendarEvent): string {
  let dates: string
  if (e.time) {
    const start = parseISO(`${e.date}T${e.time.slice(0, 5)}`)
    const end = addMinutes(start, e.durationMinutes ?? 30)
    const f = (d: Date) => format(d, "yyyyMMdd'T'HHmmss")
    dates = `${f(start)}/${f(end)}`
  } else {
    const day = parseISO(e.date)
    const next = new Date(day.getFullYear(), day.getMonth(), day.getDate() + 1)
    dates = `${format(day, 'yyyyMMdd')}/${format(next, 'yyyyMMdd')}`
  }
  const params = new URLSearchParams({ action: 'TEMPLATE', text: e.title, dates })
  if (e.details) params.set('details', e.details)
  const tz = e.timeZone ?? Intl.DateTimeFormat().resolvedOptions().timeZone
  if (e.time && tz) params.set('ctz', tz)
  return `https://calendar.google.com/calendar/render?${params.toString()}`
}
