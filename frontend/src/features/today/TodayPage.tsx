import { Link } from 'react-router'
import { Settings, Shuffle } from 'lucide-react'
import { Button, Panel, Section, cx } from '../../components/ui'
import { EggDayToggle } from '../../components/EggDayToggle'
import { fmt, todayISO } from '../../lib/dates'
import { isDemo } from '../../lib/db'
import { useRows } from '../../lib/queries'
import { useMeals } from '../meals/useMeals'
import { ProteinMeter } from '../meals/ProteinMeter'
import { useTracker } from '../tracker/useTracker'
import { ActivityRow } from '../tracker/ActivityRow'
import { isScheduled } from '../tracker/streaks'
import { groupNotes } from '../notes/group'
import { NoteRow } from '../notes/NoteRow'
import { moneyApi, useMoneyQuery } from '../money/api'
import { OccurrenceRow } from '../money/BillsPage'

export function TodayPage() {
  const today = todayISO()
  return (
    <>
      <header className="flex items-start justify-between px-5 pt-7 pb-5">
        <div>
          <p className="text-[15px] font-semibold text-muted">{fmt(today, 'EEEE')}</p>
          <h1 className="font-serif text-[34px] leading-tight">{fmt(today, 'd MMMM')}</h1>
        </div>
        <Link to="/settings" aria-label="Settings" className="grid size-11 place-items-center rounded-full text-muted">
          <Settings size={22} />
        </Link>
      </header>
      {isDemo && (
        <p className="mx-4 mb-5 rounded-xl bg-surface px-4 py-3 text-[13px] text-muted">
          Demo mode: everything is saved in this browser only.
        </p>
      )}
      <Lunch today={today} />
      <MoneyDue today={today} />
      <Habits today={today} />
      <Reminders today={today} />
    </>
  )
}

function Lunch({ today }: { today: string }) {
  const meals = useMeals()
  const plan = meals.planFor(today)
  const egg = meals.isEggDay(today)
  const main = plan?.main_recipe_id ? meals.byId.get(plan.main_recipe_id) : undefined
  const sides = (plan?.side_recipe_ids ?? []).map((id) => meals.byId.get(id)?.name).filter(Boolean)

  function suggestNow() {
    const s = meals.suggestFor(today)
    if (s.main) meals.savePlan(today, s.main.id, s.sides.map((x) => x.id))
  }

  return (
    <section className="px-4 pb-7">
      <div className={cx('rounded-3xl px-5 pt-4 pb-5 transition-colors duration-300', egg ? 'bg-yolk/70' : 'bg-leaf-soft')}>
        <div className="flex items-center justify-between">
          <h2 className="text-[15px] font-semibold text-muted">Today's lunch</h2>
          <EggDayToggle compact isEggDay={egg} onChange={(v) => meals.setEggDay(today, v)} />
        </div>
        {main ? (
          <>
            <p className="mt-4 font-serif text-[30px] leading-[1.1]">{main.name}</p>
            {sides.length > 0 && <p className="mt-1.5 text-[15px] text-muted">with {sides.join(', ')}</p>}
            <div className="mt-4">
              <ProteinMeter value={meals.proteinFor(today)} target={meals.profile.protein_target_g} />
            </div>
            <Link to={`/meals/day/${today}`} className="mt-4 inline-block text-[15px] font-semibold text-leaf underline underline-offset-4">
              Change lunch
            </Link>
          </>
        ) : (
          <>
            <p className="mt-4 font-serif text-[24px] leading-tight text-muted">Nothing planned yet</p>
            <div className="mt-4 flex gap-2">
              <Button onClick={suggestNow}><Shuffle size={17} /> Suggest a dish</Button>
              <Link to={`/meals/day/${today}`} className="flex min-h-11 items-center rounded-full px-4 text-[15px] font-semibold text-leaf">Choose myself</Link>
            </div>
          </>
        )}
      </div>
    </section>
  )
}

function Habits({ today }: { today: string }) {
  const { activities } = useTracker()
  const due = activities.filter((a) => a.active && isScheduled(a, today))
  return (
    <Section title="Habits" action={<Link to="/tracker" className="text-sm font-semibold text-leaf">All habits</Link>}>
      {due.length === 0 ? (
        <p className="px-1 text-muted">Nothing scheduled today.</p>
      ) : (
        <Panel>{due.map((a) => <ActivityRow key={a.id} activity={a} date={today} today={today} />)}</Panel>
      )}
    </Section>
  )
}

function Reminders({ today }: { today: string }) {
  const notes = useRows('notes').data ?? []
  const g = groupNotes(notes, today)
  const list = [...g.overdue, ...g.today, ...g.upcoming].slice(0, 8)
  return (
    <Section title="Coming up" action={<Link to="/notes" className="text-sm font-semibold text-leaf">All notes</Link>}>
      {list.length === 0 ? (
        <p className="px-1 text-muted">
          No reminders this week. <Link to="/notes/new" className="font-semibold text-leaf">Add one</Link>
        </p>
      ) : (
        <Panel>{list.map((n) => <NoteRow key={n.id} note={n} today={today} />)}</Panel>
      )}
    </Section>
  )
}

/** Bills overdue or coming due, and auto-posted entries to confirm. Hidden when there's nothing, and in demo mode (no server). */
function MoneyDue({ today }: { today: string }) {
  const items = useMoneyQuery(['attention'], moneyApi.attention, !isDemo).data ?? []
  if (items.length === 0) return null
  return (
    <Section title="Money" action={<Link to="/money/bills" className="text-sm font-semibold text-leaf">All bills</Link>}>
      <Panel>{items.slice(0, 6).map((o) => <OccurrenceRow key={`${o.recurring_id}-${o.due_date}`} o={o} today={today} />)}</Panel>
    </Section>
  )
}
