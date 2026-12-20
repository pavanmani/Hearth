import { useMemo } from 'react'
import { differenceInCalendarDays, parseISO } from 'date-fns'
import { useProfile, useRows, useWrite } from '../../lib/queries'
import { weekdayOf } from '../../lib/dates'
import { lunchProtein, planDays, suggest } from './suggest'

export function useMeals() {
  const recipes = useRows('recipes').data ?? []
  const plans = useRows('meal_plans').data ?? []
  const days = useRows('day_settings').data ?? []
  const profile = useProfile()
  const planWrite = useWrite('meal_plans')
  const dayWrite = useWrite('day_settings')

  const byId = useMemo(() => new Map(recipes.map((r) => [r.id, r])), [recipes])

  const planFor = (date: string) => plans.find((p) => p.date === date && p.slot === 'lunch')
  const isEggDay = (date: string) =>
    days.find((d) => d.date === date)?.is_egg_day ?? profile.egg_weekdays.includes(weekdayOf(date))

  const savePlan = (date: string, main_recipe_id: string | null, side_recipe_ids: string[]) =>
    planWrite.upsert({ date, slot: 'lunch', main_recipe_id, side_recipe_ids }, ['date', 'slot'])

  const base = { recipes, plans, noRepeatDays: profile.no_repeat_days, proteinTargetG: profile.protein_target_g }

  return {
    recipes,
    byId,
    profile,
    planFor,
    isEggDay,
    savePlan,
    setEggDay: (date: string, is_egg_day: boolean) => dayWrite.upsert({ date, is_egg_day }, ['date']),
    proteinFor: (date: string) => lunchProtein(planFor(date), byId),
    suggestFor: (date: string, exclude?: string[]) => suggest({ ...base, date, isEggDay: isEggDay(date), exclude }),
    fillDays: (dates: string[]) => {
      const filled = planDays(dates.map((date) => ({ date, isEggDay: isEggDay(date) })), base)
      return Promise.all(filled.map(({ date, suggestion }) => savePlan(date, suggestion.main!.id, suggestion.sides.map((s) => s.id))))
    },
    /** Days between `date` and the nearest other day this main is planned, or null. */
    lastPlannedGap: (recipeId: string, date: string) => {
      let best: number | null = null
      for (const p of plans) {
        if (p.main_recipe_id !== recipeId || p.date === date) continue
        const gap = differenceInCalendarDays(parseISO(date), parseISO(p.date))
        if (best === null || Math.abs(gap) < Math.abs(best)) best = gap
      }
      return best
    },
  }
}
