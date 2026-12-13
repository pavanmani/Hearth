import { supabase } from './supabase'
import type { TableName, Tables } from './types'

export type New<T> = Omit<T, 'id' | 'created_at'>
export interface Range { column: string; from: string; to: string }

export interface Table<T extends { id: string }> {
  list(range?: Range): Promise<T[]>
  insert(rows: New<T>[]): Promise<T[]>
  update(id: string, patch: Partial<New<T>>): Promise<void>
  remove(id: string): Promise<void>
  /** Insert or update the row matching `conflict` columns (scoped to the current user). */
  upsert(row: Partial<New<T>>, conflict: (keyof T & string)[]): Promise<T>
}

function clean<T extends object>(o: T): T {
  return Object.fromEntries(Object.entries(o).filter(([, v]) => v !== undefined)) as T
}

function supabaseTable<K extends TableName>(name: K): Table<Tables[K]> {
  type T = Tables[K]
  const sb = supabase!
  const uid = async () => {
    const { data } = await sb.auth.getSession()
    const id = data.session?.user.id
    if (!id) throw new Error('Not signed in')
    return id
  }
  return {
    async list(range) {
      let q = sb.from(name).select('*')
      if (range) q = q.gte(range.column, range.from).lte(range.column, range.to)
      const { data, error } = await q
      if (error) throw error
      return data as T[]
    },
    async insert(rows) {
      const { data, error } = await sb.from(name).insert(rows.map(clean) as never).select()
      if (error) throw error
      return data as T[]
    },
    async update(id, patch) {
      const { error } = await sb.from(name).update(clean(patch) as never).eq('id', id)
      if (error) throw error
    },
    async remove(id) {
      const { error } = await sb.from(name).delete().eq('id', id)
      if (error) throw error
    },
    async upsert(row, conflict) {
      const { data, error } = await sb
        .from(name)
        .upsert(clean({ ...row, user_id: await uid() }) as never, { onConflict: ['user_id', ...conflict].join(',') })
        .select()
        .single()
      if (error) throw error
      return data as T
    },
  }
}

/** On-device storage used when Supabase is not configured. */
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

const table = <K extends TableName>(name: K) => (supabase ? supabaseTable(name) : localTable(name))

export const db: { [K in TableName]: Table<Tables[K]> } = {
  profiles: table('profiles'),
  recipes: table('recipes'),
  day_settings: table('day_settings'),
  meal_plans: table('meal_plans'),
  activities: table('activities'),
  activity_logs: table('activity_logs'),
  notes: table('notes'),
}
