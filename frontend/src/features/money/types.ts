// Shapes of /api/money (backend/Hearth.Api/Money/Contracts.cs). Amounts are whole paise; dates 'yyyy-MM-dd'.

export type AccountKind = 'bank' | 'cash' | 'wallet' | 'card' | 'loan'
export type EntryType = 'expense' | 'income' | 'transfer' | 'invest' | 'redeem' | 'adjustment'
export type RecurringType = 'expense' | 'income' | 'transfer' | 'invest'
export type HoldingKind = 'mutual_fund' | 'stock' | 'fd' | 'rd' | 'ppf' | 'epf' | 'nps' | 'gold' | 'bond' | 'other'
export type OccurrenceStatus = 'paid' | 'unconfirmed' | 'skipped' | 'overdue' | 'due' | 'upcoming'

export const ACCOUNT_KIND_LABELS: Record<AccountKind, string> = {
  bank: 'Bank account',
  cash: 'Cash',
  wallet: 'Wallet',
  card: 'Credit card',
  loan: 'Loan',
}

export const HOLDING_KIND_LABELS: Record<HoldingKind, string> = {
  mutual_fund: 'Mutual fund',
  stock: 'Stocks',
  fd: 'Fixed deposit',
  rd: 'Recurring deposit',
  ppf: 'PPF',
  epf: 'EPF',
  nps: 'NPS',
  gold: 'Gold',
  bond: 'Bonds',
  other: 'Other',
}

export const EVERY_LABELS: Record<string, string> = {
  '': 'One-off',
  '1': 'Monthly',
  '2': 'Every 2 months',
  '3': 'Every 3 months',
  '6': 'Every 6 months',
  '12': 'Yearly',
}

export interface CardStatement {
  statement_date: string
  due_date: string | null
  statement_paise: number
  paid_since_paise: number
  amount_due_paise: number
  estimated: boolean
  owed_paise: number
  available_paise: number | null
  utilisation: number | null
}

export interface AccountView {
  id: string
  name: string
  kind: AccountKind
  institution: string | null
  last4: string | null
  opening_amount_paise: number
  opening_date: string
  credit_limit_paise: number | null
  statement_day: number | null
  due_day: number | null
  archived: boolean
  sort_order: number
  notes: string | null
  balance_paise: number
  owed_paise: number | null
  statement: CardStatement | null
}

export type AccountInput = Pick<
  AccountView,
  'name' | 'kind' | 'institution' | 'last4' | 'opening_amount_paise' | 'opening_date' | 'credit_limit_paise' | 'statement_day' | 'due_day' | 'archived' | 'sort_order' | 'notes'
>

/** Creating a card: also add its monthly bill, paid from this account. */
export type NewAccountInput = AccountInput & { create_bill_from_account_id?: string }

export interface DeleteResult { deleted: boolean; archived: boolean }

export interface CategoryView {
  id: string
  name: string
  kind: 'expense' | 'income'
  parent_id: string | null
  archived: boolean
  sort_order: number
  entry_count: number
  children: CategoryView[]
}

export interface CategoryInput { name: string; kind?: 'expense' | 'income'; parent_id: string | null; archived: boolean; sort_order?: number }

export interface EntryView {
  id: string
  date: string
  type: EntryType
  amount_paise: number
  flow: 'in' | 'out' | 'move'
  account_id: string
  account_name: string
  to_account_id: string | null
  to_account_name: string | null
  holding_id: string | null
  holding_name: string | null
  category_id: string | null
  category_name: string | null
  parent_category_name: string | null
  tags: string[]
  payee: string | null
  note: string | null
  recurring_id: string | null
  due_date: string | null
  status: 'confirmed' | 'unconfirmed' | 'skipped'
  created_at: string
}

export interface EntryInput {
  date: string
  type: EntryType
  amount_paise: number
  account_id: string
  to_account_id: string | null
  holding_id: string | null
  category_id: string | null
  tags: string[]
  payee: string | null
  note: string | null
}

