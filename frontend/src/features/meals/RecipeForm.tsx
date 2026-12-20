import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import { ExternalLink } from 'lucide-react'
import { Button, Field, PageHeader, Segmented } from '../../components/ui'
import { useRows, useWrite } from '../../lib/queries'
import type { New } from '../../lib/db'
import { CATEGORY_LABELS, type Category, type Recipe } from '../../lib/types'

const EMPTY: New<Recipe> = { name: '', role: 'main', diet: 'veg', category: 'curry', protein_g: 0, status: 'regular', source_url: null, notes: null }

export function RecipeForm() {
  const { id } = useParams()
  const isNew = id === 'new'
  const navigate = useNavigate()
  const recipes = useRows('recipes').data
  const write = useWrite('recipes')
  const existing = recipes?.find((r) => r.id === id)
  const [form, setForm] = useState<New<Recipe>>(EMPTY)

  useEffect(() => {
    if (existing) {
      const { id: _id, created_at: _c, ...rest } = existing
      setForm(rest)
    }
  }, [existing])

  if (!isNew && recipes && !existing) return <PageHeader back title="Recipe not found" />

  const set = <K extends keyof New<Recipe>>(k: K, v: New<Recipe>[K]) => setForm((f) => ({ ...f, [k]: v }))

  async function save(e: FormEvent) {
    e.preventDefault()
    const clean = { ...form, name: form.name.trim(), source_url: form.source_url?.trim() || null, notes: form.notes?.trim() || null }
    if (isNew) await write.insert([clean])
    else await write.update(id!, clean)
    navigate(-1)
  }

  async function remove() {
    if (!confirm(`Delete ${form.name}? Past lunch plans will lose this dish.`)) return
    await write.remove(id!)
    navigate(-1)
  }

  return (
    <>
      <PageHeader back title={isNew ? 'New recipe' : 'Edit recipe'} />
      <form onSubmit={save} className="space-y-5 px-5 pb-8">
        <Field label="Name">
          <input required value={form.name} onChange={(e) => set('name', e.target.value)} placeholder="e.g. Gongura pappu" />
        </Field>
        <Field label="Used as">
          <Segmented label="Used as" value={form.role} onChange={(v) => { set('role', v); if (v === 'side') set('category', 'side') }} options={[{ value: 'main', label: 'Main dish' }, { value: 'side', label: 'Side' }]} />
        </Field>
        <Field label="Contains egg?">
          <Segmented label="Contains egg" value={form.diet} onChange={(v) => set('diet', v)} options={[{ value: 'veg', label: 'Vegetarian' }, { value: 'egg', label: 'Has egg' }]} />
        </Field>
        <Field label="Category">
          <select value={form.category} onChange={(e) => set('category', e.target.value as Category)}>
            {(Object.keys(CATEGORY_LABELS) as Category[]).map((c) => (
              <option key={c} value={c}>{CATEGORY_LABELS[c]}</option>
            ))}
          </select>
        </Field>
        <Field label="Protein per serving (g)" hint="A rough estimate is fine. It drives the protein meter and side suggestions.">
          <input type="number" inputMode="numeric" min={0} max={200} value={form.protein_g} onChange={(e) => set('protein_g', Number(e.target.value) || 0)} />
        </Field>
        <Field label="Status">
          <Segmented label="Status" value={form.status} onChange={(v) => set('status', v)} options={[{ value: 'favourite', label: 'Favourite' }, { value: 'regular', label: 'Regular' }, { value: 'want_to_try', label: 'Want to try' }]} />
        </Field>
        <Field label="Recipe link" hint="Paste an Instagram reel or any recipe page.">
          <input type="url" inputMode="url" placeholder="https://" value={form.source_url ?? ''} onChange={(e) => set('source_url', e.target.value)} />
        </Field>
        {form.source_url?.startsWith('http') && (
          <a href={form.source_url} target="_blank" rel="noreferrer" className="-mt-3 inline-flex items-center gap-1 text-sm font-semibold text-leaf">
            Open link <ExternalLink size={14} />
          </a>
        )}
        <Field label="Notes and ingredients">
          <textarea rows={5} value={form.notes ?? ''} onChange={(e) => set('notes', e.target.value)} />
        </Field>
        <div className="flex gap-3 pt-2">
          <Button type="submit" className="flex-1">{isNew ? 'Add recipe' : 'Save changes'}</Button>
          {!isNew && <Button type="button" variant="danger" onClick={remove}>Delete</Button>}
        </div>
      </form>
    </>
  )
}
