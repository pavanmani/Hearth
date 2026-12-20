import { useEffect, useState } from 'react'

interface ToastMessage { id: number; text: string; undo?: () => void }
type Listener = (t: ToastMessage) => void
const listeners = new Set<Listener>()
let next = 0

/** A short message above the bottom nav, optionally with an Undo button. */
export function showToast(text: string, undo?: () => void) {
  const t = { id: ++next, text, undo }
  listeners.forEach((l) => l(t))
}

export function Toaster() {
  const [toast, setToast] = useState<ToastMessage | null>(null)
  useEffect(() => {
    const l: Listener = (t) => setToast(t)
    listeners.add(l)
    return () => void listeners.delete(l)
  }, [])
  useEffect(() => {
    if (!toast) return
    const timer = setTimeout(() => setToast((t) => (t?.id === toast.id ? null : t)), 5000)
    return () => clearTimeout(timer)
  }, [toast])
  if (!toast) return null
  return (
    <div role="status" className="fixed inset-x-0 bottom-24 z-40 mx-auto flex max-w-md justify-center px-4">
      <div className="flex min-h-12 w-full items-center gap-3 rounded-2xl bg-ink px-4 text-[15px] text-white shadow-lg">
        <p className="flex-1 py-3">{toast.text}</p>
        {toast.undo && (
          <button
            className="min-h-11 px-2 font-semibold text-yolk"
            onClick={() => {
              toast.undo?.()
              setToast(null)
            }}
          >
            Undo
          </button>
        )}
      </div>
    </div>
  )
}
