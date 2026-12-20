import { useState } from 'react'
import { Link } from 'react-router'
import { ChevronLeft } from 'lucide-react'
import { Panel, Section, Segmented, cx } from '../../components/ui'
import { fmt, todayISO } from '../../lib/dates'
import { moneyApi, useMoneyQuery } from './api'
import { Loading, MoneyPage } from './parts'
import { OccurrenceRow } from './BillsPage'
import { formatRupees, formatRupeesShort } from './format'
import type { AccountView, MonthFlow, SpendItem } from './types'

export function OverviewPage() {
  const data = useMoneyQuery(['overview'], () => moneyApi.overview()).data
  return (
    <MoneyPage title="Money" subtitle={data && fmt(data.today, 'MMMM yyyy')}>
      {!data ? <Loading /> : (
        <>
          <NetWorthCard n={data.net_worth} />
          {data.accounts.length > 0 && <AccountStrip accounts={data.accounts} />}
          {data.attention.length > 0 && (
            <Section title="Needs you" action={<Link to="/money/bills" className="text-sm font-semibold text-leaf">All bills</Link>}>
              <Panel>{data.attention.map((o) => <OccurrenceRow key={`${o.recurring_id}-${o.due_date}`} o={o} today={todayISO()} />)}</Panel>
            </Section>
          )}
          <Section title="This month">
            <div className="grid grid-cols-2 gap-3">
              <Tile label="Spent" value={formatRupees(data.spend_paise)} />
              <Tile label="Received" value={formatRupees(data.income_paise)} />
            </div>
          </Section>
          <Breakdown month={data.month} topLevel={data.by_category} total={data.spend_paise} />
          <Trend months={data.trend} />
          {data.accounts.length === 0 && (
            <p className="mx-4 mb-6 rounded-2xl bg-surface px-5 py-4 text-muted">
              Start in <Link to="/money/accounts/new" className="font-semibold text-leaf">Accounts</Link>: add your bank accounts, cash, cards and
              loans with today's balances. Then log spending with the + button.
            </p>
          )}
        </>
      )}
    </MoneyPage>
  )
}

function NetWorthCard({ n }: { n: { total_paise: number; bank_cash_paise: number; investments_paise: number; cards_paise: number; loans_paise: number } }) {
  const parts = [
    { label: 'Bank and cash', value: n.bank_cash_paise },
    { label: 'Investments', value: n.investments_paise },
    { label: 'Cards owed', value: n.cards_paise },
    { label: 'Loans', value: n.loans_paise },
  ].filter((p) => p.value !== 0)
  return (
    <section className="mx-4 mb-6 rounded-3xl bg-leaf-soft px-5 py-5">
      <p className="text-[15px] font-semibold text-muted">Net worth</p>
      <p className={cx('font-serif text-[36px] leading-tight tabular-nums', n.total_paise < 0 && 'text-chili')}>{formatRupees(n.total_paise)}</p>
      {parts.length > 0 && (
        <dl className="mt-3 space-y-1 text-[15px]">
          {parts.map((p) => (
            <div key={p.label} className="flex justify-between gap-2">
              <dt className="text-muted">{p.label}</dt>
              <dd className="tabular-nums">{formatRupees(p.value)}</dd>
            </div>
          ))}
        </dl>
      )}
    </section>
  )
}

function AccountStrip({ accounts }: { accounts: AccountView[] }) {
  return (
    <div className="no-scrollbar mb-6 flex gap-3 overflow-x-auto px-4">
      {accounts.map((a) => {
        const owes = a.kind === 'card' || a.kind === 'loan'
        return (
          <Link key={a.id} to={`/money/accounts/${a.id}`} className="w-40 shrink-0 rounded-2xl bg-surface px-4 py-3">
            <p className="truncate text-[13px] text-muted">{a.name}</p>
            <p className={cx('font-semibold tabular-nums', !owes && a.balance_paise < 0 && 'text-chili')}>
              {formatRupees(owes ? a.owed_paise ?? 0 : a.balance_paise)}
            </p>
            <p className="truncate text-[12px] text-muted">
              {owes
                ? a.statement && a.statement.amount_due_paise > 0 && a.statement.due_date
                  ? `${formatRupeesShort(a.statement.amount_due_paise)} due ${fmt(a.statement.due_date, 'd MMM')}`
                  : 'owed'
                : 'balance'}
            </p>
          </Link>
        )
      })}
    </div>
  )
}

function Tile({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-2xl bg-surface px-4 py-3">
      <p className="text-[13px] text-muted">{label}</p>
      <p className="text-[20px] font-semibold tabular-nums">{value}</p>
    </div>
  )
}

/**
 * This month's spending as a ranked bar list: one series, so one colour (leaf) and no legend; the
 * text beside each bar carries the exact amount, so the list is its own table view. Tap a
 * category with subcategories to drill in; the toggle switches to tags.
 */
