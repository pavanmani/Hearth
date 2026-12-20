import { Link } from 'react-router'
import { Check, Pin } from 'lucide-react'
import { cx } from '../../components/ui'
import { fmt, shift } from '../../lib/dates'
import { useWrite } from '../../lib/queries'
import type { Note } from '../../lib/types'

export function dueLabel(n: Note, today: string) {
  if (!n.due_date) return null
  const day =
    n.due_date === today ? 'Today' : n.due_date === shift(today, 1) ? 'Tomorrow' : n.due_date === shift(today, -1) ? 'Yesterday' : fmt(n.due_date, 'EEE d MMM')
  return n.due_time ? `${day}, ${n.due_time.slice(0, 5)}` : day
}

export function NoteRow({ note, today }: { note: Note; today: string }) {
  const write = useWrite('notes')
  const overdue = !note.done && !!note.due_date && note.due_date < today
  const label = dueLabel(note, today)
  return (
    <div className="flex items-start gap-3 px-4 py-3">
      <button
        role="checkbox"
        aria-checked={note.done}
        aria-label={`Mark ${note.title} done`}
        onClick={() => write.update(note.id, { done: !note.done })}
        className={cx('mt-0.5 grid size-7 shrink-0 place-items-center rounded-full border-2', note.done ? 'border-leaf bg-leaf text-white' : 'border-line text-transparent')}
      >
        <Check size={16} strokeWidth={3} />
      </button>
      <Link to={`/notes/${note.id}`} className="min-w-0 flex-1">
        <p className={cx('flex items-center gap-1.5', note.done && 'text-muted line-through')}>
          <span className="truncate">{note.title}</span>
          {note.pinned && <Pin size={14} className="shrink-0 text-turmeric" aria-label="Pinned" />}
        </p>
        {label && <p className={cx('text-[13px]', overdue ? 'font-semibold text-chili' : 'text-muted')}>{overdue ? `Overdue · ${label}` : label}</p>}
        {!label && note.body && <p className="truncate text-[13px] text-muted">{note.body}</p>}
      </Link>
    </div>
  )
}
