import { createBrowserRouter } from 'react-router'
import { AppShell } from './components/AppShell'
import { TodayPage } from './features/today/TodayPage'
import { MealsPage } from './features/meals/MealsPage'
import { DayPage } from './features/meals/DayPage'
import { RecipesPage } from './features/meals/RecipesPage'
import { RecipeForm } from './features/meals/RecipeForm'
import { TrackerPage } from './features/tracker/TrackerPage'
import { ActivityForm } from './features/tracker/ActivityForm'
import { NotesPage } from './features/notes/NotesPage'
import { NoteForm } from './features/notes/NoteForm'
import { SettingsPage } from './features/settings/SettingsPage'

export const router = createBrowserRouter([
  {
    element: <AppShell />,
    children: [
      { path: '/', element: <TodayPage /> },
      { path: '/meals', element: <MealsPage /> },
      { path: '/meals/day/:date', element: <DayPage /> },
      { path: '/recipes', element: <RecipesPage /> },
      { path: '/recipes/:id', element: <RecipeForm /> },
      { path: '/tracker', element: <TrackerPage /> },
      { path: '/tracker/:id', element: <ActivityForm /> },
      { path: '/notes', element: <NotesPage /> },
      { path: '/notes/:id', element: <NoteForm /> },
      { path: '/settings', element: <SettingsPage /> },
    ],
  },
])
