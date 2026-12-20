import { Link } from 'react-router'
import { Check, Flame } from 'lucide-react'
import { cx } from '../../components/ui'
import { fmt } from '../../lib/dates'
import type { Activity } from '../../lib/types'
import { currentStreak, dayStatus, isComplete, isScheduled, lastNDays, type DayStatus } from './streaks'
import { useTracker } from './useTracker'

export function ActivityRow({ activity, date, today, showWeek }: { activity: Activity; date: string; today: string; showWeek?: boolean }) {
  const tracker = useTracker()
  const logs = tracker.logsFor(activity.id)
  const log = logs.get(date)
  const done = isComplete(activity, log)
  const scheduled = isScheduled(activity, date)
  const streak = currentStreak(activity, logs, today)
  const minutes = log?.minutes ?? 0
  const target = activity.target_minutes ?? 60

  return (
    <div className={cx('px-4 py-3.5', !scheduled && !done && 'opacity-70')}>
      <div className="flex items-center gap-3">
        <span className="h-9 w-1.5 shrink-0 rounded-full" style={{ background: activity.color }} aria-hidden />
        <div className="min-w-0 flex-1">
          <Link to={`/tracker/${activity.id}`} className="block truncate text-[17px] font-semibold">{activity.name}</Link>
          <p className="flex items-center gap-1 text-[13px] text-muted">
            {streak > 0 && (
              <>
                <Flame size={14} className="text-turmeric" /> {streak} day streak
              </>
            )}
            {streak === 0 && (scheduled ? (activity.kind === 'timed' ? `Goal ${target} min` : 'Not done yet') : 'Rest day')}
          </p>
        </div>
        {activity.kind === 'checkbox' ? (
          <button
            role="checkbox"
            aria-checked={done}
            aria-label={`${activity.name} done`}
            onClick={() => tracker.setLog(activity.id, date, { done: !done })}
            className={cx(
              'grid size-11 shrink-0 place-items-center rounded-full border-2 transition-colors',
              done ? 'border-leaf bg-leaf text-white' : 'border-line bg-surface text-transparent',
            )}
          >
            <Check size={22} strokeWidth={3} />
          </button>
        ) : (
          <div className="flex shrink-0 items-center gap-1.5">
            <button aria-label={`Remove 15 minutes of ${activity.name}`} disabled={minutes === 0} onClick={() => tracker.setLog(activity.id, date, { minutes: minutes - 15 })} className="h-9 rounded-full border border-line px-3 text-sm font-semibold disabled:opacity-40">−15</button>
            <button aria-label={`Add 15 minutes of ${activity.name}`} onClick={() => tracker.setLog(activity.id, date, { minutes: minutes + 15 })} className="h-9 rounded-full bg-leaf px-3 text-sm font-semibold text-white">+15</button>
          </div>
        )}
      </div>
      {activity.kind === 'timed' && (
        <div className="mt-2.5 pl-[18px]">
          <div className="flex justify-between text-[13px]">
            <span className={done ? 'font-semibold text-leaf' : 'text-ink'}>{minutes} of {target} min</span>
            {done && <span className="font-semibold text-leaf">Done</span>}
          </div>
          <div className="mt-1 h-2 overflow-hidden rounded-full bg-leaf-soft" role="progressbar" aria-valuenow={minutes} aria-valuemax={target} aria-label={`${activity.name} minutes`}>
            <div className="h-full rounded-full transition-all" style={{ width: `${Math.min(100, (minutes / target) * 100)}%`, background: activity.color }} />
          </div>
        </div>
      )}
      {showWeek && <WeekGrid activity={activity} today={today} />}
    </div>
  )
}

const STATUS_STYLE: Record<DayStatus, string> = {
  done: 'bg-leaf border-leaf',
  partial: 'bg-yolk border-turmeric',
  missed: 'bg-chili-soft border-chili/40',
  pending: 'bg-surface border-line border-dashed',
  rest: 'bg-paper border-transparent',
}
const STATUS_LABEL: Record<DayStatus, string> = { done: 'done', partial: 'partly done', missed: 'missed', pending: 'not done yet', rest: 'rest day' }

function WeekGrid({ activity, today }: { activity: Activity; today: string }) {
  const tracker = useTracker()
  const logs = tracker.logsFor(activity.id)
  return (
    <ol className="mt-3 flex gap-1.5 pl-[18px]" aria-label={`${activity.name}, last 7 days`}>
      {lastNDays(today).map((d) => {
        const s = dayStatus(activity, logs.get(d), d, today)
        return (
          <li key={d} className="flex flex-1 flex-col items-center gap-1" aria-label={`${fmt(d, 'EEEE')}: ${STATUS_LABEL[s]}`}>
            <span className={cx('h-6 w-full rounded-md border', STATUS_STYLE[s])} />
            <span className={cx('text-[11px]', d === today ? 'font-bold text-ink' : 'text-muted')}>{fmt(d, 'EEEEE')}</span>
          </li>
        )
      })}
    </ol>
  )
}
