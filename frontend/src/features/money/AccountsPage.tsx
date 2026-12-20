import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { Plus } from 'lucide-react'
import { Button, Field, PageHeader, Panel, Section, Segmented, cx } from '../../components/ui'
import { showToast } from '../../components/Toast'
import { fmt, todayISO } from '../../lib/dates'
import { isDemo } from '../../lib/db'
import { moneyApi, moneyKey, useMoneyQuery, useMoneyWrite } from './api'
import { AmountInput, Loading, MoneyPage, NeedsServer, Sheet } from './parts'
import { EntryRow } from './ActivityPage'
import { OccurrenceRow } from './BillsPage'
import { formatRupees } from './format'
import { ACCOUNT_KIND_LABELS, type AccountInput, type AccountKind, type AccountView } from './types'

const GROUPS: { title: string; kinds: AccountKind[] }[] = [
  { title: 'Bank and cash', kinds: ['bank', 'cash', 'wallet'] },
  { title: 'Credit cards', kinds: ['card'] },
  { title: 'Loans', kinds: ['loan'] },
]

const liability = (k: AccountKind) => k === 'card' || k === 'loan'

export function AccountRow({ a }: { a: AccountView }) {
  const s = a.statement
  return (
    <Link to={`/money/accounts/${a.id}`} className="block px-4 py-3">
      <div className="flex items-center gap-3">
        <div className="min-w-0 flex-1">
          <p className="truncate">{a.name}{a.last4 && <span className="text-muted"> ··{a.last4}</span>}</p>
          <p className="truncate text-[13px] text-muted">
            {s && s.amount_due_paise > 0 && s.due_date
              ? `${formatRupees(s.amount_due_paise)} due ${fmt(s.due_date, 'd MMM')}`
              : a.institution ?? ACCOUNT_KIND_LABELS[a.kind]}
          </p>
        </div>
        <div className="shrink-0 text-right">
          {liability(a.kind) ? (
            <>
              <p className="font-semibold tabular-nums">{formatRupees(a.owed_paise ?? 0)}</p>
              <p className="text-[12px] text-muted">owed</p>
            </>
          ) : (
            <p className={cx('font-semibold tabular-nums', a.balance_paise < 0 && 'text-chili')}>{formatRupees(a.balance_paise)}</p>
          )}
        </div>
      </div>
      {a.kind === 'card' && s?.utilisation != null && (
        <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-leaf-soft" aria-label={`${Math.round(s.utilisation * 100)}% of the limit used`}>
          <div className={cx('h-full rounded-full', s.utilisation > 0.75 ? 'bg-chili' : s.utilisation > 0.3 ? 'bg-turmeric' : 'bg-leaf')}
            style={{ width: `${Math.min(100, s.utilisation * 100)}%` }} />
        </div>
      )}
    </Link>
  )
}

export function AccountsPage() {
  const accounts = useMoneyQuery(['accounts'], moneyApi.accounts).data
  const [showArchived, setShowArchived] = useState(false)
  const live = accounts?.filter((a) => !a.archived) ?? []
  const archived = accounts?.filter((a) => a.archived) ?? []
  return (
    <MoneyPage
      title="Accounts"
      action={<Link to="/money/accounts/new" className="flex min-h-11 items-center gap-1 rounded-full bg-surface px-4 text-[15px] font-semibold text-leaf"><Plus size={18} /> Add</Link>}
    >
      {!accounts ? <Loading /> : live.length === 0 ? (
        <p className="mx-4 rounded-2xl bg-surface px-5 py-4 text-muted">
          Start with your bank accounts, cash, cards and loans, each with today's balance. Everything you log then keeps them up to date.
        </p>
      ) : (
        GROUPS.map((g) => {
          const list = live.filter((a) => g.kinds.includes(a.kind))
          return list.length === 0 ? null : (
            <Section key={g.title} title={g.title}>
              <Panel>{list.map((a) => <AccountRow key={a.id} a={a} />)}</Panel>
            </Section>
          )
        })
      )}
      {archived.length > 0 && (
        <Section title={<button onClick={() => setShowArchived((v) => !v)} className="min-h-11">{showArchived ? 'Hide' : 'Show'} archived ({archived.length})</button>}>
          {showArchived && <Panel>{archived.map((a) => <AccountRow key={a.id} a={a} />)}</Panel>}
        </Section>
      )}
    </MoneyPage>
  )
}

