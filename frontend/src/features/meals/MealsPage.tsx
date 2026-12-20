import { useState } from 'react'
import { Link } from 'react-router'
import { BookOpen, ChevronLeft, ChevronRight, Sparkles } from 'lucide-react'
import { Button, PageHeader, Panel, Section, cx } from '../../components/ui'
import { fmt, shift, todayISO, weekDates } from '../../lib/dates'
import { useMeals } from './useMeals'

export function MealsPage() {
  const today = todayISO()
  const [anchor, setAnchor] = useState(today)
  const dates = weekDates(anchor)
  const meals = useMeals()
  const isThisWeek = dates.includes(today)
  const openDays = dates.filter((d) => d >= today && !meals.planFor(d)?.main_recipe_id)

  return (
    <>
      <PageHeader
        title="Lunch"
        subtitle={isThisWeek ? 'This week' : `Week of ${fmt(dates[0], 'd MMMM')}`}
        action={
          <Link to="/recipes" className="flex min-h-11 items-center gap-1.5 rounded-full border border-line bg-surface px-4 text-[15px] font-semibold text-leaf">
            <BookOpen size={17} /> Recipes
          </Link>
        }
      />

      <div className="flex items-center justify-between px-4 pb-3">
        <button className="grid size-11 place-items-center rounded-full text-leaf" aria-label="Previous week" onClick={() => setAnchor(shift(anchor, -7))}>
          <ChevronLeft />
        </button>
        <span className="text-[15px] font-medium text-muted">
          {fmt(dates[0], 'd MMM')} – {fmt(dates[6], 'd MMM')}
        </span>
        <button className="grid size-11 place-items-center rounded-full text-leaf" aria-label="Next week" onClick={() => setAnchor(shift(anchor, 7))}>
          <ChevronRight />
        </button>
      </div>

      <Section>
        <Panel>
          {dates.map((date) => {
            const plan = meals.planFor(date)
            const main = plan?.main_recipe_id ? meals.byId.get(plan.main_recipe_id) : undefined
            const sides = (plan?.side_recipe_ids ?? []).map((id) => meals.byId.get(id)?.name).filter(Boolean)
            const egg = meals.isEggDay(date)
            const isToday = date === today
            return (
              <Link key={date} to={`/meals/day/${date}`} className={cx('flex items-center gap-4 px-4 py-3.5 active:bg-leaf-soft', date < today && 'opacity-60')}>
                <div className="w-11 shrink-0 text-center">
                  <div className="text-[12px] font-semibold text-muted">{fmt(date, 'EEE')}</div>
                  <div className={cx('mx-auto grid size-9 place-items-center rounded-full font-serif text-lg', isToday ? 'bg-leaf text-white' : 'text-ink')}>
                    {fmt(date, 'd')}
                  </div>
                </div>
                <div className="min-w-0 flex-1">
                  {main ? (
                    <p className="truncate font-serif text-[18px] leading-snug">{main.name}</p>
                  ) : (
                    <p className="text-[15px] text-muted">{date < today ? 'Nothing planned' : 'Pick a dish'}</p>
                  )}
                  {sides.length > 0 && <p className="truncate text-sm text-muted">with {sides.join(', ')}</p>}
                </div>
                <div className="flex shrink-0 flex-col items-end gap-1">
                  {egg && <span className="rounded-full bg-yolk px-2 py-0.5 text-[12px] font-semibold text-[#7a5507]">Egg day</span>}
                  {main && <span className="text-[13px] text-muted">{meals.proteinFor(date)} g protein</span>}
                </div>
              </Link>
            )
          })}
        </Panel>
      </Section>

      <Section>
        <Button variant="secondary" className="w-full" disabled={openDays.length === 0} onClick={() => meals.fillDays(openDays)}>
          <Sparkles size={18} />
          {openDays.length === 0 ? 'Every day is planned' : `Suggest dishes for ${openDays.length} open ${openDays.length === 1 ? 'day' : 'days'}`}
        </Button>
        <p className="mt-2 px-2 text-center text-[13px] text-muted">
          Suggestions skip anything planned within {meals.profile.no_repeat_days} days and follow each day's egg setting.
        </p>
      </Section>
    </>
  )
}
