import { describe, expect, it } from 'vitest'
import { currentStreak, dayStatus, isComplete } from './streaks'
import type { Activity, ActivityLog } from '../../lib/types'

const gym: Activity = { id: 'g', name: 'Gym', kind: 'checkbox', target_minutes: null, weekdays: [1, 2, 3, 4, 5, 6], color: '', active: true, sort_order: 0 }
const study: Activity = { id: 's', name: 'Study', kind: 'timed', target_minutes: 60, weekdays: [0, 1, 2, 3, 4, 5, 6], color: '', active: true, sort_order: 1 }
const log = (date: string, p: Partial<ActivityLog>): [string, ActivityLog] => [date, { id: date, activity_id: '', date, done: false, minutes: 0, ...p }]

// 2026-12-12 is a Saturday, 2026-12-13 a Sunday.
describe('streaks', () => {
  it('skips rest days without breaking the streak', () => {
    const logs = new Map([log('2026-12-11', { done: true }), log('2026-12-12', { done: true }), log('2026-12-14', { done: true })])
    expect(currentStreak(gym, logs, '2026-12-14')).toBe(3)
  })

  it('does not break the streak for an unfinished today', () => {
    const logs = new Map([log('2026-12-11', { done: true }), log('2026-12-12', { done: true })])
    expect(currentStreak(gym, logs, '2026-12-15')).toBe(0) // Mon 14 was missed
    expect(currentStreak(gym, logs, '2026-12-14')).toBe(2) // today (Mon) not done yet
  })

  it('counts timed activities only when the target is met', () => {
    expect(isComplete(study, { done: false, minutes: 45 })).toBe(false)
    expect(isComplete(study, { done: false, minutes: 60 })).toBe(true)
    const logs = new Map([log('2026-12-13', { minutes: 60 }), log('2026-12-12', { minutes: 30 })])
    expect(currentStreak(study, logs, '2026-12-13')).toBe(1)
  })

  it('labels days', () => {
    expect(dayStatus(gym, undefined, '2026-12-13', '2026-12-14')).toBe('rest')
    expect(dayStatus(gym, undefined, '2026-12-12', '2026-12-14')).toBe('missed')
    expect(dayStatus(study, log('x', { minutes: 20 })[1], '2026-12-12', '2026-12-14')).toBe('partial')
    expect(dayStatus(study, undefined, '2026-12-14', '2026-12-14')).toBe('pending')
  })
})

describe('new habits', () => {
  it('treats days before the habit was created as rest, not missed', () => {
    const fresh = { ...gym, created_at: new Date(2026, 11, 12, 9).toISOString() }
    expect(dayStatus(fresh, undefined, '2026-12-11', '2026-12-12')).toBe('rest')
    expect(dayStatus(fresh, undefined, '2026-12-12', '2026-12-12')).toBe('pending')
  })
})
