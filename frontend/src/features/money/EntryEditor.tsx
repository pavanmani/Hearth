import { useMemo, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useNavigate, useParams, useSearchParams } from 'react-router'
import { Button, Chip, Field, PageHeader, Segmented } from '../../components/ui'
import { showToast } from '../../components/Toast'
import { todayISO } from '../../lib/dates'
import { isDemo } from '../../lib/db'
import { reportError } from '../../lib/errors'
import { moneyApi, useMoneyQuery, useMoneyWrite } from './api'
import { AmountInput, CategorySelect, Loading, NeedsServer, Sheet, TagInput } from './parts'
import { formatRupees } from './format'
import type { AccountView, EntryInput, EntryType, EntryView } from './types'

// The last account used, so quick add starts there. Fixed 'planner:' prefix, like the demo data keys.
const LAST_ACCOUNT = 'planner:money-last-account'

const TYPE_OPTIONS: { value: EntryType; label: string }[] = [
  { value: 'expense', label: 'Spent' },
  { value: 'income', label: 'Received' },
  { value: 'transfer', label: 'Transfer' },
]
const INVEST_OPTIONS: { value: EntryType; label: string }[] = [
  { value: 'invest', label: 'Invest' },
  { value: 'redeem', label: 'Redeem' },
]

function blank(preset?: Partial<EntryInput>): EntryInput {
  return {
    date: todayISO(),
    type: 'expense',
    amount_paise: 0,
    account_id: localStorage.getItem(LAST_ACCOUNT) ?? '',
    to_account_id: null,
    holding_id: null,
    category_id: null,
    tags: [],
    payee: null,
    note: null,
    ...preset,
  }
}

function fromEntry(e: EntryView): EntryInput {
  return {
    date: e.date, type: e.type, amount_paise: e.amount_paise, account_id: e.account_id, to_account_id: e.to_account_id,
    holding_id: e.holding_id, category_id: e.category_id, tags: e.tags, payee: e.payee, note: e.note,
  }
}

const accountLabel = (a: AccountView) => `${a.name}${a.last4 ? ` ··${a.last4}` : ''}`

