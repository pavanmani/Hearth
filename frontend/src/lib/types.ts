export type Diet = 'veg' | 'egg'
export type Role = 'main' | 'side'
export type Category = 'pappu' | 'curry' | 'fry' | 'pulusu' | 'rice' | 'egg' | 'side'
export type RecipeStatus = 'favourite' | 'regular' | 'want_to_try'

export interface Recipe {
  id: string
  name: string
  role: Role
  diet: Diet
  category: Category
  protein_g: number
  status: RecipeStatus
  source_url: string | null
  notes: string | null
  created_at?: string
}

export interface DaySetting {
  id: string
  date: string
  is_egg_day: boolean
}

export interface MealPlan {
  id: string
  date: string
  slot: 'lunch'
  main_recipe_id: string | null
  side_recipe_ids: string[]
}

export type ActivityKind = 'checkbox' | 'timed'

export interface Activity {
  id: string
  name: string
  kind: ActivityKind
  target_minutes: number | null
  /** 0 = Sunday … 6 = Saturday */
  weekdays: number[]
  color: string
  active: boolean
  sort_order: number
  created_at?: string
}

export interface ActivityLog {
  id: string
  activity_id: string
  date: string
  done: boolean
  minutes: number
}

export interface Note {
  id: string
  title: string
  body: string | null
  due_date: string | null
  due_time: string | null
  done: boolean
  pinned: boolean
  created_at?: string
}

export interface Profile {
  id: string
  protein_target_g: number
  no_repeat_days: number
  egg_weekdays: number[]
  /** Nightly "settle your money" push; set by the server's defaults. */
  money_reminder_enabled?: boolean
  money_reminder_time?: string
}

export interface Tables {
  profiles: Profile
  recipes: Recipe
  day_settings: DaySetting
  meal_plans: MealPlan
  activities: Activity
  activity_logs: ActivityLog
  notes: Note
}
export type TableName = keyof Tables

export const CATEGORY_LABELS: Record<Category, string> = {
  pappu: 'Pappu & dal',
  curry: 'Curry',
  fry: 'Fry & poriyal',
  pulusu: 'Pulusu & rasam',
  rice: 'Rice dish',
  egg: 'Egg dish',
  side: 'Side',
}
