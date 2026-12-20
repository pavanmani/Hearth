import { useMemo, useState } from 'react'
import { Link } from 'react-router'
import { Plus, Search, Star } from 'lucide-react'
import { Chip, PageHeader, Panel, Section } from '../../components/ui'
import { useRows } from '../../lib/queries'
import { CATEGORY_LABELS, type Category, type Recipe } from '../../lib/types'

const FILTERS: { id: string; label: string; test: (r: Recipe) => boolean }[] = [
  { id: 'all', label: 'All', test: () => true },
  { id: 'main', label: 'Mains', test: (r) => r.role === 'main' },
  { id: 'side', label: 'Sides', test: (r) => r.role === 'side' },
  { id: 'fav', label: 'Favourites', test: (r) => r.status === 'favourite' },
  { id: 'try', label: 'Want to try', test: (r) => r.status === 'want_to_try' },
  { id: 'egg', label: 'Egg', test: (r) => r.diet === 'egg' },
]

export function RecipesPage() {
  const recipes = useRows('recipes').data ?? []
  const [filter, setFilter] = useState('all')
  const [query, setQuery] = useState('')

  const groups = useMemo(() => {
    const q = query.trim().toLowerCase()
    const test = FILTERS.find((f) => f.id === filter)!.test
    const list = recipes.filter((r) => test(r) && (!q || r.name.toLowerCase().includes(q)))
    const order = Object.keys(CATEGORY_LABELS) as Category[]
    return order
      .map((c) => ({ category: c, items: list.filter((r) => r.category === c).sort((a, b) => a.name.localeCompare(b.name)) }))
      .filter((g) => g.items.length > 0)
  }, [recipes, filter, query])

  return (
    <>
      <PageHeader
        back
        title="Recipes"
        subtitle={`${recipes.length} dishes`}
        action={
          <Link to="/recipes/new" className="flex min-h-11 items-center gap-1.5 rounded-full bg-leaf px-4 text-[15px] font-semibold text-white">
            <Plus size={18} /> Add
          </Link>
        }
      />
      <div className="space-y-3 px-4 pb-5">
        <div className="relative">
          <Search size={18} className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-muted" />
          <input type="search" placeholder="Search recipes" className="pl-10" value={query} onChange={(e) => setQuery(e.target.value)} />
        </div>
        <div className="no-scrollbar -mx-4 flex gap-2 overflow-x-auto px-4 pb-1">
          {FILTERS.map((f) => (
            <Chip key={f.id} active={filter === f.id} onClick={() => setFilter(f.id)}>{f.label}</Chip>
          ))}
        </div>
      </div>

      {groups.length === 0 && <p className="px-5 text-muted">No recipes match. Clear the search or add a new recipe.</p>}
      {groups.map((g) => (
        <Section key={g.category} title={CATEGORY_LABELS[g.category]}>
          <Panel>
            {g.items.map((r) => (
              <Link key={r.id} to={`/recipes/${r.id}`} className="flex items-center gap-3 px-4 py-3 active:bg-leaf-soft">
                <span className="min-w-0 flex-1 truncate">{r.name}</span>
                {r.status === 'favourite' && <Star size={15} className="fill-turmeric text-turmeric" aria-label="Favourite" />}
                {r.status === 'want_to_try' && <span className="text-[12px] font-semibold text-muted">to try</span>}
                {r.diet === 'egg' && <span className="size-2 rounded-full bg-turmeric" aria-label="Contains egg" />}
                <span className="w-12 text-right text-sm text-muted">{r.protein_g} g</span>
              </Link>
            ))}
          </Panel>
        </Section>
      ))}
    </>
  )
}
