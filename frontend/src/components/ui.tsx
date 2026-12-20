import type { ButtonHTMLAttributes, ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { ChevronLeft } from 'lucide-react'

const cx = (...c: (string | false | null | undefined)[]) => c.filter(Boolean).join(' ')
export { cx }

type Variant = 'primary' | 'secondary' | 'ghost' | 'danger'
const VARIANTS: Record<Variant, string> = {
  primary: 'bg-leaf text-white active:bg-leaf/90',
  secondary: 'border border-line bg-surface text-ink active:bg-leaf-soft',
  ghost: 'text-leaf active:bg-leaf-soft',
  danger: 'border border-chili/30 text-chili active:bg-chili-soft',
}

export function Button({ variant = 'primary', className, ...props }: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant }) {
  return (
    <button
      {...props}
      className={cx(
        'inline-flex min-h-11 items-center justify-center gap-2 whitespace-nowrap rounded-full px-4 text-[15px] font-semibold transition-colors disabled:opacity-50',
        VARIANTS[variant],
        className,
      )}
    />
  )
}

export function PageHeader({ title, subtitle, back, action }: { title: ReactNode; subtitle?: ReactNode; back?: boolean; action?: ReactNode }) {
  const navigate = useNavigate()
  return (
    <header className="flex items-end justify-between gap-3 px-5 pt-6 pb-4">
      <div className="min-w-0">
        {back && (
          <button onClick={() => navigate(-1)} className="-ml-2 mb-1 flex items-center text-sm font-medium text-leaf" aria-label="Back">
            <ChevronLeft size={18} /> Back
          </button>
        )}
        <h1 className="font-serif text-[28px] leading-tight text-ink">{title}</h1>
        {subtitle && <p className="mt-0.5 text-[15px] text-muted">{subtitle}</p>}
      </div>
      {action}
    </header>
  )
}

export function Section({ title, action, children, className }: { title?: ReactNode; action?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={cx('px-4 pb-6', className)}>
      {(title || action) && (
        <div className="mb-2 flex items-center justify-between px-1">
          {title && <h2 className="text-[15px] font-semibold text-muted">{title}</h2>}
          {action}
        </div>
      )}
      {children}
    </section>
  )
}

/** A grouped list: white panel, rows separated by hairlines. */
export function Panel({ children, className }: { children: ReactNode; className?: string }) {
  return <div className={cx('divide-y divide-line overflow-hidden rounded-2xl bg-surface', className)}>{children}</div>
}

export function Segmented<T extends string>({ value, options, onChange, label }: {
  value: T
  options: { value: T; label: string }[]
  onChange: (v: T) => void
  label: string
}) {
  return (
    <div role="radiogroup" aria-label={label} className="flex rounded-full bg-leaf-soft p-1">
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          role="radio"
          aria-checked={value === o.value}
          onClick={() => onChange(o.value)}
          className={cx(
            'min-h-9 flex-1 rounded-full px-3 text-sm font-semibold transition-colors',
            value === o.value ? 'bg-surface text-leaf shadow-sm' : 'text-muted',
          )}
        >
          {o.label}
        </button>
      ))}
    </div>
  )
}

export function Field({ label, children, hint }: { label: string; children: ReactNode; hint?: string }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-sm font-semibold">{label}</span>
      {children}
      {hint && <span className="mt-1 block text-[13px] text-muted">{hint}</span>}
    </label>
  )
}

export function Chip({ active, children, onClick }: { active?: boolean; children: ReactNode; onClick?: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      className={cx(
        'shrink-0 rounded-full border px-3 py-1.5 text-sm font-medium transition-colors',
        active ? 'border-leaf bg-leaf text-white' : 'border-line bg-surface text-ink',
      )}
    >
      {children}
    </button>
  )
}
