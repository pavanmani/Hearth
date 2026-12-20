import { useMemo } from 'react'
import { useRows, useWrite } from '../../lib/queries'
import type { ActivityLog } from '../../lib/types'

export function useTracker() {
  const activitiesData = useRows('activities').data
  const logsData = useRows('activity_logs').data
  const write = useWrite('activity_logs')

  const activities = useMemo(
    () => [...(activitiesData ?? [])].sort((a, b) => a.sort_order - b.sort_order || a.name.localeCompare(b.name)),
    [activitiesData],
  )
  const logsByActivity = useMemo(() => {
    const m = new Map<string, Map<string, ActivityLog>>()
    for (const l of logsData ?? []) {
      if (!m.has(l.activity_id)) m.set(l.activity_id, new Map())
      m.get(l.activity_id)!.set(l.date, l)
    }
    return m
  }, [logsData])

  const logsFor = (activityId: string) => logsByActivity.get(activityId) ?? new Map<string, ActivityLog>()

  return {
    activities,
    logsFor,
    setLog: (activity_id: string, date: string, patch: Partial<Pick<ActivityLog, 'done' | 'minutes'>>) => {
      const existing = logsFor(activity_id).get(date)
      return write.upsert(
        { activity_id, date, done: patch.done ?? existing?.done ?? false, minutes: Math.max(0, patch.minutes ?? existing?.minutes ?? 0) },
        ['activity_id', 'date'],
      )
    },
  }
}