/** /money/accounts/:id — balance, reconcile, card statement and bill, and this account's entries. */
export function AccountPage() {
  const { id } = useParams()
  const account = useMoneyQuery(['account', id], () => moneyApi.account(id!), !isDemo)
  const entries = useQuery({ queryKey: moneyKey('transactions', { account_id: id }), queryFn: () => moneyApi.entries({ account_id: id }, 0, 30), enabled: !isDemo })
  const bills = useMoneyQuery(['bills'], moneyApi.bills, !isDemo).data
  const recurring = useMoneyQuery(['recurring'], moneyApi.recurringList, !isDemo).data
  const [reconciling, setReconciling] = useState(false)
  if (isDemo) return <NeedsServer />
  if (account.isError) return <PageHeader back title="Account not found" />
  const a = account.data
  if (!a) return <Loading />

  const owes = liability(a.kind)
  const s = a.statement
  const cardBill = recurring?.find((r) => r.to_account_id === a.id && r.active)
  const billOccurrences = bills
    ? [...bills.overdue, ...bills.unconfirmed, ...bills.this_week, ...bills.later_this_month].filter((o) => o.recurring_id === cardBill?.id)
    : []

  return (
    <>
      <PageHeader
        back
        title={a.name}
        subtitle={[ACCOUNT_KIND_LABELS[a.kind], a.institution, a.last4 && `··${a.last4}`, a.archived && 'archived'].filter(Boolean).join(' · ')}
        action={<Link to={`/money/accounts/${a.id}/edit`} className="flex min-h-11 items-center rounded-full bg-surface px-4 text-[15px] font-semibold text-leaf">Edit</Link>}
      />
      <section className="mx-4 mb-6 rounded-3xl bg-leaf-soft px-5 py-5">
        <p className="text-[15px] font-semibold text-muted">{owes ? 'You owe' : 'Balance'}</p>
        <p className={cx('font-serif text-[36px] leading-tight tabular-nums', !owes && a.balance_paise < 0 && 'text-chili')}>
          {formatRupees(owes ? a.owed_paise ?? 0 : a.balance_paise)}
        </p>
        {s && (
          <div className="mt-3 space-y-1 text-[15px]">
            <p>
              Statement {fmt(s.statement_date, 'd MMM')}: <b>{formatRupees(s.statement_paise)}</b>
              {s.estimated && <span className="text-muted"> (estimated: card added after it closed)</span>}
            </p>
            <p>{s.amount_due_paise > 0 ? <>Still due: <b>{formatRupees(s.amount_due_paise)}</b>{s.due_date && ` by ${fmt(s.due_date, 'd MMM')}`}</> : 'Statement paid in full.'}</p>
            {s.available_paise != null && <p className="text-muted">Available: {formatRupees(s.available_paise)} of {formatRupees(a.credit_limit_paise!)}</p>}
          </div>
        )}
        <div className="mt-4 flex flex-wrap gap-2">
          <Button variant="secondary" onClick={() => setReconciling(true)}>Reconcile</Button>
          {a.kind === 'card' && !cardBill && a.due_day && (
            <Link to={`/money/recurring/new?type=transfer&to=${a.id}`} className="flex min-h-11 items-center rounded-full px-4 text-[15px] font-semibold text-leaf">Add its monthly bill</Link>
          )}
          {(a.kind === 'card' || a.kind === 'loan') && (
            <Link to={`/money/tx/new?type=transfer`} className="flex min-h-11 items-center rounded-full px-4 text-[15px] font-semibold text-leaf">Pay something now</Link>
          )}
        </div>
      </section>

      {billOccurrences.length > 0 && (
        <Section title="Bill">
          <Panel>{billOccurrences.map((o) => <OccurrenceRow key={o.due_date} o={o} today={todayISO()} />)}</Panel>
        </Section>
      )}

      <Section title="Recent entries" action={<Link to={`/money/activity?account_id=${a.id}`} className="text-sm font-semibold text-leaf">All</Link>}>
        {entries.data && entries.data.total === 0 ? (
          <p className="px-1 text-muted">Nothing yet since {fmt(a.opening_date, 'd MMM yyyy')}.</p>
        ) : (
          <Panel>{entries.data?.days.flatMap((d) => d.entries).map((e) => <EntryRow key={e.id} e={e} showDate />)}</Panel>
        )}
      </Section>
      <p className="px-5 pb-8 text-[13px] text-muted">
        Opening {owes ? 'amount owed' : 'balance'} {formatRupees(a.opening_amount_paise)} on {fmt(a.opening_date, 'd MMM yyyy')}.
      </p>
      {reconciling && <ReconcileSheet a={a} onClose={() => setReconciling(false)} />}
    </>
  )
}