function Breakdown({ month, topLevel, total }: { month: string; topLevel: SpendItem[]; total: number }) {
  const [by, setBy] = useState<'category' | 'tag'>('category')
  const [parent, setParent] = useState<SpendItem | null>(null)
  const needsQuery = by === 'tag' || parent !== null
  const report = useMoneyQuery(['spend', month, by, parent?.id], () => moneyApi.spend(month, by, parent?.id), needsQuery).data
  const items = needsQuery ? report?.items : topLevel
  const max = Math.max(1, ...(items ?? []).map((i) => i.amount_paise))

  const filterLink = (i: SpendItem) =>
    by === 'tag'
      ? i.key === 'No tag' ? `/money/activity?month=${month}` : `/money/activity?month=${month}&tag=${encodeURIComponent(i.key)}`
      : i.id ? `/money/activity?month=${month}&category_id=${i.id}` : `/money/activity?month=${month}`

  return (
    <Section title="Where it went">
      <div className="mb-3">
        <Segmented label="Group by" value={by} onChange={(v) => { setBy(v); setParent(null) }}
          options={[{ value: 'category', label: 'Categories' }, { value: 'tag', label: 'Tags' }]} />
      </div>
      {parent && (
        <button onClick={() => setParent(null)} className="mb-2 flex min-h-11 items-center gap-1 text-[15px] font-semibold text-leaf">
          <ChevronLeft size={18} /> All categories · {parent.name} {formatRupees(parent.amount_paise)}
        </button>
      )}
      {!items ? <Loading /> : items.length === 0 ? (
        <p className="px-1 text-muted">No spending logged this month.</p>
      ) : (
        <Panel className="px-4 py-2">
          <ul className="divide-y divide-transparent">
            {items.map((i) => {
              const drill = by === 'category' && !parent && i.has_children
              const bar = (
                <>
                  <div className="flex items-baseline justify-between gap-3">
                    <span className="truncate">{i.name}</span>
                    <span className="shrink-0 tabular-nums">
                      {formatRupees(i.amount_paise)}
                      {by === 'category' && total > 0 && !parent && <span className="ml-1.5 text-[13px] text-muted">{Math.round((i.amount_paise / total) * 100)}%</span>}
                    </span>
                  </div>
                  <div className="mt-1.5 h-2 rounded-full bg-leaf-soft">
                    <div className="h-2 rounded-full bg-leaf" style={{ width: `${Math.max(2, (i.amount_paise / max) * 100)}%` }} />
                  </div>
                </>
              )
              return (
                <li key={i.key} className="py-2">
                  {drill ? (
                    <button className="block w-full text-left" onClick={() => setParent(i)} aria-label={`${i.name}: ${formatRupees(i.amount_paise)}. Show subcategories`}>{bar}</button>
                  ) : (
                    <Link to={filterLink(i)} className="block">{bar}</Link>
                  )}
                </li>
              )
            })}
          </ul>
          {by === 'tag' && <p className="py-2 text-[13px] text-muted">An entry with several tags counts under each, so these can add up to more than the total.</p>}
        </Panel>
      )}
    </Section>
  )
}

/**
 * Spending over the last six months: one series of thin bars with 4px rounded tops on a shared
 * baseline. Tap or hover a month to read its exact spend and income; a hidden table carries the
 * same numbers for screen readers.
 */
function Trend({ months }: { months: MonthFlow[] }) {
  const [active, setActive] = useState(months.length - 1)
  const max = Math.max(1, ...months.map((m) => m.spend_paise))
  const H = 96
  const current = months[active]
  if (months.every((m) => m.spend_paise === 0)) return null
  return (
    <Section title="Last six months">
      <div className="rounded-2xl bg-surface px-4 pt-3 pb-2">
        <p className="text-[15px]" aria-live="polite">
          <span className="font-semibold">{fmt(`${current.month}-01`, 'MMMM')}</span>: spent {formatRupees(current.spend_paise)}
          {current.income_paise > 0 && <span className="text-muted"> · received {formatRupees(current.income_paise)}</span>}
        </p>
        <svg viewBox={`0 0 ${months.length * 48} ${H + 22}`} className="mt-2 w-full" role="img" aria-label="Spending by month, last six months">
          <line x1="0" x2={months.length * 48} y1={H} y2={H} stroke="var(--color-line)" strokeWidth="1" />
          {months.map((m, i) => {
            const h = m.spend_paise === 0 ? 0 : Math.max(4, (m.spend_paise / max) * (H - 8))
            const x = i * 48 + 12
            return (
              <g key={m.month} onMouseEnter={() => setActive(i)} onClick={() => setActive(i)} className="cursor-pointer">
                {/* Hit target: the whole column, larger than the bar. */}
                <rect x={i * 48} y="0" width="48" height={H + 22} fill="transparent" />
                <path
                  d={h === 0 ? '' : `M${x},${H} V${H - h + 4} a4,4 0 0 1 4,-4 h16 a4,4 0 0 1 4,4 V${H} Z`}
                  fill={i === active ? 'var(--color-leaf)' : 'color-mix(in srgb, var(--color-leaf) 45%, white)'}
                />
                <text x={i * 48 + 24} y={H + 16} textAnchor="middle" fontSize="12" fill="var(--color-muted)">{fmt(`${m.month}-01`, 'MMM')}</text>
              </g>
            )
          })}
        </svg>
        <table className="sr-only">
          <caption>Spending and income by month</caption>
          <thead><tr><th>Month</th><th>Spent</th><th>Received</th></tr></thead>
          <tbody>
            {months.map((m) => (
              <tr key={m.month}><td>{fmt(`${m.month}-01`, 'MMMM yyyy')}</td><td>{formatRupees(m.spend_paise)}</td><td>{formatRupees(m.income_paise)}</td></tr>
            ))}
          </tbody>
        </table>
      </div>
    </Section>
  )
}
