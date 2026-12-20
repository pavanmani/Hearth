import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { Plus } from 'lucide-react'
import { Button, Field, PageHeader, Panel, Section, Segmented, cx } from '../../components/ui'
import { showToast } from '../../components/Toast'
import { fmt, todayISO } from '../../lib/dates'
import { isDemo } from '../../lib/db'
import { moneyApi, useMoneyQuery, useMoneyWrite } from './api'
import { AmountInput, Loading, MoneyPage, NeedsServer, Sheet } from './parts'
import { EntryRow } from './ActivityPage'
import { QuickAdd } from './EntryEditor'
import { formatRupees } from './format'
import { HOLDING_KIND_LABELS, type HoldingInput, type HoldingKind, type HoldingSummary } from './types'

function Gain({ s, className }: { s: Pick<HoldingSummary, 'gain_paise' | 'gain_ratio'>; className?: string }) {
  const up = s.gain_paise >= 0
  return (
    <span className={cx('tabular-nums', up ? 'text-leaf' : 'text-chili', className)}>
      {up ? '+' : '−'}{formatRupees(Math.abs(s.gain_paise))}
      {s.gain_ratio != null && ` (${up ? '+' : '−'}${Math.abs(s.gain_ratio * 100).toFixed(1)}%)`}
    </span>
  )
}

export function InvestPage() {
  const data = useMoneyQuery(['holdings'], moneyApi.holdings).data
  const live = data?.holdings.filter((h) => !h.archived) ?? []
  const archived = data?.holdings.filter((h) => h.archived) ?? []
  return (
    <MoneyPage
      title="Invest"
      action={<Link to="/money/invest/new" className="flex min-h-11 items-center gap-1 rounded-full bg-surface px-4 text-[15px] font-semibold text-leaf"><Plus size={18} /> Add</Link>}
    >
      {!data ? <Loading /> : live.length === 0 ? (
        <p className="mx-4 rounded-2xl bg-surface px-5 py-4 text-muted">
          Add mutual funds, stocks, FDs, PPF, EPF, NPS or gold with how much you've put in. Update the value now and then; SIPs add to the amount invested.
        </p>
      ) : (
        <>
          <section className="mx-4 mb-6 rounded-3xl bg-leaf-soft px-5 py-5">
            <p className="text-[15px] font-semibold text-muted">Current value</p>
            <p className="font-serif text-[34px] leading-tight tabular-nums">{formatRupees(data.value_paise)}</p>
            <p className="mt-1 text-[15px]">
              Invested {formatRupees(data.invested_paise)} ·{' '}
              <Gain s={{ gain_paise: data.gain_paise, gain_ratio: data.invested_paise > 0 ? data.gain_paise / data.invested_paise : null }} />
            </p>
          </section>
          <Section title="Holdings">
            <Panel>
              {live.map((h) => (
                <Link key={h.id} to={`/money/invest/${h.id}`} className="flex items-center gap-3 px-4 py-3">
                  <div className="min-w-0 flex-1">
                    <p className="truncate">{h.name}</p>
                    <p className="truncate text-[13px] text-muted">
                      {HOLDING_KIND_LABELS[h.kind]}
                      {h.summary.value_date ? ` · value from ${fmt(h.summary.value_date, 'd MMM')}` : ' · no value yet'}
                      {h.summary.estimated && h.summary.value_date && ' + later SIPs'}
                    </p>
                  </div>
                  <div className="shrink-0 text-right">
                    <p className="font-semibold tabular-nums">{formatRupees(h.summary.value_paise)}</p>
                    <Gain s={h.summary} className="text-[12px]" />
                  </div>
                </Link>
              ))}
            </Panel>
          </Section>
        </>
      )}
      {archived.length > 0 && (
        <Section title="Archived">
          <Panel>
            {archived.map((h) => (
              <Link key={h.id} to={`/money/invest/${h.id}`} className="block px-4 py-3 text-muted">{h.name}</Link>
            ))}
          </Panel>
        </Section>
      )}
    </MoneyPage>
  )
}

