import { iso, shift, weekdayOf } from '../../lib/dates'
import type { Activity, ActivityLog } from '../../lib/types'

export type DayStatus = 'done' | 'partial' | 'missed' | 'pending' | 'rest'

export const isScheduled = (a: Pick<Activity, 'weekdays'>, date: string) => a.weekdays.includes(weekdayOf(date))

export function isComplete(a: Pick<Activity, 'kind' | 'target_minutes'>, log: Pick<ActivityLog, 'done' | 'minutes'> | undefined) {
  if (!log) return false
  if (a.kind === 'checkbox') return log.done
  return log.minutes >= (a.target_minutes ?? 1)
}

/** Local calendar day the habit was created, so earlier days don't count as missed. */
const startDate = (a: Pick<Activity, 'created_at'>) => (a.created_at ? iso(new Date(a.created_at)) : null)

export function dayStatus(a: Activity, log: ActivityLog | undefined, date: string, today: string): DayStatus {
  if (isComplete(a, log)) return 'done'
  const start = startDate(a)
  if (!isScheduled(a, date) || (start && date < start)) return 'rest'
  if (a.kind === 'timed' && (log?.minutes ?? 0) > 0) return date === today ? 'pending' : 'partial'
  return date === today ? 'pending' : 'missed'
}

/**
 * Consecutive scheduled days completed, counting back from today.
 * Rest days are skipped; an unfinished today does not break the streak yet.
 */
export function currentStreak(a: Activity, logsByDate: Map<string, ActivityLog>, today: string, maxDays = 366): number {
  let streak = 0
  const start = startDate(a)
  for (let i = 0; i < maxDays; i++) {
    const date = shift(today, -i)
    if (start && date < start && !logsByDate.has(date)) break
    const done = isComplete(a, logsByDate.get(date))
    if (done) {
      streak++
      continue
    }
    if (!isScheduled(a, date) || date === today) continue
    break
  }
  return streak
}

export function lastNDays(today: string, n = 7): string[] {
  return Array.from({ length: n }, (_, i) => shift(today, i - n + 1))
}