/** The entry form, used by quick add and by the edit page. The server validates everything again. */
export function EntryEditor({ initial, preset, onDone, allowAnother }: {
  initial?: EntryView
  preset?: Partial<EntryInput>
  onDone: (saved: EntryView | null) => void
  allowAnother?: boolean
}) {
  const accounts = useMoneyQuery(['accounts'], moneyApi.accounts).data
  const categories = useMoneyQuery(['categories'], moneyApi.categories).data
  const tags = useMoneyQuery(['tags'], moneyApi.tags).data
  const holdings = useMoneyQuery(['holdings'], moneyApi.holdings).data
  const recent = useMoneyQuery(['transactions', 'recent'], () => moneyApi.entries({}, 0, 40)).data
  const write = useMoneyWrite()
  const [form, setForm] = useState<EntryInput>(() => (initial ? fromEntry(initial) : blank(preset)))
  const [amount, setAmount] = useState<number | null>(initial ? Math.abs(initial.amount_paise) : preset?.amount_paise || null)
  const set = <K extends keyof EntryInput>(k: K, v: EntryInput[K]) => setForm((f) => ({ ...f, [k]: v }))

  const isAdjustment = form.type === 'adjustment'
  const investing = form.type === 'invest' || form.type === 'redeem'
  const usable = (accounts ?? []).filter((a) => !a.archived || a.id === form.account_id || a.id === form.to_account_id)
  const account = usable.find((a) => a.id === form.account_id) ?? (!initial ? usable[0] : undefined)
  const kind = form.type === 'income' ? 'income' : 'expense'

  // Recently used categories of this kind, as one-tap chips (display convenience only).
  const recentCategories = useMemo(() => {
    const byId = new Map((categories ?? []).flatMap((c) => [c, ...c.children]).map((c) => [c.id, c]))
    const seen: { id: string; name: string }[] = []
    for (const day of recent?.days ?? [])
      for (const e of day.entries) {
        const c = e.category_id ? byId.get(e.category_id) : undefined
        if (c && c.kind === kind && !c.archived && !seen.some((s) => s.id === c.id)) seen.push({ id: c.id, name: c.name })
      }
    return seen.slice(0, 6)
  }, [recent, categories, kind])

  if (!accounts || !categories) return <Loading />
  if (usable.length === 0)
    return <p className="px-5 pb-6 text-muted">Add an account first (Money › Accounts), then log entries against it.</p>

  async function save(e: { preventDefault(): void }, another = false) {
    e.preventDefault()
    if (!amount) return
    const body: EntryInput = {
      ...form,
      account_id: account!.id,
      amount_paise: isAdjustment && initial && initial.amount_paise < 0 ? -amount : amount,
      to_account_id: form.type === 'transfer' ? form.to_account_id : null,
      holding_id: investing ? form.holding_id : null,
      category_id: form.type === 'transfer' || investing ? null : form.category_id,
      payee: form.payee?.trim() || null,
      note: form.note?.trim() || null,
    }
    const saved = await write.run(() => (initial ? moneyApi.updateEntry(initial.id, body) : moneyApi.createEntry(body)))
    if (!saved) return
    localStorage.setItem(LAST_ACCOUNT, body.account_id)
    if (another) {
      showToast(`Saved ${formatRupees(saved.amount_paise)}`)
      setForm(blank({ type: form.type, account_id: body.account_id, date: form.date }))
      setAmount(null)
    } else onDone(saved)
  }

  return (
    <form onSubmit={(e) => save(e)} className="space-y-5 px-5 pb-6">
      {!isAdjustment && (
        <Segmented
          label="Type"
          value={form.type}
          options={investing ? INVEST_OPTIONS : TYPE_OPTIONS}
          onChange={(t) => setForm((f) => ({ ...f, type: t, category_id: null }))}
        />
      )}
      {isAdjustment && <p className="text-[15px] text-muted">A balance adjustment from reconciling. You can change its amount, date or note.</p>}

      <Field label="Amount">
        <AmountInput large autoFocus={!initial} required value={amount} onChange={setAmount} />
      </Field>

      {!investing && !isAdjustment && (form.type !== 'transfer') && (
        <Field label="Category">
          {recentCategories.length > 0 && (
            <div className="no-scrollbar mb-2 flex gap-2 overflow-x-auto">
              {recentCategories.map((c) => (
                <Chip key={c.id} active={form.category_id === c.id} onClick={() => set('category_id', form.category_id === c.id ? null : c.id)}>
                  {c.name}
                </Chip>
              ))}
            </div>
          )}
          <CategorySelect categories={categories} kind={kind} value={form.category_id} onChange={(v) => set('category_id', v)} />
        </Field>
      )}
      {isAdjustment && (
        <Field label="Category" hint="Only adjustments with a category count as spending (for example loan interest).">
          <CategorySelect categories={categories} kind="expense" value={form.category_id} onChange={(v) => set('category_id', v)} />
        </Field>
      )}

      {investing && (
        <Field label="Investment">
          <select required value={form.holding_id ?? ''} onChange={(e) => set('holding_id', e.target.value || null)}>
            <option value="">Choose…</option>
            {(holdings?.holdings ?? []).filter((h) => !h.archived || h.id === form.holding_id).map((h) => (
              <option key={h.id} value={h.id}>{h.name}</option>
            ))}
          </select>
        </Field>
      )}

      <div className={form.type === 'transfer' ? 'grid grid-cols-2 gap-3' : ''}>
        <Field label={form.type === 'income' || form.type === 'redeem' ? 'Into' : 'From'}>
          <select value={account?.id ?? ''} disabled={isAdjustment} onChange={(e) => set('account_id', e.target.value)}>
            {usable.map((a) => <option key={a.id} value={a.id}>{accountLabel(a)}</option>)}
          </select>
        </Field>
        {form.type === 'transfer' && (
          <Field label="To">
            <select required value={form.to_account_id ?? ''} onChange={(e) => set('to_account_id', e.target.value || null)}>
              <option value="">Choose…</option>
              {usable.filter((a) => a.id !== account?.id).map((a) => <option key={a.id} value={a.id}>{accountLabel(a)}</option>)}
            </select>
          </Field>
        )}
      </div>

      <div className="grid grid-cols-2 gap-3">
        <Field label="Date">
          <input type="date" required value={form.date} max={todayISO()} onChange={(e) => set('date', e.target.value)} />
        </Field>
        {!isAdjustment && (
          <Field label={form.type === 'income' ? 'From whom' : 'Paid to'}>
            <input value={form.payee ?? ''} onChange={(e) => set('payee', e.target.value)} placeholder="Optional" />
          </Field>
        )}
      </div>

      {!isAdjustment && (
        <Field label="Tags">
          <TagInput value={form.tags} onChange={(t) => set('tags', t)} suggestions={(tags ?? []).map((t) => t.tag)} />
        </Field>
      )}

      <Field label="Note">
        <input value={form.note ?? ''} onChange={(e) => set('note', e.target.value)} placeholder="Optional" />
      </Field>

      <div className="flex gap-3 pt-1">
        <Button type="submit" className="flex-1" disabled={!amount || write.pending}>{initial ? 'Save changes' : 'Save'}</Button>
        {allowAnother && !initial && (
          <Button type="button" variant="secondary" disabled={!amount || write.pending} onClick={(e) => save(e, true)}>
            Save and add another
          </Button>
        )}
      </div>
    </form>
  )
}