export function HoldingPage() {
  const { id } = useParams()
  const detail = useMoneyQuery(['holding', id], () => moneyApi.holding(id!), !isDemo)
  const [sheet, setSheet] = useState<'value' | 'invest' | 'redeem' | null>(null)
  if (isDemo) return <NeedsServer />
  if (detail.isError) return <PageHeader back title="Not found" />
  const d = detail.data
  if (!d) return <Loading />
  const h = d.holding
  const s = h.summary

  return (
    <>
      <PageHeader back title={h.name} subtitle={[HOLDING_KIND_LABELS[h.kind], h.institution, h.archived && 'archived'].filter(Boolean).join(' · ')}
        action={<Link to={`/money/invest/${h.id}/edit`} className="flex min-h-11 items-center rounded-full bg-surface px-4 text-[15px] font-semibold text-leaf">Edit</Link>} />
      <section className="mx-4 mb-6 rounded-3xl bg-leaf-soft px-5 py-5">
        <p className="text-[15px] font-semibold text-muted">Value{s.estimated && ' (estimated)'}</p>
        <p className="font-serif text-[36px] leading-tight tabular-nums">{formatRupees(s.value_paise)}</p>
        <p className="mt-1 text-[15px]">Invested {formatRupees(s.invested_paise)} · <Gain s={s} /></p>
        <p className="mt-1 text-[13px] text-muted">
          {s.value_date ? `Last value update ${fmt(s.value_date, 'd MMM yyyy')}` : 'No value entered yet, so it shows what you put in.'}
          {s.estimated && s.value_date && ' · includes invests/redeems since then'}
          {h.maturity_date && ` · matures ${fmt(h.maturity_date, 'd MMM yyyy')}`}
        </p>
        <div className="mt-4 flex flex-wrap gap-2">
          <Button onClick={() => setSheet('value')}>Update value</Button>
          <Button variant="secondary" onClick={() => setSheet('invest')}>Invest</Button>
          <Button variant="ghost" onClick={() => setSheet('redeem')}>Redeem</Button>
        </div>
      </section>

      <Section title="SIPs" action={<Link to={`/money/recurring/new?type=invest&holding=${h.id}`} className="text-sm font-semibold text-leaf">Add a SIP</Link>}>
        {d.sips.length === 0 ? <p className="px-1 text-muted">None. A SIP shows under Bills and adds to the amount invested when paid.</p> : (
          <Panel>
            {d.sips.map((r) => (
              <Link key={r.id} to={`/money/recurring/${r.id}`} className="block px-4 py-3">
                <p>{r.name}{!r.active && ' (paused)'}</p>
                <p className="text-[13px] text-muted">{r.amount_paise != null ? formatRupees(r.amount_paise) : 'Varies'}{r.next_due && ` · next ${fmt(r.next_due, 'd MMM')}`}</p>
              </Link>
            ))}
          </Panel>
        )}
      </Section>

      {d.entries.length > 0 && (
        <Section title="Invested and redeemed">
          <Panel>{d.entries.map((e) => <EntryRow key={e.id} e={e} showDate />)}</Panel>
        </Section>
      )}
      {d.values.length > 0 && (
        <Section title="Value history">
          <Panel>
            {d.values.map((v) => (
              <div key={v.date} className="flex justify-between px-4 py-3">
                <span>{fmt(v.date, 'd MMM yyyy')}</span>
                <span className="tabular-nums">{formatRupees(v.value_paise)}</span>
              </div>
            ))}
          </Panel>
        </Section>
      )}
      <div className="h-6" />
      {sheet === 'value' && <ValueSheet id={h.id} current={s.value_paise} onClose={() => setSheet(null)} />}
      {(sheet === 'invest' || sheet === 'redeem') && <QuickAdd preset={{ type: sheet, holding_id: h.id }} onClose={() => setSheet(null)} />}
    </>
  )
}

function ValueSheet({ id, current, onClose }: { id: string; current: number; onClose: () => void }) {
  const write = useMoneyWrite()
  const [value, setValue] = useState<number | null>(current)
  const [date, setDate] = useState(todayISO())
  async function save() {
    if (value == null) return
    if (await write.run(() => moneyApi.setValue(id, value, date))) {
      showToast('Value updated')
      onClose()
    }
  }
  return (
    <Sheet title="Update value" onClose={onClose}>
      <div className="space-y-5 px-5 pb-6">
        <Field label="Current value" hint="From the fund, broker or bank app.">
          <AmountInput large autoFocus value={value} onChange={setValue} />
        </Field>
        <Field label="As of">
          <input type="date" value={date} max={todayISO()} onChange={(e) => setDate(e.target.value)} />
        </Field>
        <Button className="w-full" onClick={save} disabled={value == null || write.pending}>Save</Button>
      </div>
    </Sheet>
  )
}

