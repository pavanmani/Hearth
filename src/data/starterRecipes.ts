import type { New } from '../lib/db'
import type { Category, Diet, Recipe, RecipeStatus, Role } from '../lib/types'

// Protein is a rough per-serving estimate; edit any value in the app.
const r = (
  name: string,
  category: Category,
  protein_g: number,
  opts: { diet?: Diet; role?: Role; status?: RecipeStatus; notes?: string } = {},
): New<Recipe> => ({
  name,
  category,
  protein_g,
  diet: opts.diet ?? 'veg',
  role: opts.role ?? 'main',
  status: opts.status ?? 'regular',
  source_url: null,
  notes: opts.notes ?? null,
})

const egg = { diet: 'egg' } as const
const side = { role: 'side' } as const

export const starterRecipes: New<Recipe>[] = [
  // Pappu & dal
  r('Tomato pappu', 'pappu', 12, { status: 'favourite' }),
  r('Palakura pappu', 'pappu', 13),
  r('Gongura pappu', 'pappu', 12, { status: 'favourite' }),
  r('Mamidikaya pappu', 'pappu', 11),
  r('Dosakaya pappu', 'pappu', 11),
  r('Sorakaya pappu', 'pappu', 11),
  r('Mudda pappu with avakaya', 'pappu', 12),
  r('Sambar', 'pappu', 9, { status: 'favourite' }),
  // Curries
  r('Gutti vankaya kura', 'curry', 5, { status: 'favourite' }),
  r('Vankaya tomato kura', 'curry', 4),
  r('Aloo tomato kura', 'curry', 4),
  r('Mixed veg kurma', 'curry', 6),
  r('Senagala kura (chana curry)', 'curry', 14),
  r('Rajma curry', 'curry', 13),
  r('Paneer curry', 'curry', 18),
  // Fries & poriyal
  r('Bendakaya vepudu', 'fry', 3, { status: 'favourite' }),
  r('Dondakaya vepudu', 'fry', 3),
  r('Aloo fry', 'fry', 3),
  r('Beans poriyal', 'fry', 4),
  r('Cabbage poriyal', 'fry', 4),
  // Pulusu & rasam
  r('Bendakaya pulusu', 'pulusu', 4),
  r('Majjiga pulusu', 'pulusu', 7),
  r('Chamagadda pulusu', 'pulusu', 4),
  r('Ulavacharu', 'pulusu', 10, { status: 'want_to_try' }),
  r('Tomato rasam', 'pulusu', 3),
  // Rice dishes
  r('Pulihora', 'rice', 6),
  r('Tomato rice', 'rice', 6),
  r('Lemon rice', 'rice', 6),
  r('Bisi bele bath', 'rice', 12, { status: 'want_to_try' }),
  // Egg mains
  r('Kodiguddu pulusu', 'egg', 14, { ...egg, status: 'favourite' }),
  r('Egg masala curry', 'egg', 14, egg),
  r('Guddu vepudu (egg fry)', 'egg', 13, egg),
  r('Tomato egg curry', 'egg', 13, egg),
  r('Egg bhurji', 'egg', 13, egg),
  r('Egg fried rice', 'rice', 12, { ...egg, status: 'want_to_try' }),
  // Sides
  r('Omelette', 'side', 12, { ...side, ...egg }),
  r('Boiled eggs (2)', 'side', 12, { ...side, ...egg }),
  r('Curd', 'side', 8, side),
  r('Raita', 'side', 6, side),
  r('Sprouts salad', 'side', 9, side),
  r('Paneer bhurji', 'side', 14, side),
  r('Roasted chana', 'side', 7, side),
  r('Buttermilk', 'side', 4, side),
]
