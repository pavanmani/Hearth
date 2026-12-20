import { useEffect, useMemo, useRef } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { db, type New, type Range } from './db'
import { shift, todayISO } from './dates'
import { reportError } from './errors'
import type { Profile, TableName, Tables } from './types'
import { starterRecipes } from '../data/starterRecipes'
import { starterActivities } from '../data/starterActivities'

// Dated tables load a rolling window: enough history for no-repeat checks and streaks.
const windowRange: Range = { column: 'date', from: shift(todayISO(), -180), to: shift(todayISO(), 120) }
const ranges: Partial<Record<TableName, Range>> = {
  meal_plans: windowRange,
  day_settings: windowRange,
  activity_logs: windowRange,
}

export function useRows<K extends TableName>(name: K) {
  return useQuery({ queryKey: [name], queryFn: () => db[name].list(ranges[name]) })
}

/** Writes that update the cached list immediately, then re-sync from storage. */
export function useWrite<K extends TableName>(name: K) {
  const qc = useQueryClient()
  return useMemo(() => {
    type T = Tables[K]
    const key = [name]
    const patch = (fn: (rows: T[]) => T[]) => qc.setQueryData<T[]>(key, (old) => fn(old ?? []))
    const settle = () => qc.invalidateQueries({ queryKey: key })
    const run = async <R,>(work: () => Promise<R>): Promise<R | undefined> => {
      try {
        return await work()
      } catch (e) {
        reportError(e)
        return undefined
      } finally {
        void settle()
      }
    }
    return {
      insert: (rows: New<T>[]) => run(() => db[name].insert(rows)),
      update: (id: string, changes: Partial<New<T>>) => {
        patch((rows) => rows.map((r) => (r.id === id ? { ...r, ...changes } : r)))
        return run(() => db[name].update(id, changes))
      },
      remove: (id: string) => {
        patch((rows) => rows.filter((r) => r.id !== id))
        return run(() => db[name].remove(id))
      },
      upsert: (row: Partial<New<T>>, conflict: (keyof T & string)[]) => {
        const matches = (r: T) => conflict.every((c) => r[c] === (row as Partial<T>)[c])
        patch((rows) =>
          rows.some(matches)
            ? rows.map((r) => (matches(r) ? { ...r, ...row } : r))
            : [...rows, { ...row, id: `pending-${crypto.randomUUID()}` } as T],
        )
        return run(() => db[name].upsert(row, conflict))
      },
    }
  }, [qc, name])
}

export const DEFAULT_PROFILE: Omit<Profile, 'id'> = { protein_target_g: 25, no_repeat_days: 10, egg_weekdays: [] }

export function useProfile(): Profile {
  const { data } = useRows('profiles')
  return data?.[0] ?? { id: '', ...DEFAULT_PROFILE }
}

/** First run: create the profile and load starter recipes and habits. */
export function useBootstrap() {
  const { data: profiles, isError, error } = useRows('profiles')
  const qc = useQueryClient()
  const started = useRef(false)

  useEffect(() => {
    if (!profiles || profiles.length > 0 || started.current) return
    started.current = true
    ;(async () => {
      if ((await db.recipes.list()).length === 0) await db.recipes.insert(starterRecipes)
      if ((await db.activities.list()).length === 0) await db.activities.insert(starterActivities)
      await db.profiles.insert([DEFAULT_PROFILE])
      await qc.invalidateQueries()
    })().catch(reportError)
  }, [profiles, qc])

  return { ready: !!profiles && profiles.length > 0, error: isError ? error : null }
}
