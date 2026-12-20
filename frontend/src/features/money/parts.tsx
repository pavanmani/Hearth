import { useEffect, useState, type ReactNode } from 'react'
import { NavLink } from 'react-router'
import { Plus, X } from 'lucide-react'
import { PageHeader, cx } from '../../components/ui'
import { isDemo } from '../../lib/db'
import { formatRupees, parseRupees, paiseToInput } from './format'
import type { CategoryView } from './types'
import { QuickAdd } from './EntryEditor'

const TABS = [
  { to: '/money', label: 'Overview', end: true },
  { to: '/money/activity', label: 'Activity' },
  { to: '/money/bills', label: 'Bills' },
  { to: '/money/accounts', label: 'Accounts' },
  { to: '/money/invest', label: 'Invest' },
]

export function MoneyNav() {
  return (
    <nav aria-label="Money sections" className="no-scrollbar -mt-1 mb-4 flex gap-2 overflow-x-auto px-4">
      {TABS.map((t) => (
        <NavLink
          key={t.to}
          to={t.to}
          end={t.end}
          className={({ isActive }) =>
            cx('flex min-h-9 shrink-0 items-center rounded-full px-3.5 text-sm font-semibold', isActive ? 'bg-leaf text-white' : 'bg-surface text-muted')
          }
        >
          {t.label}
        </NavLink>
      ))}
    </nav>
  )
}

/** Money needs the API: its rules run on the server. Demo mode (browser-only data) can't show it. */
export function NeedsServer() {
  return (
    <>
      <PageHeader title="Money" />
      <p className="mx-4 rounded-2xl bg-surface px-5 py-4 text-[15px] text-muted">
        Money needs the server: balances, bills and reports are worked out there. Run the API (<code>dotnet run</code> in
        <code> backend/Hearth.Api</code>) and open the app without demo mode.
      </p>
    </>
  )
}

/** One of the five Money tabs: title, section pills, content, and the quick-add button. */
export function MoneyPage({ title, subtitle, action, children }: { title: ReactNode; subtitle?: ReactNode; action?: ReactNode; children: ReactNode }) {
  const [adding, setAdding] = useState(false)
  if (isDemo) return <NeedsServer />
  return (
    <>
      <PageHeader title={title} subtitle={subtitle} action={action} />
      <MoneyNav />
      {children}
      <button
        onClick={() => setAdding(true)}
        aria-label="Add an entry"
        className="fixed right-[max(1rem,calc(50vw-14rem+1rem))] bottom-24 z-20 grid size-14 place-items-center rounded-full bg-leaf text-white shadow-lg active:bg-leaf/90"
      >
        <Plus size={26} />
      </button>
      {adding && <QuickAdd onClose={() => setAdding(false)} />}
    </>
  )
}

/** A bottom sheet over the page. */
export function Sheet({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])
  return (
    <div className="fixed inset-0 z-30 flex items-end justify-center bg-ink/40" onClick={onClose}>
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title}
        onClick={(e) => e.stopPropagation()}
        className="pb-safe max-h-[92dvh] w-full max-w-md overflow-y-auto rounded-t-3xl bg-paper"
      >
        <div className="sticky top-0 z-10 flex items-center justify-between bg-paper px-5 pt-4 pb-2">
          <h2 className="font-serif text-[22px]">{title}</h2>
          <button onClick={onClose} aria-label="Close" className="grid size-11 place-items-center rounded-full text-muted">
            <X size={22} />
          </button>
        </div>
        {children}
      </div>
    </div>
  )
}

/** An amount in rupees, coloured by direction. */
export function Money({ paise, flow, className }: { paise: number; flow?: 'in' | 'out' | 'move'; className?: string }) {
  return (
    <span className={cx('tabular-nums', flow === 'in' && 'text-leaf', className)}>
      {flow === 'in' ? '+' : flow === 'out' ? '−' : ''}
      {formatRupees(Math.abs(paise))}
    </span>
  )
}

