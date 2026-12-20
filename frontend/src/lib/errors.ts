type Listener = (message: string | null) => void
const listeners = new Set<Listener>()

export function reportError(err: unknown) {
  const message = err instanceof Error ? err.message : String(err)
  console.error(err)
  listeners.forEach((l) => l(message))
}
export function onError(l: Listener) {
  listeners.add(l)
  return () => void listeners.delete(l)
}
