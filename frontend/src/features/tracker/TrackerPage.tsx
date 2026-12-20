import { useState } from 'react'
import { Link } from 'react-router'
import { ChevronLeft, ChevronRight, Plus } from 'lucide-react'
import { PageHeader, Panel, Section } from '../../components/ui'
import { fmt, shift, todayISO } from '../../lib/dates'
import { ActivityRow } from './ActivityRow'
import { isScheduled } from './streaks'
import { useTracker } from './useTracker'

export function TrackerPage() {
  const today = todayISO()
  const [date, setDate] = useState(today)
  const { activities } = useTracker()
  const active = activities.filter((a) => a.active)
  const scheduled = active.filter((a) => isScheduled(a, date))
  const resting = active.filter((a) => !isScheduled(a, date))
  const paused = activities.filter((a) => !a.active)

  return (
    <>
      <PageHeader
        title="Tracker"
        subtitle="Tick things off as you do them"
        action={
          <Link to="/tracker/new" className="flex min-h-11 items-center gap-1.5 rounded-full bg-leaf px-4 text-[15px] font-semibold text-white">
            <Plus size={18} /> Add
          </Link>
        }
      />
      <div className="flex items-center justify-between px-4 pb-3">
        <button className="grid size-11 place-items-center rounded-full text-leaf" aria-label="Previous day" onClick={() => setDate(shift(date, -1))}>
          <ChevronLeft />
        </button>
        <span className="text-[15px] font-semibold">{date === today ? 'Today' : date === shift(today, -1) ? 'Yesterday' : fmt(date, 'EEEE d MMM')}</span>
        <button className="grid size-11 place-items-center rounded-full text-leaf disabled:opacity-30" aria-label="Next day" disabled={date >= today} onClick={() => setDate(shift(date, 1))}>
          <ChevronRight />
        </button>
      </div>

      {active.length === 0 && (
        <Section>
          <p className="px-1 text-muted">Nothing to track yet. Add a habit like gym or an hour of study.</p>
        </Section>
      )}
      {scheduled.length > 0 && (
        <Section title="Planned for this day">
          <Panel>{scheduled.map((a) => <ActivityRow key={a.id} activity={a} date={date} today={today} showWeek />)}</Panel>
        </Section>
      )}
      {resting.length > 0 && (
        <Section title="Rest day for these">
          <Panel>{resting.map((a) => <ActivityRow key={a.id} activity={a} date={date} today={today} showWeek />)}</Panel>
        </Section>
      )}
      {paused.length > 0 && (
        <Section title="Paused">
          <Panel>
            {paused.map((a) => (
              <Link key={a.id} to={`/tracker/${a.id}`} className="block px-4 py-3 text-muted">{a.name}</Link>
            ))}
          </Panel>
        </Section>
      )}
    </>
  )
}