/** A rupee amount field: typed as text (₹1,234.50 works), held as paise. */
export function AmountInput({ value, onChange, autoFocus, large, placeholder, id, required }: {
  value: number | null
  onChange: (paise: number | null) => void
  autoFocus?: boolean
  large?: boolean
  placeholder?: string
  id?: string
  required?: boolean
}) {
  const [text, setText] = useState(paiseToInput(value))
  useEffect(() => {
    if (parseRupees(text) !== value) setText(paiseToInput(value))
    // Only external changes reset the text, not each keystroke.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [value])
  const invalid = text !== '' && parseRupees(text) === null
  return (
    <div className="relative">
      <span className={cx('pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-muted', large && 'text-2xl')}>₹</span>
      <input
        id={id}
        inputMode="decimal"
        autoComplete="off"
        autoFocus={autoFocus}
        required={required}
        placeholder={placeholder ?? '0'}
        value={text}
        aria-invalid={invalid}
        onChange={(e) => {
          setText(e.target.value)
          onChange(parseRupees(e.target.value))
        }}
        className={cx(large ? 'py-3 pl-9 font-serif text-[32px] leading-tight' : 'pl-8', invalid && 'border-chili')}
      />
    </div>
  )
}

/** Category options as a native select with parent › sub groups (phone-friendly). */
export function CategorySelect({ categories, kind, value, onChange, id }: {
  categories: CategoryView[]
  kind: 'expense' | 'income'
  value: string | null
  onChange: (id: string | null) => void
  id?: string
}) {
  const tops = categories.filter((c) => c.kind === kind && (!c.archived || c.id === value || c.children.some((s) => s.id === value)))
  return (
    <select id={id} value={value ?? ''} onChange={(e) => onChange(e.target.value || null)}>
      <option value="">No category</option>
      {tops.map((c) =>
        c.children.length === 0 ? (
          <option key={c.id} value={c.id}>{c.name}</option>
        ) : (
          <optgroup key={c.id} label={c.name}>
            <option value={c.id}>{c.name} (general)</option>
            {c.children.filter((s) => !s.archived || s.id === value).map((s) => (
              <option key={s.id} value={s.id}>{s.name}</option>
            ))}
          </optgroup>
        ),
      )}
    </select>
  )
}

/** Free tags: type and press Enter or comma; tap a suggestion to add it. The server normalises them. */
export function TagInput({ value, onChange, suggestions }: { value: string[]; onChange: (tags: string[]) => void; suggestions: string[] }) {
  const [text, setText] = useState('')
  const add = (raw: string) => {
    const tag = raw.trim().replace(/^#/, '').toLowerCase()
    if (tag && !value.includes(tag)) onChange([...value, tag])
    setText('')
  }
  const shown = suggestions.filter((s) => !value.includes(s) && (!text || s.startsWith(text.toLowerCase().replace(/^#/, '')))).slice(0, 8)
  return (
    <div>
      {value.length > 0 && (
        <div className="mb-2 flex flex-wrap gap-2">
          {value.map((t) => (
            <button key={t} type="button" onClick={() => onChange(value.filter((x) => x !== t))} className="flex min-h-9 items-center gap-1 rounded-full bg-leaf px-3 text-sm font-medium text-white" aria-label={`Remove tag ${t}`}>
              #{t} <X size={14} />
            </button>
          ))}
        </div>
      )}
      <input
        value={text}
        placeholder="Add a tag, e.g. goa-trip"
        onChange={(e) => (e.target.value.endsWith(',') ? add(e.target.value.slice(0, -1)) : setText(e.target.value))}
        onKeyDown={(e) => {
          if (e.key === 'Enter') {
            e.preventDefault()
            add(text)
          }
        }}
        onBlur={() => text && add(text)}
      />
      {shown.length > 0 && (
        <div className="no-scrollbar mt-2 flex gap-2 overflow-x-auto">
          {shown.map((s) => (
            <button key={s} type="button" onClick={() => add(s)} className="min-h-9 shrink-0 rounded-full border border-line bg-surface px-3 text-sm">
              #{s}
            </button>
          ))}
        </div>
      )}
    </div>
  )
}

export const Loading = () => <p className="px-5 text-muted">Loading…</p>
