import { useInfiniteQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router'
import { ChevronLeft, ChevronRight, Search } from 'lucide-react'
import { addMonths, format, parseISO } from 'date-fns'
import { Button, Panel, Section, cx } from '../../components/ui'
import { fmt, todayISO } from '../../lib/dates'
import { moneyApi, moneyKey, useMoneyQuery } from './api'
import { Money, MoneyPage } from './parts'
import { formatRupees } from './format'
import type { EntryFilter, EntryView } from './types'

const TYPE_LABEL: Record<string, string> = {
  expense: 'Spent', income: 'Received', transfer: 'Transfer', invest: 'Invested', redeem: 'Redeemed', adjustment: 'Adjustment',
}

export function entryTitle(e: EntryView) {
  if (e.type === 'transfer') return e.payee ?? `To ${e.to_account_name}`
  if (e.type === 'invest' || e.type === 'redeem') return e.holding_name ?? TYPE_LABEL[e.type]
  return e.payee ?? e.category_name ?? TYPE_LABEL[e.type]
}

export function EntryRow({ e, showDate }: { e: EntryView; showDate?: boolean }) {
  const category = e.category_name ? (e.parent_category_name ? `${e.parent_category_name} › ${e.category_name}` : e.category_name) : null
  const where = e.type === 'transfer' ? `${e.account_name} → ${e.to_account_name}` : e.account_name
  const meta = [showDate ? fmt(e.date, 'd MMM') : null, e.payee ? category : null, where].filter(Boolean).join(' · ')
  return (
    <Link to={`/money/tx/${e.id}`} className="flex items-center gap-3 px-4 py-3">
      <div className="min-w-0 flex-1">
        <p className="flex items-center gap-2">
          <span className="truncate">{entryTitle(e)}</span>
          {e.status === 'unconfirmed' && <span className="shrink-0 rounded-full bg-yolk px-2 text-[12px] font-semibold text-ink">To confirm</span>}
        </p>
        <p className="truncate text-[13px] text-muted">
          {meta}
          {e.tags.length > 0 && <span className="text-leaf"> · {e.tags.map((t) => `#${t}`).join(' ')}</span>}
        </p>
      </div>
      <Money paise={e.amount_paise} flow={e.flow} className="shrink-0 font-semibold" />
    </Link>
  )
}

export function ActivityPage() {
  const [params, setParams] = useSearchParams()
  const month = params.get('month') ?? todayISO().slice(0, 7)
  const filter: EntryFilter = {
    month,
    account_id: params.get('account_id') ?? undefined,
    category_id: params.get('category_id') ?? undefined,
    tag: params.get('tag') ?? undefined,
    type: params.get('type') ?? undefined,
    q: params.get('q') ?? undefined,
  }
  const setParam = (k: string, v: string | null) =>
    setParams((p) => {
      const n = new URLSearchParams(p)
      if (v) n.set(k, v)
      else n.delete(k)
      return n
    }, { replace: true })

  const accounts = useMoneyQuery(['accounts'], moneyApi.accounts).data ?? []
  const categories = useMoneyQuery(['categories'], moneyApi.categories).data ?? []
  const tags = useMoneyQuery(['tags'], moneyApi.tags).data ?? []
  const pages = useInfiniteQuery({
    queryKey: moneyKey('transactions', filter),
    queryFn: ({ pageParam }) => moneyApi.entries(filter, pageParam),
    initialPageParam: 0,
    getNextPageParam: (last) => last.next_cursor ?? undefined,
  })
  const first = pages.data?.pages[0]
  // Days can be split across pages; merge them for display.
  const days = new Map<string, EntryView[]>()
  for (const page of pages.data?.pages ?? []) for (const d of page.days) days.set(d.date, [...(days.get(d.date) ?? []), ...d.entries])

  const shiftMonth = (n: number) => setParam('month', format(addMonths(parseISO(`${month}-01`), n), 'yyyy-MM'))
  const isThisMonth = month === todayISO().slice(0, 7)

  return (
    <MoneyPage title="Activity">
      <div className="mb-3 flex items-center justify-between px-4">
        <button onClick={() => shiftMonth(-1)} aria-label="Previous month" className="grid size-11 place-items-center rounded-full text-leaf"><ChevronLeft /></button>
        <div className="text-center">
          <p className="font-semibold">{fmt(`${month}-01`, 'MMMM yyyy')}</p>
          {first && (
            <p className="text-[13px] text-muted">
              Spent {formatRupees(first.spend_paise)}{first.income_paise > 0 && ` · received ${formatRupees(first.income_paise)}`}
            </p>
          )}
        </div>
        <button onClick={() => shiftMonth(1)} disabled={isThisMonth} aria-label="Next month" className="grid size-11 place-items-center rounded-full text-leaf disabled:opacity-30"><ChevronRight /></button>
      </div>

      <div className="mb-4 space-y-2 px-4">
        <div className="relative">
          <Search size={18} className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-muted" />
          <input type="search" placeholder="Search payee, note, tag" defaultValue={filter.q} className="pl-10"
            onChange={(e) => setParam('q', e.target.value.trim() || null)} />
        </div>
        <div className="grid grid-cols-2 gap-2">
          <select aria-label="Account" value={filter.account_id ?? ''} onChange={(e) => setParam('account_id', e.target.value || null)}>
            <option value="">All accounts</option>
            {accounts.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
          </select>
          <select aria-label="Category" value={filter.category_id ?? ''} onChange={(e) => setParam('category_id', e.target.value || null)}>
            <option value="">All categories</option>
            {categories.map((c) => (
              <optgroup key={c.id} label={c.name}>
                <option value={c.id}>All {c.name}</option>
                {c.children.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </optgroup>
            ))}
          </select>
          <select aria-label="Type" value={filter.type ?? ''} onChange={(e) => setParam('type', e.target.value || null)}>
            <option value="">All types</option>
            {Object.entries(TYPE_LABEL).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
          <select aria-label="Tag" value={filter.tag ?? ''} onChange={(e) => setParam('tag', e.target.value || null)}>
            <option value="">All tags</option>
            {tags.map((t) => <option key={t.tag} value={t.tag}>#{t.tag}</option>)}
          </select>
        </div>
        <Link to="/money/categories" className="inline-block py-1 text-sm font-semibold text-leaf">Edit categories</Link>
      </div>

      {pages.isPending ? (
        <p className="px-5 text-muted">Loading…</p>
      ) : days.size === 0 ? (
        <p className="px-5 text-muted">No entries {Object.values(filter).filter(Boolean).length > 1 ? 'match these filters' : 'this month'}. Tap + to add one.</p>
      ) : (
        [...days].map(([date, entries]) => (
          <Section key={date} title={date === todayISO() ? 'Today' : fmt(date, 'EEEE d MMM')}>
            <Panel>{entries.map((e) => <EntryRow key={e.id} e={e} />)}</Panel>
          </Section>
        ))
      )}
      {pages.hasNextPage && (
        <div className={cx('px-4 pb-6')}>
          <Button variant="secondary" className="w-full" onClick={() => pages.fetchNextPage()} disabled={pages.isFetchingNextPage}>
            Show more ({first!.total - [...days.values()].flat().length} left)
          </Button>
        </div>
      )}
    </MoneyPage>
  )
}
