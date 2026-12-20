import { useState } from 'react'
import { ArrowDown, ArrowUp, Plus } from 'lucide-react'
import { Button, Field, PageHeader, Panel, Section, Segmented, cx } from '../../components/ui'
import { showToast } from '../../components/Toast'
import { isDemo } from '../../lib/db'
import { moneyApi, useMoneyQuery, useMoneyWrite } from './api'
import { Loading, NeedsServer, Sheet } from './parts'
import type { CategoryInput, CategoryView } from './types'

type Editing = { category?: CategoryView; parentId: string | null; kind: 'expense' | 'income' }

export function CategoriesPage() {
  const all = useMoneyQuery(['categories'], moneyApi.categories, !isDemo).data
  const write = useMoneyWrite()
  const [kind, setKind] = useState<'expense' | 'income'>('expense')
  const [editing, setEditing] = useState<Editing | null>(null)
  const [showArchived, setShowArchived] = useState(false)
  if (isDemo) return <NeedsServer />
  if (!all) return <Loading />

  const tops = all.filter((c) => c.kind === kind && (showArchived || !c.archived))
  const input = (c: CategoryView, changes: Partial<CategoryInput> = {}): CategoryInput => ({
    name: c.name, kind: c.kind, parent_id: c.parent_id, archived: c.archived, sort_order: c.sort_order, ...changes,
  })

  /** Swaps the sort order with the neighbour (the server keeps the order). */
  async function move(list: CategoryView[], index: number, by: -1 | 1) {
    const a = list[index]
    const b = list[index + by]
    if (!b) return
    const [orderA, orderB] = a.sort_order === b.sort_order ? [b.sort_order + by, a.sort_order] : [b.sort_order, a.sort_order]
    await write.run(async () => {
      await moneyApi.updateCategory(a.id, input(a, { sort_order: orderA }))
      await moneyApi.updateCategory(b.id, input(b, { sort_order: orderB }))
    })
  }

  const row = (c: CategoryView, list: CategoryView[], i: number, sub = false) => (
    <div key={c.id} className={cx('flex items-center gap-1 py-1 pr-2', sub ? 'pl-9' : 'pl-4')}>
      <button className="min-h-11 min-w-0 flex-1 text-left" onClick={() => setEditing({ category: c, parentId: c.parent_id, kind: c.kind })}>
        <span className={cx('truncate', c.archived && 'text-muted line-through', !sub && 'font-semibold')}>{c.name}</span>
        {c.entry_count > 0 && <span className="ml-2 text-[13px] text-muted">{c.entry_count}</span>}
      </button>
      <button aria-label={`Move ${c.name} up`} disabled={i === 0} onClick={() => move(list, i, -1)} className="grid size-11 place-items-center text-muted disabled:opacity-25"><ArrowUp size={18} /></button>
      <button aria-label={`Move ${c.name} down`} disabled={i === list.length - 1} onClick={() => move(list, i, 1)} className="grid size-11 place-items-center text-muted disabled:opacity-25"><ArrowDown size={18} /></button>
    </div>
  )

  return (
    <>
      <PageHeader back title="Categories" subtitle="Tap one to rename, move or archive it." />
      <div className="mb-4 px-4">
        <Segmented label="Kind" value={kind} onChange={setKind} options={[{ value: 'expense', label: 'Spending' }, { value: 'income', label: 'Income' }]} />
      </div>
      {tops.map((c, i) => {
        const subs = c.children.filter((s) => showArchived || !s.archived)
        return (
          <Section key={c.id} className="pb-3">
            <Panel>
              {row(c, tops, i)}
              {subs.map((s, j) => row(s, subs, j, true))}
              {!c.archived && (
                <button onClick={() => setEditing({ parentId: c.id, kind })} className="flex min-h-11 w-full items-center gap-2 pl-9 text-[15px] font-semibold text-leaf">
                  <Plus size={16} /> Subcategory
                </button>
              )}
            </Panel>
          </Section>
        )
      })}
      <div className="flex flex-col gap-2 px-4 pb-8">
        <Button onClick={() => setEditing({ parentId: null, kind })}><Plus size={18} /> Add a category</Button>
        <Button variant="ghost" onClick={() => setShowArchived((v) => !v)}>{showArchived ? 'Hide archived' : 'Show archived'}</Button>
      </div>
      {editing && <CategorySheet editing={editing} all={all} onClose={() => setEditing(null)} />}
    </>
  )
}

function CategorySheet({ editing, all, onClose }: { editing: Editing; all: CategoryView[]; onClose: () => void }) {
  const write = useMoneyWrite()
  const c = editing.category
  const [name, setName] = useState(c?.name ?? '')
  const [parentId, setParentId] = useState<string | null>(editing.parentId)
  const [archived, setArchived] = useState(c?.archived ?? false)
  const parents = all.filter((p) => p.kind === editing.kind && p.id !== c?.id && !p.archived)
  const canHaveParent = !c || c.children.length === 0

  async function save() {
    const body: CategoryInput = { name, kind: editing.kind, parent_id: parentId, archived, sort_order: c?.sort_order }
    const saved = await write.run(() => (c ? moneyApi.updateCategory(c.id, body) : moneyApi.createCategory(body)))
    if (saved) onClose()
  }

  async function remove() {
    const r = await write.run(() => moneyApi.deleteCategory(c!.id))
    if (!r) return
    showToast(r.archived ? `${c!.name} archived: entries still use it` : `${c!.name} deleted`)
    onClose()
  }

  return (
    <Sheet title={c ? 'Edit category' : parentId ? 'New subcategory' : 'New category'} onClose={onClose}>
      <form onSubmit={(e) => { e.preventDefault(); void save() }} className="space-y-5 px-5 pb-6">
        <Field label="Name">
          <input required autoFocus value={name} onChange={(e) => setName(e.target.value)} />
        </Field>
        {canHaveParent && (
          <Field label="Inside" hint="Subcategories go one level deep.">
            <select value={parentId ?? ''} onChange={(e) => setParentId(e.target.value || null)}>
              <option value="">Top level</option>
              {parents.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
            </select>
          </Field>
        )}
        {c && (
          <Field label="Status" hint="Archived categories keep their history but aren't offered for new entries.">
            <Segmented label="Archived" value={archived ? 'archived' : 'active'} onChange={(v) => setArchived(v === 'archived')}
              options={[{ value: 'active', label: 'In use' }, { value: 'archived', label: 'Archived' }]} />
          </Field>
        )}
        <div className="flex gap-3">
          <Button type="submit" className="flex-1" disabled={!name.trim() || write.pending}>Save</Button>
          {c && <Button type="button" variant="danger" onClick={remove}>Delete</Button>}
        </div>
      </form>
    </Sheet>
  )
}
