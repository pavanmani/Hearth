import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router'
import { CalendarPlus, ExternalLink } from 'lucide-react'
import { Button, Field, PageHeader, Panel, Section, Segmented } from '../../components/ui'
import { todayISO } from '../../lib/dates'
import { isDemo } from '../../lib/db'
import { moneyApi, useMoneyQuery, useMoneyWrite } from './api'
import { AmountInput, CategorySelect, Loading, NeedsServer, TagInput } from './parts'
import { EntryRow } from './ActivityPage'
import { EVERY_LABELS, type RecurringInput, type RecurringType } from './types'

const TYPES: { value: RecurringType; label: string }[] = [
  { value: 'expense', label: 'Bill' },
  { value: 'income', label: 'Income' },
  { value: 'transfer', label: 'Card/loan' },
  { value: 'invest', label: 'SIP' },
]

const blank = (params: URLSearchParams): RecurringInput => ({
  name: '',
  type: (params.get('type') as RecurringType) ?? 'expense',
  amount_paise: null,
  account_id: '',
  to_account_id: params.get('to'),
  holding_id: params.get('holding'),
  category_id: null,
  tags: [],
  first_due: todayISO(),
  every_months: 1,
  ends_on: null,
  remind_days: 3,
  autopay: false,
  active: true,
  link: null,
  notes: null,
})

