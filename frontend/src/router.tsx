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
import { OverviewPage } from './features/money/OverviewPage'
import { ActivityPage } from './features/money/ActivityPage'
import { EntryPage } from './features/money/EntryEditor'
import { BillsPage } from './features/money/BillsPage'
import { RecurringForm } from './features/money/RecurringForm'
import { AccountForm, AccountPage, AccountsPage } from './features/money/AccountsPage'
import { HoldingForm, HoldingPage, InvestPage } from './features/money/InvestPage'
import { CategoriesPage } from './features/money/CategoriesPage'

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
      { path: '/money', element: <OverviewPage /> },
      { path: '/money/activity', element: <ActivityPage /> },
      { path: '/money/tx/:id', element: <EntryPage /> },
      { path: '/money/bills', element: <BillsPage /> },
      { path: '/money/recurring/:id', element: <RecurringForm /> },
      { path: '/money/accounts', element: <AccountsPage /> },
      { path: '/money/accounts/new', element: <AccountForm /> },
      { path: '/money/accounts/:id', element: <AccountPage /> },
      { path: '/money/accounts/:id/edit', element: <AccountForm /> },
      { path: '/money/invest', element: <InvestPage /> },
      { path: '/money/invest/new', element: <HoldingForm /> },
      { path: '/money/invest/:id', element: <HoldingPage /> },
      { path: '/money/invest/:id/edit', element: <HoldingForm /> },
      { path: '/money/categories', element: <CategoriesPage /> },
      { path: '/settings', element: <SettingsPage /> },
    ],
  },
])
