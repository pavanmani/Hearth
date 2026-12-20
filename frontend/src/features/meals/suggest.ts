import { differenceInCalendarDays, parseISO } from 'date-fns'
import { shift } from '../../lib/dates'
import type { MealPlan, Recipe, RecipeStatus } from '../../lib/types'

export interface SuggestInput {
  recipes: Recipe[]
  /** Existing plans, past and future. */
  plans: Pick<MealPlan, 'date' | 'main_recipe_id' | 'side_recipe_ids'>[]
  date: string
  isEggDay: boolean
  noRepeatDays: number
  proteinTargetG: number
  /** Mains to skip, e.g. the dish being re-rolled. */
  exclude?: string[]
  random?: () => number
}

export interface Suggestion {
  main: Recipe | null
  sides: Recipe[]
}

const STATUS_WEIGHT: Record<RecipeStatus, number> = { favourite: 3, regular: 2, want_to_try: 1.2 }

export const allowedOn = (isEggDay: boolean) => (r: Recipe) => isEggDay || r.diet === 'veg'

function weightedPick<T>(items: T[], weight: (t: T) => number, random: () => number): T | null {
  const total = items.reduce((s, t) => s + weight(t), 0)
  if (items.length === 0 || total <= 0) return null
  let roll = random() * total
  for (const t of items) {
    roll -= weight(t)
    if (roll < 0) return t
  }
  return items[items.length - 1]
}

export function suggestMain(input: SuggestInput): Recipe | null {
  const { recipes, plans, date, isEggDay, noRepeatDays, exclude = [], random = Math.random } = input
  const byId = new Map(recipes.map((r) => [r.id, r]))
  const mains = recipes.filter((r) => r.role === 'main' && allowedOn(isEggDay)(r) && !exclude.includes(r.id))
  if (mains.length === 0) return null

  // Dishes planned within the no-repeat window on either side of this date.
  const lastUsedGap = new Map<string, number>()
  for (const p of plans) {
    if (!p.main_recipe_id || p.date === date) continue
    const gap = Math.abs(differenceInCalendarDays(parseISO(p.date), parseISO(date)))
    const prev = lastUsedGap.get(p.main_recipe_id)
    if (prev === undefined || gap < prev) lastUsedGap.set(p.main_recipe_id, gap)
  }
  const fresh = mains.filter((r) => (lastUsedGap.get(r.id) ?? Infinity) > noRepeatDays)

  // If every dish was cooked recently, fall back to the ones used longest ago.
  const pool = fresh.length > 0 ? fresh : (() => {
    const oldest = Math.max(...mains.map((r) => lastUsedGap.get(r.id) ?? Infinity))
    return mains.filter((r) => (lastUsedGap.get(r.id) ?? Infinity) === oldest)
  })()

  const neighbourCategories = new Set(
    plans
      .filter((p) => p.date === shift(date, -1) || p.date === shift(date, 1))
      .map((p) => (p.main_recipe_id ? byId.get(p.main_recipe_id)?.category : undefined))
      .filter(Boolean),
  )

  return weightedPick(
    pool,
    (r) => STATUS_WEIGHT[r.status] * (neighbourCategories.has(r.category) ? 0.15 : 1),
    random,
  )
}

/** Adds up to two sides until the lunch reaches the protein target. */
export function suggestSides(
  main: Recipe | null,
  input: Pick<SuggestInput, 'recipes' | 'isEggDay' | 'proteinTargetG' | 'random'> & { recentSideIds?: string[] },
): Recipe[] {
  const { recipes, isEggDay, proteinTargetG, recentSideIds = [], random = Math.random } = input
  let total = main?.protein_g ?? 0
  const picked: Recipe[] = []
  let pool = recipes.filter((r) => r.role === 'side' && r.protein_g > 0 && allowedOn(isEggDay)(r))
  while (total < proteinTargetG && picked.length < 2 && pool.length > 0) {
    // Sides from the last couple of days are less likely, so the same one doesn't show up daily.
    const side = weightedPick(pool, (r) => r.protein_g * STATUS_WEIGHT[r.status] * (recentSideIds.includes(r.id) ? 0.25 : 1), random)!
    picked.push(side)
    total += side.protein_g
    pool = pool.filter((r) => r.id !== side.id)
  }
  return picked
}

export function suggest(input: SuggestInput): Suggestion {
  const main = suggestMain(input)
  const near = new Set([-2, -1, 1, 2].map((d) => shift(input.date, d)))
  const recentSideIds = input.plans.filter((p) => near.has(p.date)).flatMap((p) => p.side_recipe_ids)
  return { main, sides: suggestSides(main, { ...input, recentSideIds }) }
}

/** Fills every date that has no main yet; each pick counts toward the next one's no-repeat check. */
export function planDays(
  dates: { date: string; isEggDay: boolean }[],
  input: Omit<SuggestInput, 'date' | 'isEggDay'>,
): { date: string; suggestion: Suggestion }[] {
  const plans = [...input.plans]
  const out: { date: string; suggestion: Suggestion }[] = []
  for (const { date, isEggDay } of dates) {
    if (plans.some((p) => p.date === date && p.main_recipe_id)) continue
    const suggestion = suggest({ ...input, plans, date, isEggDay })
    if (!suggestion.main) continue
    plans.push({ date, main_recipe_id: suggestion.main.id, side_recipe_ids: suggestion.sides.map((s) => s.id) })
    out.push({ date, suggestion })
  }
  return out
}

export function lunchProtein(plan: Pick<MealPlan, 'main_recipe_id' | 'side_recipe_ids'> | undefined, byId: Map<string, Recipe>) {
  if (!plan) return 0
  const ids = [plan.main_recipe_id, ...plan.side_recipe_ids].filter((x): x is string => !!x)
  return ids.reduce((s, id) => s + (byId.get(id)?.protein_g ?? 0), 0)
}