function ReconcileSheet({ a, onClose }: { a: AccountView; onClose: () => void }) {
  const owes = liability(a.kind)
  const write = useMoneyWrite()
  const [actual, setActual] = useState<number | null>(owes ? a.owed_paise : a.balance_paise >= 0 ? a.balance_paise : null)
  async function save() {
    if (actual == null) return
    const r = await write.run(() => moneyApi.reconcile(a.id, actual))
    if (!r) return
    showToast(r.adjustment ? `Adjusted by ${formatRupees(r.adjustment.amount_paise)}` : 'Already matches')
    onClose()
  }
  return (
    <Sheet title="Reconcile" onClose={onClose}>
      <div className="space-y-5 px-5 pb-6">
        <p className="text-[15px] text-muted">
          Hearth says {owes ? 'you owe' : 'the balance is'} <b>{formatRupees(owes ? a.owed_paise ?? 0 : a.balance_paise)}</b>. Type what the
          {a.kind === 'loan' ? ' lender' : a.kind === 'card' ? ' card app' : ' bank'} shows; the difference is recorded as an adjustment
          {a.kind === 'loan' ? ' (owing more counts as loan interest).' : '.'}
        </p>
        <Field label={owes ? 'Actual amount owed' : 'Actual balance'}>
          <AmountInput large autoFocus value={actual} onChange={setActual} />
        </Field>
        <Button className="w-full" onClick={save} disabled={actual == null || write.pending}>Save</Button>
      </div>
    </Sheet>
  )
}

const BLANK: AccountInput = {
  name: '', kind: 'bank', institution: null, last4: null, opening_amount_paise: 0, opening_date: todayISO(),
  credit_limit_paise: null, statement_day: null, due_day: null, archived: false, sort_order: 0, notes: null,
}

