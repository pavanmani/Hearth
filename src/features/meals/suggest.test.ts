import { describe, expect, it } from 'vitest'
import { planDays, suggestMain, suggestSides } from './suggest'
import { shift } from '../../lib/dates'
import type { Recipe } from '../../lib/types'

let n = 0
const rec = (p: Partial<Recipe>): Recipe => ({
  id: `r${n++}`, name: 'x', role: 'main', diet: 'veg', category: 'curry', protein_g: 5,
  status: 'regular', source_url: null, notes: null, ...p,
})

const seq = (...vals: number[]) => { let i = 0; return () => vals[i++ % vals.length] }

describe('suggestMain', () => {
  const pappu = rec({ name: 'Tomato pappu', category: 'pappu' })
  const fry = rec({ name: 'Bendakaya vepudu', category: 'fry' })
  const eggCurry = rec({ name: 'Egg curry', category: 'egg', diet: 'egg' })
  const base = { recipes: [pappu, fry, eggCurry], plans: [], noRepeatDays: 10, proteinTargetG: 25 }

  it('never suggests egg dishes on a non-egg day', () => {
    for (let i = 0; i < 50; i++) {
      const m = suggestMain({ ...base, date: '2026-12-14', isEggDay: false })
      expect(m?.diet).toBe('veg')
    }
  })

  it('can suggest egg dishes on an egg day', () => {
    const seen = new Set<string>()
    for (let i = 0; i < 200; i++) seen.add(suggestMain({ ...base, date: '2026-12-14', isEggDay: true })!.id)
    expect(seen.has(eggCurry.id)).toBe(true)
  })

  it('skips dishes planned within the no-repeat window, before or after', () => {
    const plans = [
      { date: '2026-12-08', main_recipe_id: pappu.id, side_recipe_ids: [] },
      { date: '2026-12-20', main_recipe_id: fry.id, side_recipe_ids: [] },
    ]
    for (let i = 0; i < 30; i++) {
      expect(suggestMain({ ...base, plans, date: '2026-12-14', isEggDay: true })!.id).toBe(eggCurry.id)
    }
  })

  it('falls back to the least recently used dish when everything is recent', () => {
    const plans = [
      { date: '2026-12-13', main_recipe_id: pappu.id, side_recipe_ids: [] },
      { date: '2026-12-10', main_recipe_id: fry.id, side_recipe_ids: [] },
    ]
    expect(suggestMain({ ...base, plans, date: '2026-12-14', isEggDay: false })!.id).toBe(fry.id)
  })

  it('down-weights the same category as the neighbouring days', () => {
    const pappu2 = rec({ category: 'pappu' })
    const plans = [{ date: '2026-12-13', main_recipe_id: pappu.id, side_recipe_ids: [] }]
    let pappuCount = 0
    for (let i = 0; i < 400; i++) {
      const m = suggestMain({ ...base, recipes: [pappu, pappu2, fry], plans, date: '2026-12-14', isEggDay: false })
      if (m!.category === 'pappu') pappuCount++
    }
    expect(pappuCount).toBeLessThan(120)
  })
})

describe('suggestSides', () => {
  const omelette = rec({ role: 'side', diet: 'egg', protein_g: 12 })
  const curd = rec({ role: 'side', protein_g: 8 })
  const sprouts = rec({ role: 'side', protein_g: 9 })
  const recipes = [omelette, curd, sprouts]

  it('offers egg sides only on egg days', () => {
    const main = rec({ protein_g: 3 })
    for (let i = 0; i < 50; i++) {
      expect(suggestSides(main, { recipes, isEggDay: false, proteinTargetG: 25 }).some((s) => s.diet === 'egg')).toBe(false)
    }
  })

  it('adds nothing when the main already meets the target', () => {
    expect(suggestSides(rec({ protein_g: 30 }), { recipes, isEggDay: true, proteinTargetG: 25 })).toEqual([])
  })

  it('adds at most two sides', () => {
    expect(suggestSides(rec({ protein_g: 0 }), { recipes, isEggDay: true, proteinTargetG: 100, random: seq(0.1) }).length).toBe(2)
  })
})

describe('planDays', () => {
  it('fills a week without repeating a main', () => {
    const recipes = Array.from({ length: 12 }, (_, i) => rec({ category: (['pappu', 'curry', 'fry', 'pulusu'] as const)[i % 4] }))
    const dates = Array.from({ length: 7 }, (_, i) => ({ date: shift('2026-12-14', i), isEggDay: false }))
    const out = planDays(dates, { recipes, plans: [], noRepeatDays: 10, proteinTargetG: 25 })
    expect(out).toHaveLength(7)
    expect(new Set(out.map((o) => o.suggestion.main!.id)).size).toBe(7)
  })

  it('leaves days that already have a main', () => {
    const recipes = [rec({}), rec({})]
    const plans = [{ date: '2026-12-14', main_recipe_id: recipes[0].id, side_recipe_ids: [] }]
    const out = planDays([{ date: '2026-12-14', isEggDay: false }, { date: '2026-12-15', isEggDay: false }], {
      recipes, plans, noRepeatDays: 10, proteinTargetG: 25,
    })
    expect(out.map((o) => o.date)).toEqual(['2026-12-15'])
    expect(out[0].suggestion.main!.id).toBe(recipes[1].id)
  })
})

describe('side variety', () => {
  it('rarely repeats the side used the day before', () => {
    const paneer = rec({ role: 'side', protein_g: 14 })
    const curd = rec({ role: 'side', protein_g: 8 })
    const main = rec({ protein_g: 15 })
    let repeats = 0
    for (let i = 0; i < 400; i++) {
      const [side] = suggestSides(main, { recipes: [paneer, curd, main], isEggDay: false, proteinTargetG: 25, recentSideIds: [paneer.id] })
      if (side.id === paneer.id) repeats++
    }
    // Without the penalty paneer would win ~64% of the time; with it, ~30%.
    expect(repeats).toBeLessThan(180)
  })
})
