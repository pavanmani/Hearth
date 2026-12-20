import { useState } from 'react'
import { Link } from 'react-router'
import { Check, Plus, Repeat } from 'lucide-react'
import { Button, Field, Panel, Section, cx } from '../../components/ui'
import { showToast } from '../../components/Toast'
import { fmt, shift, todayISO } from '../../lib/dates'
import { moneyApi, useMoneyQuery, useMoneyWrite } from './api'
import { AmountInput, Loading, MoneyPage, Sheet } from './parts'
import { formatRupees } from './format'
import type { OccurrenceView } from './types'

function dueText(o: OccurrenceView, today: string) {
  const d = o.due_date
  const day = d === today ? 'today' : d === shift(today, 1) ? 'tomorrow' : d === shift(today, -1) ? 'yesterday' : fmt(d, 'd MMM')
  switch (o.status) {
    case 'overdue': return `Overdue · was due ${day}`
    case 'unconfirmed': return `Auto-posted ${day} · confirm it went through`
    case 'paid': return `${o.type === 'income' ? 'Received' : 'Paid'} ${o.paid_on ? fmt(o.paid_on, 'd MMM') : day}`
    case 'skipped': return `Skipped (due ${day})`
    default: return `Due ${day}`
  }
}

const verb = (o: OccurrenceView) => (o.type === 'income' ? 'Mark received' : o.type === 'invest' ? 'Mark invested' : 'Mark paid')

/** One occurrence with its action: a known amount is paid in one tap (with Undo); a varying one asks for the amount. */
export function OccurrenceRow({ o, today }: { o: OccurrenceView; today: string }) {
  const write = useMoneyWrite()
  const [sheet, setSheet] = useState<'pay' | 'confirm' | null>(null)
  const settled = o.status === 'paid' || o.status === 'skipped'
  const amount = o.amount_paise ?? o.suggested_amount_paise

  async function quickPay() {
    if (o.varies && !o.suggested_amount_paise) return setSheet('pay')
    const done = await write.run(() => moneyApi.pay(o.recurring_id, o.due_date))
    if (done) showToast(`${o.name}: ${formatRupees(done.amount_paise)} ${o.type === 'income' ? 'received' : 'paid'}`, () => void write.run(() => moneyApi.undo(o.recurring_id, o.due_date)))
  }

  async function confirm() {
    const done = await write.run(() => moneyApi.confirm(o.recurring_id, o.due_date))
    if (done) showToast(`${o.name} confirmed`)
  }

  async function skip() {
    const r = await write.run(() => moneyApi.skip(o.recurring_id, o.due_date))
    if (r !== undefined) showToast(`${o.name} skipped this time`, () => void write.run(() => moneyApi.undo(o.recurring_id, o.due_date)))
  }

  return (
    <div className={cx('flex items-center gap-3 px-4 py-3', o.status === 'unconfirmed' && 'flex-wrap')}>
      <Link to={`/money/recurring/${o.recurring_id}`} className="min-w-0 flex-1">
        <p className="flex items-center gap-2">
          <span className={cx('truncate', o.status === 'skipped' && 'text-muted line-through')}>{o.name}</span>
          {o.autopay && <span className="shrink-0 rounded-full bg-leaf-soft px-2 text-[12px] font-semibold text-leaf">Autopay</span>}
        </p>
        <p className={cx('truncate text-[13px]', o.status === 'overdue' ? 'font-semibold text-chili' : 'text-muted')}>
          {dueText(o, today)} · {amount != null ? formatRupees(amount) : 'amount varies'}
        </p>
      </Link>
      {!settled && o.status !== 'unconfirmed' && (
        <button onClick={quickPay} disabled={write.pending} aria-label={`${verb(o)}: ${o.name}`}
          className="grid size-11 shrink-0 place-items-center rounded-full border-2 border-leaf text-leaf active:bg-leaf-soft">
          <Check size={20} strokeWidth={2.6} />
        </button>
      )}
      {o.status === 'unconfirmed' && (
        <div className="flex w-full gap-2">
          <Button variant="secondary" className="flex-1" onClick={() => setSheet('confirm')}>Change or skip</Button>
          <Button className="flex-1" onClick={confirm} disabled={write.pending}>Confirm</Button>
        </div>
      )}
      {settled && (
        <button onClick={() => void write.run(() => moneyApi.undo(o.recurring_id, o.due_date))} className="min-h-11 shrink-0 px-2 text-sm font-semibold text-leaf">
          Undo
        </button>
      )}
      {sheet && <PaySheet o={o} mode={sheet} onClose={() => setSheet(null)} onSkip={skip} />}
    </div>
  )
}

