import { useMemo, useState } from 'react'
import { useParams } from 'react-router'
import { Plus, Search, Shuffle, Star, X } from 'lucide-react'
import { Button, Chip, PageHeader, Panel, Section, Segmented, cx } from '../../components/ui'
import { EggDayToggle } from '../../components/EggDayToggle'
import { ProteinMeter } from './ProteinMeter'
import { fmt, todayISO } from '../../lib/dates'
import { CATEGORY_LABELS, type Category, type Recipe } from '../../lib/types'
import { allowedOn, suggestSides } from './suggest'
import { useMeals } from './useMeals'

export function DayPage() {
  const { date = todayISO() } = useParams()
  const meals = useMeals()
  const plan = meals.planFor(date)
  const egg = meals.isEggDay(date)
  const main = plan?.main_recipe_id ? meals.byId.get(plan.main_recipe_id) : undefined
  const sides = (plan?.side_recipe_ids ?? []).map((id) => meals.byId.get(id)).filter((r): r is Recipe => !!r)
  const sideIds = sides.map((s) => s.id)
  const eggItems = [main, ...sides].filter((r) => r?.diet === 'egg')

  const setMain = (id: string | null) => meals.savePlan(date, id, sideIds)
  const setSides = (ids: string[]) => meals.savePlan(date, main?.id ?? null, ids)

  function suggestMain() {
    const s = meals.suggestFor(date, main ? [main.id] : [])
    if (s.main) meals.savePlan(date, s.main.id, sides.length ? sideIds : s.sides.map((x) => x.id))
  }

  return (
    <>
      <PageHeader back title={fmt(date, 'EEEE')} subtitle={fmt(date, 'd MMMM yyyy')} />

      <div className={cx('mx-4 mb-6 rounded-2xl px-4 py-4 transition-colors duration-300', egg ? 'bg-yolk/60' : 'bg-leaf-soft/70')}>
        <div className="flex items-center justify-between gap-3">
          <EggDayToggle isEggDay={egg} onChange={(v) => meals.setEggDay(date, v)} />
          <p className="text-right text-[13px] leading-snug text-muted">{egg ? 'Veg and egg dishes' : 'Vegetarian dishes only'}</p>
        </div>
        {!egg && eggItems.length > 0 && (
          <div className="mt-3 flex items-center justify-between gap-3 rounded-xl bg-surface px-3 py-2 text-sm">
            <span>{eggItems.map((r) => r!.name).join(' and ')} {eggItems.length === 1 ? 'has' : 'have'} egg.</span>
            <button
              className="shrink-0 font-semibold text-chili"
              onClick={() => meals.savePlan(date, main?.diet === 'egg' ? null : (main?.id ?? null), sides.filter((s) => s.diet !== 'egg').map((s) => s.id))}
            >
              Remove
            </button>
          </div>
        )}
      </div>

      <Section title="Main dish">
        <Panel>
          {main ? (
            <div className="px-4 py-4">
              <p className="font-serif text-[24px] leading-tight">{main.name}</p>
              <p className="mt-1 text-sm text-muted">{CATEGORY_LABELS[main.category]} · {main.protein_g} g protein</p>
              <div className="mt-4 flex gap-2">
                <Button variant="secondary" onClick={suggestMain}><Shuffle size={17} /> Suggest another</Button>
                <Button variant="ghost" onClick={() => setMain(null)}>Clear</Button>
              </div>
            </div>
          ) : (
            <div className="px-4 py-5">
              <p className="text-muted">No dish picked yet. Get a suggestion, or choose one below.</p>
              <Button className="mt-3" onClick={suggestMain}><Shuffle size={17} /> Suggest a dish</Button>
            </div>
          )}
        </Panel>
      </Section>

      <Section
        title="Sides"
        action={
          <button className="text-sm font-semibold text-leaf" onClick={() => setSides(suggestSides(main ?? null, { recipes: meals.recipes, isEggDay: egg, proteinTargetG: meals.profile.protein_target_g }).map((s) => s.id))}>
            Suggest for protein
          </button>
        }
      >
        <Panel>
          {sides.map((s) => (
            <div key={s.id} className="flex items-center justify-between px-4 py-3">
              <span>{s.name} <span className="text-sm text-muted">· {s.protein_g} g</span></span>
              <button aria-label={`Remove ${s.name}`} className="grid size-9 place-items-center text-muted" onClick={() => setSides(sideIds.filter((id) => id !== s.id))}>
                <X size={18} />
              </button>
            </div>
          ))}
          <div className="px-4 py-3">
            <ProteinMeter value={meals.proteinFor(date)} target={meals.profile.protein_target_g} />
          </div>
        </Panel>
      </Section>

      <Picker
        date={date}
        egg={egg}
        mainId={main?.id}
        sideIds={sideIds}
        onPickMain={(id) => {
          setMain(id)
          window.scrollTo({ top: 0, behavior: 'smooth' })
        }}
        onToggleSide={(id) => setSides(sideIds.includes(id) ? sideIds.filter((x) => x !== id) : [...sideIds, id])}
      />
    </>
  )
}