export function RecurringForm() {
  const { id } = useParams()
  const [params] = useSearchParams()
  const isNew = id === 'new'
  const navigate = useNavigate()
  const detail = useMoneyQuery(['recurring', id], () => moneyApi.recurring(id!), !isNew && !isDemo)
  const accounts = useMoneyQuery(['accounts'], moneyApi.accounts, !isDemo).data
  const categories = useMoneyQuery(['categories'], moneyApi.categories, !isDemo).data
  const holdings = useMoneyQuery(['holdings'], moneyApi.holdings, !isDemo).data
  const tags = useMoneyQuery(['tags'], moneyApi.tags, !isDemo).data
  const write = useMoneyWrite()
  const [form, setForm] = useState<RecurringInput>(() => blank(params))
  const [varies, setVaries] = useState(false)
  const item = detail.data?.item

  useEffect(() => {
    if (!item) return
    const { id: _i, account_name: _a, to_account_name: _t, holding_name: _h, category_name: _c, next_due: _n, next_status: _s, ...rest } = item
    setForm(rest)
    setVaries(rest.amount_paise == null)
  }, [item])

  if (isDemo) return <NeedsServer />
  if (!isNew && detail.isError) return <PageHeader back title="Not found" />
  if (!accounts || !categories || (!isNew && !item)) return <Loading />

  const set = <K extends keyof RecurringInput>(k: K, v: RecurringInput[K]) => setForm((f) => ({ ...f, [k]: v }))
  const usable = accounts.filter((a) => !a.archived || a.id === form.account_id || a.id === form.to_account_id)
  const from = form.account_id || usable.find((a) => a.kind === 'bank')?.id || usable[0]?.id || ''

  async function save(e: FormEvent) {
    e.preventDefault()
    const body: RecurringInput = {
      ...form,
      account_id: from,
      amount_paise: varies ? null : form.amount_paise,
      to_account_id: form.type === 'transfer' ? form.to_account_id : null,
      holding_id: form.type === 'invest' ? form.holding_id : null,
      category_id: form.type === 'expense' || form.type === 'income' ? form.category_id : null,
      link: form.link?.trim() || null,
      notes: form.notes?.trim() || null,
    }
    const saved = await write.run(() => (isNew ? moneyApi.createRecurring(body) : moneyApi.updateRecurring(id!, body)))
    if (saved) navigate(-1)
  }

  async function togglePause() {
    const saved = await write.run(() => moneyApi.updateRecurring(id!, { ...form, active: !form.active }))
    if (saved) set('active', saved.item.active)
  }

  async function remove() {
    if (!confirm(`Delete "${form.name}"? Payments already made stay in your activity.`)) return
    if (await write.run(() => moneyApi.deleteRecurring(id!)) !== undefined) navigate(-1)
  }

  return (
    <>
      <PageHeader back title={isNew ? 'New repeating item' : form.name || 'Edit'} subtitle={!isNew && !form.active ? 'Paused' : undefined} />
      <form onSubmit={save} className="space-y-5 px-5 pb-6">
        <Segmented label="Kind" value={form.type} options={TYPES} onChange={(t) => setForm((f) => ({ ...f, type: t, category_id: null }))} />
        <Field label="Name">
          <input required value={form.name} onChange={(e) => set('name', e.target.value)}
            placeholder={form.type === 'income' ? 'e.g. Salary' : form.type === 'invest' ? 'e.g. Flexi cap SIP' : form.type === 'transfer' ? 'e.g. Home loan EMI' : 'e.g. Rent'} />
        </Field>

        <Field label="Amount" hint={varies ? 'You type the amount when you pay it. Card bills suggest the statement amount.' : undefined}>
          {!varies && <AmountInput value={form.amount_paise} onChange={(v) => set('amount_paise', v)} required />}
          <label className="mt-2 flex min-h-11 items-center gap-3 text-[15px]">
            <input type="checkbox" className="size-5 w-auto accent-leaf" checked={varies} onChange={(e) => setVaries(e.target.checked)} />
            The amount varies (electricity, card bill)
          </label>
        </Field>

        <div className={form.type === 'transfer' ? 'grid grid-cols-2 gap-3' : ''}>
          <Field label={form.type === 'income' ? 'Paid into' : 'Paid from'}>
            <select value={from} onChange={(e) => set('account_id', e.target.value)}>
              {usable.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
            </select>
          </Field>
          {form.type === 'transfer' && (
            <Field label="To">
              <select required value={form.to_account_id ?? ''} onChange={(e) => set('to_account_id', e.target.value || null)}>
                <option value="">Choose…</option>
                {usable.filter((a) => a.id !== from).map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
              </select>
            </Field>
          )}
        </div>
        {form.type === 'invest' && (
          <Field label="Investment">
            <select required value={form.holding_id ?? ''} onChange={(e) => set('holding_id', e.target.value || null)}>
              <option value="">Choose…</option>
              {(holdings?.holdings ?? []).filter((h) => !h.archived || h.id === form.holding_id).map((h) => <option key={h.id} value={h.id}>{h.name}</option>)}
            </select>
          </Field>
        )}
        {(form.type === 'expense' || form.type === 'income') && (
          <Field label="Category">
            <CategorySelect categories={categories} kind={form.type} value={form.category_id} onChange={(v) => set('category_id', v)} />
          </Field>
        )}

        <div className="grid grid-cols-2 gap-3">
          <Field label={isNew ? 'First due' : 'Due from'} hint="Its day of the month repeats.">
            <input type="date" required value={form.first_due} onChange={(e) => set('first_due', e.target.value)} />
          </Field>
          <Field label="Repeats">
            <select value={form.every_months?.toString() ?? ''} onChange={(e) => set('every_months', e.target.value ? Number(e.target.value) : null)}>
              {Object.entries(EVERY_LABELS).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
            </select>
          </Field>
        </div>
        <div className="grid grid-cols-2 gap-3">
          <Field label="Ends on" hint="For an EMI's last month.">
            <input type="date" disabled={!form.every_months} value={form.ends_on ?? ''} onChange={(e) => set('ends_on', e.target.value || null)} />
          </Field>
          <Field label="Remind" hint="Days before, on Today.">
            <select value={form.remind_days} onChange={(e) => set('remind_days', Number(e.target.value))}>
              {[0, 1, 2, 3, 5, 7, 10, 14].map((d) => <option key={d} value={d}>{d === 0 ? 'On the day' : `${d} day${d > 1 ? 's' : ''}`}</option>)}
            </select>
          </Field>
        </div>

        <label className="flex min-h-11 items-start gap-3 text-[15px]">
          <input type="checkbox" className="mt-0.5 size-5 w-auto accent-leaf" checked={form.autopay} onChange={(e) => set('autopay', e.target.checked)} />
          <span>
            Autopay or auto-debit
            <span className="block text-[13px] text-muted">Hearth enters it on the due date as "to confirm", so balances stay right and a failed debit still shows.</span>
          </span>
        </label>

        <Field label="Tags">
          <TagInput value={form.tags} onChange={(t) => set('tags', t)} suggestions={(tags ?? []).map((t) => t.tag)} />
        </Field>
        <Field label="Where to pay" hint="The bank or biller's page.">
          <input type="url" value={form.link ?? ''} onChange={(e) => set('link', e.target.value)} placeholder="https://" />
        </Field>
        <Field label="Notes" hint="Consumer or account number, and so on.">
          <input value={form.notes ?? ''} onChange={(e) => set('notes', e.target.value)} />
        </Field>

        <Button type="submit" className="w-full" disabled={write.pending}>{isNew ? 'Save' : 'Save changes'}</Button>
      </form>

      {detail.data && (
        <>
          <div className="flex flex-wrap gap-2 px-5 pb-6">
            <a href={detail.data.calendar_url} target="_blank" rel="noreferrer" className="flex min-h-11 items-center gap-2 rounded-full border border-line bg-surface px-4 text-[15px] font-semibold text-leaf">
              <CalendarPlus size={18} /> Add to Google Calendar
            </a>
            {form.link && (
              <a href={form.link} target="_blank" rel="noreferrer" className="flex min-h-11 items-center gap-2 rounded-full border border-line bg-surface px-4 text-[15px] font-semibold text-leaf">
                <ExternalLink size={18} /> Pay
              </a>
            )}
          </div>
          {detail.data.history.length > 0 && (
            <Section title="History">
              <Panel>
                {detail.data.history.map((e) =>
                  e.status === 'skipped' ? (
                    <p key={e.id} className="px-4 py-3 text-muted">Skipped · due {e.due_date}</p>
                  ) : (
                    <EntryRow key={e.id} e={e} showDate />
                  ),
                )}
              </Panel>
            </Section>
          )}
          <div className="flex gap-3 px-5 pb-8">
            <Button variant="secondary" className="flex-1" onClick={togglePause}>{form.active ? 'Pause' : 'Resume'}</Button>
            <Button variant="danger" className="flex-1" onClick={remove}>Delete</Button>
          </div>
        </>
      )}
    </>
  )
}
