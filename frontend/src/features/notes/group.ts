import { shift } from '../../lib/dates'
import type { Note } from '../../lib/types'

export interface NoteGroups {
  overdue: Note[]
  today: Note[]
  upcoming: Note[]
  later: Note[]
  undated: Note[]
  done: Note[]
}

const byDue = (a: Note, b: Note) => `${a.due_date}${a.due_time ?? '99'}`.localeCompare(`${b.due_date}${b.due_time ?? '99'}`)

/** Overdue, today, next 7 days, later, undated (pinned first), done. */
export function groupNotes(notes: Note[], today: string): NoteGroups {
  const open = notes.filter((n) => !n.done)
  const dated = open.filter((n) => n.due_date).sort(byDue)
  const week = shift(today, 7)
  return {
    overdue: dated.filter((n) => n.due_date! < today),
    today: dated.filter((n) => n.due_date === today),
    upcoming: dated.filter((n) => n.due_date! > today && n.due_date! <= week),
    later: dated.filter((n) => n.due_date! > week),
    undated: open
      .filter((n) => !n.due_date)
      .sort((a, b) => Number(b.pinned) - Number(a.pinned) || (b.created_at ?? '').localeCompare(a.created_at ?? '')),
    done: notes.filter((n) => n.done).sort((a, b) => (b.created_at ?? '').localeCompare(a.created_at ?? '')),
  }
}