/** The floating + button's sheet. */
export function QuickAdd({ onClose, preset }: { onClose: () => void; preset?: Partial<EntryInput> }) {
  const qc = useQueryClient()
  const undo = (id: string) =>
    moneyApi.deleteEntry(id).then(() => qc.invalidateQueries({ queryKey: ['money'] })).catch(reportError)
  return (
    <Sheet title="Add an entry" onClose={onClose}>
      <EntryEditor
        preset={preset}
        allowAnother
        onDone={(saved) => {
          if (saved) showToast(`Saved ${formatRupees(saved.amount_paise)}`, () => void undo(saved.id))
          onClose()
        }}
      />
    </Sheet>
  )
}

/** /money/tx/:id — edit (or delete) one entry; /money/tx/new?type=invest&holding=… starts a new one. */
export function EntryPage() {
  const { id } = useParams()
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const isNew = id === 'new'
  const entry = useMoneyQuery(['transaction', id], () => moneyApi.entry(id!), !isNew && !isDemo)
  const write = useMoneyWrite()
  if (isDemo) return <NeedsServer />
  if (!isNew && entry.isError) return <PageHeader back title="Entry not found" />
  if (!isNew && !entry.data) return <Loading />

  const preset: Partial<EntryInput> = {}
  const type = params.get('type') as EntryType | null
  if (type) preset.type = type
  if (params.get('holding')) preset.holding_id = params.get('holding')
  if (params.get('account')) preset.account_id = params.get('account')!

  async function remove() {
    if (!confirm('Delete this entry? Balances will change.')) return
    if (await write.run(() => moneyApi.deleteEntry(id!)) !== undefined) navigate(-1)
  }

  return (
    <>
      <PageHeader back title={isNew ? 'New entry' : 'Edit entry'} subtitle={entry.data?.status === 'unconfirmed' ? 'Auto-posted: saving confirms it.' : undefined} />
      <EntryEditor initial={entry.data} preset={preset} onDone={() => navigate(-1)} />
      {!isNew && (
        <div className="px-5 pb-8">
          <Button variant="danger" className="w-full" onClick={remove}>Delete entry</Button>
        </div>
      )}
    </>
  )
}