function Picker({ date, egg, mainId, sideIds, onPickMain, onToggleSide }: {
  date: string
  egg: boolean
  mainId?: string
  sideIds: string[]
  onPickMain: (id: string) => void
  onToggleSide: (id: string) => void
}) {
  const meals = useMeals()
  const [role, setRole] = useState<'main' | 'side'>('main')
  const [category, setCategory] = useState<Category | 'all'>('all')
  const [query, setQuery] = useState('')

  const options = useMemo(() => {
    const q = query.trim().toLowerCase()
    return meals.recipes
      .filter((r) => r.role === role && allowedOn(egg)(r))
      .filter((r) => category === 'all' || r.category === category)
      .filter((r) => !q || r.name.toLowerCase().includes(q))
      .sort((a, b) => a.name.localeCompare(b.name))
  }, [meals.recipes, role, egg, category, query])

  const categories = [...new Set(meals.recipes.filter((r) => r.role === 'main' && allowedOn(egg)(r)).map((r) => r.category))]

  return (
    <Section title={role === 'main' ? 'Choose a dish' : 'Add sides'}>
      <div className="space-y-3">
        <Segmented label="Dish type" value={role} onChange={setRole} options={[{ value: 'main', label: 'Mains' }, { value: 'side', label: 'Sides' }]} />
        <div className="relative">
          <Search size={18} className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-muted" />
          <input type="search" placeholder="Search recipes" className="pl-10" value={query} onChange={(e) => setQuery(e.target.value)} />
        </div>
        {role === 'main' && (
          <div className="no-scrollbar -mx-4 flex gap-2 overflow-x-auto px-4 pb-1">
            <Chip active={category === 'all'} onClick={() => setCategory('all')}>All</Chip>
            {categories.map((c) => (
              <Chip key={c} active={category === c} onClick={() => setCategory(c)}>{CATEGORY_LABELS[c]}</Chip>
            ))}
          </div>
        )}
        <Panel>
          {options.length === 0 && <p className="px-4 py-4 text-muted">No recipes match. Try another filter, or add one from Recipes.</p>}
          {options.map((r) => {
            const selected = role === 'main' ? r.id === mainId : sideIds.includes(r.id)
            const gap = role === 'main' ? meals.lastPlannedGap(r.id, date) : null
            return (
              <button
                key={r.id}
                onClick={() => (role === 'main' ? onPickMain(r.id) : onToggleSide(r.id))}
                className={cx('flex w-full items-center gap-3 px-4 py-3 text-left active:bg-leaf-soft', selected && 'bg-leaf-soft')}
              >
                <div className="min-w-0 flex-1">
                  <p className="flex items-center gap-1.5">
                    <span className="truncate">{r.name}</span>
                    {r.status === 'favourite' && <Star size={14} className="shrink-0 fill-turmeric text-turmeric" aria-label="Favourite" />}
                    {r.diet === 'egg' && <span className="size-2 shrink-0 rounded-full bg-turmeric" aria-label="Contains egg" />}
                  </p>
                  <p className="text-[13px] text-muted">
                    {r.protein_g} g protein
                    {r.status === 'want_to_try' && ' · want to try'}
                    {gap !== null && Math.abs(gap) <= 14 && ` · ${gap > 0 ? `had ${gap} ${gap === 1 ? 'day' : 'days'} ago` : `planned in ${-gap} ${gap === -1 ? 'day' : 'days'}`}`}
                  </p>
                </div>
                {selected ? <span className="text-sm font-semibold text-leaf">{role === 'main' ? 'Picked' : 'Added'}</span> : role === 'side' && <Plus size={18} className="text-leaf" />}
              </button>
            )
          })}
        </Panel>
      </div>
    </Section>
  )
}
