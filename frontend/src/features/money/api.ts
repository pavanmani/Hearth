import { useCallback, useState } from 'react'
import { useQuery, useQueryClient, type QueryKey } from '@tanstack/react-query'
import { request } from '../../lib/db'
import { reportError } from '../../lib/errors'
import type {
  AccountInput, AccountView, NewAccountInput, BillsView, CategoryInput, CategoryView, DeleteResult, EntryFilter, EntryInput, EntryPage, EntryView,
  HoldingDetail, HoldingInput, HoldingsView, MonthFlow, OccurrenceView, Overview, PayInput, ReconcileResult, RecurringDetail,
  RecurringInput, RecurringView, SpendReport, TagCount,
} from './types'

// A thin client for /api/money: every rule and number is computed by the server.

const m = (path: string) => `money/${path}`
const qs = (params: Record<string, string | number | undefined | null>) => {
  const p = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) if (v !== undefined && v !== null && v !== '') p.set(k, String(v))
  const s = p.toString()
  return s ? `?${s}` : ''
}

export const moneyApi = {
  overview: (month?: string) => request<Overview>('GET', m(`overview${qs({ month })}`)),
  attention: () => request<OccurrenceView[]>('GET', m('attention')),

  accounts: () => request<AccountView[]>('GET', m('accounts')),
  account: (id: string) => request<AccountView>('GET', m(`accounts/${id}`)),
  createAccount: (body: NewAccountInput) => request<AccountView>('POST', m('accounts'), body),
  updateAccount: (id: string, body: AccountInput) => request<AccountView>('PUT', m(`accounts/${id}`), body),
  deleteAccount: (id: string) => request<DeleteResult>('DELETE', m(`accounts/${id}`)),
  reconcile: (id: string, actual_paise: number, date?: string) => request<ReconcileResult>('POST', m(`accounts/${id}/reconcile`), { actual_paise, date }),

  categories: () => request<CategoryView[]>('GET', m('categories')),
  createCategory: (body: CategoryInput) => request<CategoryView>('POST', m('categories'), body),
  updateCategory: (id: string, body: CategoryInput) => request<CategoryView>('PUT', m(`categories/${id}`), body),
  deleteCategory: (id: string) => request<DeleteResult>('DELETE', m(`categories/${id}`)),

  entries: (f: EntryFilter, cursor = 0, limit = 50) => request<EntryPage>('GET', m(`transactions${qs({ ...f, cursor, limit })}`)),
  entry: (id: string) => request<EntryView>('GET', m(`transactions/${id}`)),
  createEntry: (body: EntryInput) => request<EntryView>('POST', m('transactions'), body),
  updateEntry: (id: string, body: EntryInput) => request<EntryView>('PUT', m(`transactions/${id}`), body),
  deleteEntry: (id: string) => request('DELETE', m(`transactions/${id}`)),
  tags: () => request<TagCount[]>('GET', m('tags')),

  recurringList: () => request<RecurringView[]>('GET', m('recurring')),
  recurring: (id: string) => request<RecurringDetail>('GET', m(`recurring/${id}`)),
  createRecurring: (body: RecurringInput) => request<RecurringDetail>('POST', m('recurring'), body),
  updateRecurring: (id: string, body: RecurringInput) => request<RecurringDetail>('PUT', m(`recurring/${id}`), body),
  deleteRecurring: (id: string) => request('DELETE', m(`recurring/${id}`)),

  bills: () => request<BillsView>('GET', m('bills')),
  pay: (rid: string, due: string, body: PayInput = {}) => request<EntryView>('POST', m(`bills/${rid}/${due}/pay`), body),
  confirm: (rid: string, due: string, body: PayInput = {}) => request<EntryView>('POST', m(`bills/${rid}/${due}/confirm`), body),
  skip: (rid: string, due: string) => request('POST', m(`bills/${rid}/${due}/skip`)),
  undo: (rid: string, due: string) => request('DELETE', m(`bills/${rid}/${due}`)),

  holdings: () => request<HoldingsView>('GET', m('holdings')),
  holding: (id: string) => request<HoldingDetail>('GET', m(`holdings/${id}`)),
  createHolding: (body: HoldingInput) => request<HoldingDetail>('POST', m('holdings'), body),
  updateHolding: (id: string, body: HoldingInput) => request<HoldingDetail>('PUT', m(`holdings/${id}`), body),
  deleteHolding: (id: string) => request<DeleteResult>('DELETE', m(`holdings/${id}`)),
  setValue: (id: string, value_paise: number, date?: string) => request<HoldingDetail>('PUT', m(`holdings/${id}/value`), { value_paise, date }),

  spend: (month: string, by: 'category' | 'tag', parent_id?: string | null) => request<SpendReport>('GET', m(`reports/spend${qs({ month, by, parent_id })}`)),
  trend: (months = 6, end?: string) => request<MonthFlow[]>('GET', m(`reports/trend${qs({ months, end })}`)),
}

/** Every money query lives under ['money', …], so one invalidation refreshes balances, bills and charts together. */
export const moneyKey = (...parts: unknown[]): QueryKey => ['money', ...parts]

export function useMoneyQuery<T>(key: unknown[], fn: () => Promise<T>, enabled = true) {
  return useQuery({ queryKey: moneyKey(...key), queryFn: fn, enabled })
}

/**
 * A write: runs it, reports a failure in the red banner (and returns undefined), and always
 * refetches every money view afterwards, since one entry changes balances, bills and reports.
 * Uses the query client directly, so an Undo in a toast still works after its row has gone.
 */
export function useMoneyWrite() {
  const qc = useQueryClient()
  const [pending, setPending] = useState(false)
  const run = useCallback(
    async <R,>(work: () => Promise<R>): Promise<R | undefined> => {
      setPending(true)
      try {
        return await work()
      } catch (e) {
        reportError(e)
        return undefined
      } finally {
        setPending(false)
        void qc.invalidateQueries({ queryKey: ['money'] })
      }
    },
    [qc],
  )
  return { pending, run }
}