/** /money/accounts/new and /money/accounts/:id/edit */
export function AccountForm() {
  const { id } = useParams()
  const isNew = !id
  const navigate = useNavigate()
  const existing = useMoneyQuery(['account', id], () => moneyApi.account(id!), !isNew && !isDemo).data
  const accounts = useMoneyQuery(['accounts'], moneyApi.accounts, !isDemo).data ?? []
  const write = useMoneyWrite()
  const [form, setForm] = useState<AccountInput>(BLANK)
  const [billFrom, setBillFrom] = useState<string>('')

  useEffect(() => {
    if (existing) {
      const { id: _i, balance_paise: _b, owed_paise: _o, statement: _s, ...rest } = existing
      setForm(rest)
    }
  }, [existing])
  const banks = accounts.filter((a) => a.kind === 'bank' && !a.archived)
  const firstBank = banks[0]?.id
  useEffect(() => setBillFrom((b) => b || firstBank || ''), [firstBank])

  if (isDemo) return <NeedsServer />
  if (!isNew && !existing) return <Loading />
  const set = <K extends keyof AccountInput>(k: K, v: AccountInput[K]) => setForm((f) => ({ ...f, [k]: v }))
  const card = form.kind === 'card'
  const owes = liability(form.kind)

  async function save(e: FormEvent) {
    e.preventDefault()
    const body = {
      ...form,
      institution: form.institution?.trim() || null,
      last4: form.last4?.trim() || null,
      notes: form.notes?.trim() || null,
      ...(card ? {} : { credit_limit_paise: null, statement_day: null, due_day: null }),
      ...(isNew && card && form.due_day && billFrom ? { create_bill_from_account_id: billFrom } : {}),
    }
    const saved = await write.run(() => (isNew ? moneyApi.createAccount(body) : moneyApi.updateAccount(id!, body)))
    if (!saved) return
    if (isNew) navigate(`/money/accounts/${saved.id}`, { replace: true })
    else navigate(-1)
  }

  async function remove() {
    if (!confirm(`Delete "${form.name}"? If it has entries it's archived instead, keeping its history.`)) return
    const r = await write.run(() => moneyApi.deleteAccount(id!))
    if (!r) return
    showToast(r.archived ? `${form.name} archived (it has entries)` : `${form.name} deleted`)
    navigate('/money/accounts', { replace: true })
  }

  const days = Array.from({ length: 31 }, (_, i) => i + 1)
  return (
    <>
      <PageHeader back title={isNew ? 'New account' : `Edit ${existing?.name}`} />
      <form onSubmit={save} className="space-y-5 px-5 pb-8">
        <Field label="Kind">
          <select value={form.kind} onChange={(e) => set('kind', e.target.value as AccountKind)} disabled={!isNew}>
            {Object.entries(ACCOUNT_KIND_LABELS).map(([k, l]) => <option key={k} value={k}>{l}</option>)}
          </select>
        </Field>
        <Field label="Name">
          <input required value={form.name} onChange={(e) => set('name', e.target.value)} placeholder={card ? 'e.g. HDFC Millennia' : form.kind === 'loan' ? 'e.g. Home loan' : 'e.g. SBI savings'} />
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label={form.kind === 'loan' ? 'Lender' : 'Bank or app'}>
            <input value={form.institution ?? ''} onChange={(e) => set('institution', e.target.value)} />
          </Field>
          <Field label="Last 4 digits" hint="Never the full number.">
            <input inputMode="numeric" maxLength={4} pattern="\d{4}" value={form.last4 ?? ''} onChange={(e) => set('last4', e.target.value.replace(/\D/g, ''))} />
          </Field>
        </div>
        <div className="grid grid-cols-2 gap-3">
          <Field label={owes ? 'Amount owed' : 'Balance'}>
            <AmountInput value={form.opening_amount_paise} onChange={(v) => set('opening_amount_paise', v ?? 0)} />
          </Field>
          <Field label="As of">
            <input type="date" required value={form.opening_date} max={todayISO()} onChange={(e) => set('opening_date', e.target.value)} />
          </Field>
        </div>
        {card && (
          <>
            <Field label="Credit limit">
              <AmountInput value={form.credit_limit_paise} onChange={(v) => set('credit_limit_paise', v)} placeholder="Optional" />
            </Field>
            <div className="grid grid-cols-2 gap-3">
              <Field label="Statement day">
                <select value={form.statement_day ?? ''} onChange={(e) => set('statement_day', e.target.value ? Number(e.target.value) : null)}>
                  <option value="">—</option>
                  {days.map((d) => <option key={d} value={d}>{d}</option>)}
                </select>
              </Field>
              <Field label="Payment due day">
                <select value={form.due_day ?? ''} onChange={(e) => set('due_day', e.target.value ? Number(e.target.value) : null)}>
                  <option value="">—</option>
                  {days.map((d) => <option key={d} value={d}>{d}</option>)}
                </select>
              </Field>
            </div>
            {isNew && form.due_day && (
              <Field label="Add its monthly bill" hint="Shows under Bills each month with the statement amount.">
                <select value={billFrom} onChange={(e) => setBillFrom(e.target.value)}>
                  <option value="">Don't add a bill</option>
                  {banks.map((b) => <option key={b.id} value={b.id}>Paid from {b.name}</option>)}
                </select>
              </Field>
            )}
          </>
        )}
        <Field label="Notes">
          <input value={form.notes ?? ''} onChange={(e) => set('notes', e.target.value)} />
        </Field>
        {!isNew && (
          <Field label="Status">
            <Segmented label="Archived" value={form.archived ? 'archived' : 'active'} onChange={(v) => set('archived', v === 'archived')}
              options={[{ value: 'active', label: 'In use' }, { value: 'archived', label: 'Archived' }]} />
          </Field>
        )}
        <div className="flex gap-3 pt-2">
          <Button type="submit" className="flex-1" disabled={write.pending}>{isNew ? 'Add account' : 'Save changes'}</Button>
          {!isNew && <Button type="button" variant="danger" onClick={remove}>Delete</Button>}
        </div>
      </form>
    </>
  )
}

