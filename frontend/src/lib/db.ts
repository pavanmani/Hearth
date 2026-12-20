import type { TableName, Tables } from './types'

export type New<T> = Omit<T, 'id' | 'created_at'>
export interface Range { column: string; from: string; to: string }

export interface Table<T extends { id: string }> {
  list(range?: Range): Promise<T[]>
  insert(rows: New<T>[]): Promise<T[]>
  update(id: string, patch: Partial<New<T>>): Promise<void>
  remove(id: string): Promise<void>
  /** Insert or update the row matching `conflict` columns. */
  upsert(row: Partial<New<T>>, conflict: (keyof T & string)[]): Promise<T>
}

function clean<T extends object>(o: T): T {
  return Object.fromEntries(Object.entries(o).filter(([, v]) => v !== undefined)) as T
}

/** Calls the Hearth API. HTTP error with the server's explanation (ASP.NET problem details) when there is one. */
export async function request<R = void>(method: string, path: string, body?: unknown): Promise<R> {
  const res = await fetch(`/api/${path}`, {
    method,
    headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  if (!res.ok) {
    const problem = await res.json().catch(() => null)
    throw new Error(problem?.detail ?? problem?.title ?? `${method} /api/${path} failed (${res.status})`)
  }
  return (res.status === 204 ? undefined : await res.json()) as R
}

/** The Hearth API (backend/Hearth.Api), served from the same origin as the app. */
function apiTable<K extends TableName>(name: K): Table<Tables[K]> {
  type T = Tables[K]
  return {
    list: (range) =>
      request<T[]>('GET', range ? `${name}?${new URLSearchParams({ from: range.from, to: range.to })}` : name),
    insert: (rows) => request<T[]>('POST', name, rows.map(clean)),
    update: (id, patch) => request('PATCH', `${name}/${id}`, clean(patch)),
    remove: (id) => request('DELETE', `${name}/${id}`),
    // The server knows each table's unique key, so `conflict` is only used by the local table.
    upsert: (row) => request<T>('PUT', name, clean(row)),
  }
}

/** On-device storage used in demo mode. */
function localTable<K extends TableName>(name: K): Table<Tables[K]> {
  type T = Tables[K]
  // Fixed internal prefix, independent of the app's name, so a rename keeps demo data.
  const storageKey = `planner:${name}`
  const read = (): T[] => JSON.parse(localStorage.getItem(storageKey) ?? '[]')
  const write = (rows: T[]) => localStorage.setItem(storageKey, JSON.stringify(rows))
  const make = (r: object) => ({ ...r, id: crypto.randomUUID(), created_at: new Date().toISOString() }) as unknown as T
  return {
    async list(range) {
      const rows = read()
      if (!range) return rows
      return rows.filter((r) => {
        const v = (r as unknown as Record<string, unknown>)[range.column] as string
        return v >= range.from && v <= range.to
      })
    },
    async insert(rows) {
      const made = rows.map(make)
      write([...read(), ...made])
      return made
    },
    async update(id, patch) {
      write(read().map((r) => (r.id === id ? { ...r, ...clean(patch) } : r)))
    },
    async remove(id) {
      write(read().filter((r) => r.id !== id))
    },
    async upsert(row, conflict) {
      const rows = read()
      const match = (r: T) => conflict.every((c) => r[c] === (row as Partial<T>)[c])
      const existing = rows.find(match)
      if (existing) {
        const updated = { ...existing, ...clean(row) } as T
        write(rows.map((r) => (r === existing ? updated : r)))
        return updated
      }
      const made = make(row)
      write([...rows, made])
      return made
    },
  }
}

/** Demo mode keeps everything in this browser (no server needed): set VITE_DEMO=true. */
export const isDemo = import.meta.env.VITE_DEMO === 'true'

const table = <K extends TableName>(name: K) => (isDemo ? localTable(name) : apiTable(name))

export const db: { [K in TableName]: Table<Tables[K]> } = {
  profiles: table('profiles'),
  recipes: table('recipes'),
  day_settings: table('day_settings'),
  meal_plans: table('meal_plans'),
  activities: table('activities'),
  activity_logs: table('activity_logs'),
  notes: table('notes'),
}
