import type { New } from '../lib/db'
import type { Activity } from '../lib/types'

export const ACTIVITY_COLORS = ['#1f4d3a', '#c98a0c', '#b8432b', '#3b6ea5', '#7a5195']

export const starterActivities: New<Activity>[] = [
  { name: 'Gym', kind: 'checkbox', target_minutes: null, weekdays: [1, 2, 3, 4, 5, 6], color: ACTIVITY_COLORS[0], active: true, sort_order: 0 },
  { name: 'Study', kind: 'timed', target_minutes: 60, weekdays: [0, 1, 2, 3, 4, 5, 6], color: ACTIVITY_COLORS[3], active: true, sort_order: 1 },
]
