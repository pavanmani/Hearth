import { useEffect, useState } from 'react'
import { NavLink, Outlet } from 'react-router'
import { CookingPot, ListChecks, NotebookPen, Sun, X } from 'lucide-react'
import { useSession } from '../features/auth/session'
import { LoginPage } from '../features/auth/LoginPage'
import { useBootstrap } from '../lib/queries'
import { onError } from '../lib/errors'
import { cx } from './ui'

export function AppShell() {
  const session = useSession()
  if (session === undefined) return <Loading />
  if (session === null) return <LoginPage />
  return <SignedIn />
}

function SignedIn() {
  const { ready, error } = useBootstrap()
  return (
    <div className="mx-auto min-h-dvh max-w-md pb-28">
      <ErrorBanner />
      {ready ? <Outlet /> : error ? <p className="p-6 text-chili">Couldn't load your data: {error.message}</p> : <Loading />}
      <BottomNav />
    </div>
  )
}

function Loading() {
  return <p className="p-6 text-muted">Loading…</p>
}

const TABS = [
  { to: '/', label: 'Today', icon: Sun },
  { to: '/meals', label: 'Meals', icon: CookingPot },
  { to: '/tracker', label: 'Tracker', icon: ListChecks },
  { to: '/notes', label: 'Notes', icon: NotebookPen },
]

function BottomNav() {
  return (
    <nav className="pb-safe fixed inset-x-0 bottom-0 z-20 border-t border-line bg-surface/95 backdrop-blur">
      <ul className="mx-auto flex max-w-md">
        {TABS.map(({ to, label, icon: Icon }) => (
          <li key={to} className="flex-1">
            <NavLink
              to={to}
              end={to === '/'}
              className={({ isActive }) =>
                cx('flex flex-col items-center gap-0.5 pt-2 pb-1 text-[12px] font-semibold', isActive ? 'text-leaf' : 'text-muted')
              }
            >
              {({ isActive }) => (
                <>
                  <span className={cx('grid h-7 w-14 place-items-center rounded-full transition-colors', isActive && 'bg-leaf-soft')}>
                    <Icon size={20} strokeWidth={isActive ? 2.4 : 2} />
                  </span>
                  {label}
                </>
              )}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  )
}

function ErrorBanner() {
  const [message, setMessage] = useState<string | null>(null)
  useEffect(() => onError(setMessage), [])
  if (!message) return null
  return (
    <div role="alert" className="sticky top-0 z-30 flex items-start gap-3 bg-chili-soft px-5 py-3 text-sm text-chili">
      <p className="flex-1">Couldn't save: {message}</p>
      <button onClick={() => setMessage(null)} aria-label="Dismiss"><X size={18} /></button>
    </div>
  )
}
