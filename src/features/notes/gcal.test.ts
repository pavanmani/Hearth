import { describe, expect, it } from 'vitest'
import { googleCalendarUrl } from './gcal'

describe('googleCalendarUrl', () => {
  it('builds an all-day event ending the next day', () => {
    const url = new URL(googleCalendarUrl({ title: 'Pay rent & bills', date: '2026-12-31' }))
    expect(url.searchParams.get('action')).toBe('TEMPLATE')
    expect(url.searchParams.get('text')).toBe('Pay rent & bills')
    expect(url.searchParams.get('dates')).toBe('20261231/20270101')
    expect(url.searchParams.has('ctz')).toBe(false)
  })

  it('builds a timed event with duration and time zone', () => {
    const url = new URL(googleCalendarUrl({ title: 'Dentist', details: 'Bring card', date: '2026-12-14', time: '09:45', durationMinutes: 30, timeZone: 'Asia/Kolkata' }))
    expect(url.searchParams.get('dates')).toBe('20261214T094500/20261214T101500')
    expect(url.searchParams.get('details')).toBe('Bring card')
    expect(url.searchParams.get('ctz')).toBe('Asia/Kolkata')
  })
})