const BLANK: HoldingInput = { name: '', kind: 'mutual_fund', institution: null, opening_invested_paise: 0, maturity_date: null, archived: false, notes: null }

export function HoldingForm() {
  const { id } = useParams()
  const isNew = !id
  const navigate = useNavigate()
  const existing = useMoneyQuery(['holding', id], () => moneyApi.holding(id!), !isNew && !isDemo).data
  const write = useMoneyWrite()
  const [form, setForm] = useState<HoldingInput>(BLANK)
  useEffect(() => {
    if (existing) {
      const { id: _i, summary: _s, ...rest } = existing.holding
      setForm(rest)
    }
  }, [existing])
  if (isDemo) return <NeedsServer />
  if (!isNew && !existing) return <Loading />
  const set = <K extends keyof HoldingInput>(k: K, v: HoldingInput[K]) => setForm((f) => ({ ...f, [k]: v }))

  async function save(e: FormEvent) {
    e.preventDefault()
    const body = { ...form, institution: form.institution?.trim() || null, notes: form.notes?.trim() || null }
    const saved = await write.run(() => (isNew ? moneyApi.createHolding(body) : moneyApi.updateHolding(id!, body)))
    if (!saved) return
    if (isNew) navigate(`/money/invest/${saved.holding.id}`, { replace: true })
    else navigate(-1)
  }

  async function remove() {
    if (!confirm(`Delete "${form.name}"? If it has entries or a SIP it's archived instead.`)) return
    const r = await write.run(() => moneyApi.deleteHolding(id!))
    if (!r) return
    showToast(r.archived ? `${form.name} archived` : `${form.name} deleted`)
    navigate('/money/invest', { replace: true })
  }

  return (
    <>
      <PageHeader back title={isNew ? 'New investment' : `Edit ${existing?.holding.name}`} />
      <form onSubmit={save} className="space-y-5 px-5 pb-8">
        <Field label="Kind">
          <select value={form.kind} onChange={(e) => set('kind', e.target.value as HoldingKind)}>
            {Object.entries(HOLDING_KIND_LABELS).map(([k, l]) => <option key={k} value={k}>{l}</option>)}
          </select>
        </Field>
        <Field label="Name">
          <input required value={form.name} onChange={(e) => set('name', e.target.value)} placeholder="e.g. Parag Parikh Flexi Cap" />
        </Field>
        <Field label="Held with">
          <input value={form.institution ?? ''} onChange={(e) => set('institution', e.target.value)} placeholder="e.g. Zerodha Coin, SBI" />
        </Field>
        <Field label="Invested so far" hint="Before you started tracking here. Later SIPs and invest entries add to it.">
          <AmountInput value={form.opening_invested_paise} onChange={(v) => set('opening_invested_paise', v ?? 0)} />
        </Field>
        <Field label="Matures on">
          <input type="date" value={form.maturity_date ?? ''} onChange={(e) => set('maturity_date', e.target.value || null)} />
        </Field>
        <Field label="Notes">
          <input value={form.notes ?? ''} onChange={(e) => set('notes', e.target.value)} placeholder="Folio number, and so on" />
        </Field>
        {!isNew && (
          <Field label="Status">
            <Segmented label="Archived" value={form.archived ? 'archived' : 'active'} onChange={(v) => set('archived', v === 'archived')}
              options={[{ value: 'active', label: 'Holding' }, { value: 'archived', label: 'Archived' }]} />
          </Field>
        )}
        <div className="flex gap-3 pt-2">
          <Button type="submit" className="flex-1" disabled={write.pending}>{isNew ? 'Add investment' : 'Save changes'}</Button>
          {!isNew && <Button type="button" variant="danger" onClick={remove}>Delete</Button>}
        </div>
      </form>
    </>
  )
}