/** Pay (or correct an auto-posted entry) with a typed amount, date and account. */
export function PaySheet({ o, mode, onClose, onSkip }: { o: OccurrenceView; mode: 'pay' | 'confirm'; onClose: () => void; onSkip?: () => void }) {
  const accounts = useMoneyQuery(['accounts'], moneyApi.accounts).data ?? []
  const write = useMoneyWrite()
  const [amount, setAmount] = useState<number | null>(o.amount_paise ?? o.suggested_amount_paise)
  const [date, setDate] = useState(mode === 'confirm' && o.paid_on ? o.paid_on : todayISO())
  const [account, setAccount] = useState(o.account_id)

  async function save() {
    if (!amount) return
    const body = { amount_paise: amount, date, account_id: account }
    const done = await write.run(() => (mode === 'confirm' ? moneyApi.confirm(o.recurring_id, o.due_date, body) : moneyApi.pay(o.recurring_id, o.due_date, body)))
    if (done) onClose()
  }

  return (
    <Sheet title={o.name} onClose={onClose}>
      <div className="space-y-5 px-5 pb-6">
        <p className="text-[15px] text-muted">
          Due {fmt(o.due_date, 'd MMMM')}
          {o.suggested_amount_paise != null && ` · statement says ${formatRupees(o.suggested_amount_paise)}`}
        </p>
        <Field label={o.type === 'income' ? 'Amount received' : 'Amount paid'}>
          <AmountInput large autoFocus value={amount} onChange={setAmount} />
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="On">
            <input type="date" value={date} max={todayISO()} onChange={(e) => setDate(e.target.value)} />
          </Field>
          <Field label={o.type === 'income' ? 'Into' : 'From'}>
            <select value={account} onChange={(e) => setAccount(e.target.value)}>
              {accounts.filter((a) => !a.archived || a.id === account).map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
            </select>
          </Field>
        </div>
        <div className="flex gap-3">
          <Button className="flex-1" onClick={save} disabled={!amount || write.pending}>{mode === 'confirm' ? 'Confirm' : verb(o)}</Button>
          {onSkip && (
            <Button variant="secondary" onClick={() => { onSkip(); onClose() }}>
              {mode === 'confirm' ? "Didn't happen" : 'Skip this time'}
            </Button>
          )}
        </div>
      </div>
    </Sheet>
  )
}

function Group({ title, items, today, danger }: { title: string; items: OccurrenceView[]; today: string; danger?: boolean }) {
  if (items.length === 0) return null
  return (
    <Section title={<span className={danger ? 'text-chili' : undefined}>{title}</span>}>
      <Panel>{items.map((o) => <OccurrenceRow key={`${o.recurring_id}-${o.due_date}`} o={o} today={today} />)}</Panel>
    </Section>
  )
}

export function BillsPage() {
  const bills = useMoneyQuery(['bills'], moneyApi.bills).data
  const all = useMoneyQuery(['recurring'], moneyApi.recurringList).data
  const today = todayISO()
  const t = bills?.totals
  const subtitle = t && (
    <>
      {formatRupees(t.to_pay_paise)} to pay{t.varying_unpaid > 0 && ` + ${t.varying_unpaid} varying`} · {formatRupees(t.paid_paise)} paid
      {t.income_expected_paise + t.income_received_paise > 0 && ` · income ${formatRupees(t.income_received_paise)} of ${formatRupees(t.income_received_paise + t.income_expected_paise)}`}
    </>
  )
  const empty = bills && Object.values(bills).every((v) => !Array.isArray(v) || v.length === 0)

  return (
    <MoneyPage
      title="Bills"
      subtitle={bills && <>{fmt(`${bills.month}-01`, 'MMMM')}: {subtitle}</>}
      action={<Link to="/money/recurring/new" className="flex min-h-11 items-center gap-1 rounded-full bg-surface px-4 text-[15px] font-semibold text-leaf"><Plus size={18} /> Add</Link>}
    >
      {!bills ? <Loading /> : (
        <>
          {empty && (
            <p className="mx-4 mb-6 rounded-2xl bg-surface px-5 py-4 text-muted">
              Add rent, EMIs, card bills, salary, SIPs and subscriptions. Hearth works out each due date and reminds you on Today.
            </p>
          )}
          <Group title="Overdue" items={bills.overdue} today={today} danger />
          <Group title="To confirm" items={bills.unconfirmed} today={today} />
          <Group title="Due this week" items={bills.this_week} today={today} />
          <Group title="Later this month" items={bills.later_this_month} today={today} />
          <Group title="Next month" items={bills.next_month} today={today} />
          <Group title="Paid recently" items={bills.paid_recently} today={today} />
        </>
      )}
      {all && all.length > 0 && (
        <Section title="Everything that repeats">
          <Panel>
            {all.map((r) => (
              <Link key={r.id} to={`/money/recurring/${r.id}`} className="flex items-center gap-3 px-4 py-3">
                <Repeat size={18} className="shrink-0 text-muted" />
                <div className="min-w-0 flex-1">
                  <p className={cx('truncate', !r.active && 'text-muted')}>{r.name}{!r.active && ' (paused)'}</p>
                  <p className="truncate text-[13px] text-muted">
                    {r.amount_paise != null ? formatRupees(r.amount_paise) : 'Varies'}
                    {r.next_due && ` · next ${fmt(r.next_due, 'd MMM')}`}
                  </p>
                </div>
              </Link>
            ))}
          </Panel>
        </Section>
      )}
    </MoneyPage>
  )
}