export interface DayGroup { date: string; spend_paise: number; income_paise: number; entries: EntryView[] }
export interface EntryPage { days: DayGroup[]; next_cursor: number | null; total: number; spend_paise: number; income_paise: number }
export interface EntryFilter { month?: string; account_id?: string; category_id?: string; tag?: string; type?: string; q?: string }
export interface TagCount { tag: string; count: number }

export interface RecurringView {
  id: string
  name: string
  type: RecurringType
  amount_paise: number | null
  account_id: string
  account_name: string
  to_account_id: string | null
  to_account_name: string | null
  holding_id: string | null
  holding_name: string | null
  category_id: string | null
  category_name: string | null
  tags: string[]
  first_due: string
  every_months: number | null
  ends_on: string | null
  remind_days: number
  autopay: boolean
  active: boolean
  link: string | null
  notes: string | null
  next_due: string | null
  next_status: OccurrenceStatus | null
}

export type RecurringInput = Pick<
  RecurringView,
  'name' | 'type' | 'amount_paise' | 'account_id' | 'to_account_id' | 'holding_id' | 'category_id' | 'tags' | 'first_due' | 'every_months' | 'ends_on' | 'remind_days' | 'autopay' | 'active' | 'link' | 'notes'
>

export interface RecurringDetail { item: RecurringView; history: EntryView[]; calendar_url: string }

export interface OccurrenceView {
  recurring_id: string
  name: string
  type: RecurringType
  due_date: string
  status: OccurrenceStatus
  amount_paise: number | null
  suggested_amount_paise: number | null
  varies: boolean
  autopay: boolean
  account_id: string
  account_name: string
  to_account_name: string | null
  entry_id: string | null
  paid_on: string | null
  link: string | null
}

export interface MonthTotals {
  to_pay_paise: number
  varying_unpaid: number
  paid_paise: number
  income_expected_paise: number
  income_received_paise: number
}

export interface BillsView {
  month: string
  totals: MonthTotals
  overdue: OccurrenceView[]
  unconfirmed: OccurrenceView[]
  this_week: OccurrenceView[]
  later_this_month: OccurrenceView[]
  next_month: OccurrenceView[]
  paid_recently: OccurrenceView[]
}

export interface PayInput { amount_paise?: number; date?: string; account_id?: string }

export interface HoldingSummary {
  invested_paise: number
  value_paise: number
  estimated: boolean
  value_date: string | null
  gain_paise: number
  gain_ratio: number | null
}

export interface HoldingView {
  id: string
  name: string
  kind: HoldingKind
  institution: string | null
  opening_invested_paise: number
  maturity_date: string | null
  archived: boolean
  notes: string | null
  summary: HoldingSummary
}

export type HoldingInput = Pick<HoldingView, 'name' | 'kind' | 'institution' | 'opening_invested_paise' | 'maturity_date' | 'archived' | 'notes'>

export interface HoldingDetail {
  holding: HoldingView
  values: { date: string; value_paise: number }[]
  entries: EntryView[]
  sips: RecurringView[]
}

export interface HoldingsView { invested_paise: number; value_paise: number; gain_paise: number; holdings: HoldingView[] }

export interface SpendItem { key: string; id: string | null; name: string; amount_paise: number; count: number; has_children: boolean }
export interface SpendReport { month: string; by: 'category' | 'tag'; parent_id: string | null; parent_name: string | null; total_paise: number; items: SpendItem[] }
export interface MonthFlow { month: string; spend_paise: number; income_paise: number }

export interface NetWorth { total_paise: number; bank_cash_paise: number; investments_paise: number; cards_paise: number; loans_paise: number }

export interface Overview {
  today: string
  month: string
  net_worth: NetWorth
  accounts: AccountView[]
  spend_paise: number
  income_paise: number
  by_category: SpendItem[]
  trend: MonthFlow[]
  attention: OccurrenceView[]
  invested_paise: number
  investment_gain_paise: number
}

export interface ReconcileResult { account: AccountView; adjustment: EntryView | null }
