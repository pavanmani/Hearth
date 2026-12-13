import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { Plus } from 'lucide-react'
import { PageHeader, Panel, Section } from '../../components/ui'
import { todayISO } from '../../lib/dates'
import { useRows, useWrite } from '../../lib/queries'
import { groupNotes } from './group'
import { NoteRow } from './NoteRow'
import type { Note } from '../../lib/types'

export function NotesPage() {
  const today = todayISO()
  const notes = useRows('notes').data ?? []
  const write = useWrite('notes')
  const g = groupNotes(notes, today)
  const [title, setTitle] = useState('')
  const [showDone, setShowDone] = useState(false)

  function quickAdd(e: FormEvent) {
    e.preventDefault()
    if (!title.trim()) return
    write.insert([{ title: title.trim(), body: null, due_date: null, due_time: null, done: false, pinned: false }])
    setTitle('')
  }

  const block = (heading: string, list: Note[]) =>
    list.length > 0 && (
      <Section title={heading}>
        <Panel>{list.map((n) => <NoteRow key={n.id} note={n} today={today} />)}</Panel>
      </Section>
    )

  const openCount = notes.length - g.done.length

  return (
    <>
      <PageHeader
        title="Notes"
        subtitle="Reminders and things to remember"
        action={
          <Link to="/notes/new" className="flex min-h-11 items-center gap-1.5 rounded-full bg-leaf px-4 text-[15px] font-semibold text-white">
            <Plus size={18} /> Reminder
          </Link>
        }
      />
      <form onSubmit={quickAdd} className="px-4 pb-6">
        <input aria-label="Quick note" placeholder="Jot down a note and press Enter" value={title} onChange={(e) => setTitle(e.target.value)} enterKeyHint="done" />
      </form>

      {openCount === 0 && <p className="px-5 pb-6 text-muted">Nothing here yet. Jot a note above, or add a dated reminder.</p>}
      {block('Overdue', g.overdue)}
      {block('Today', g.today)}
      {block('Next 7 days', g.upcoming)}
      {block('Later', g.later)}
      {block('Notes', g.undated)}

      {g.done.length > 0 && (
        <Section>
          <button className="px-1 text-sm font-semibold text-leaf" onClick={() => setShowDone(!showDone)}>
            {showDone ? 'Hide' : 'Show'} {g.done.length} done
          </button>
          {showDone && <Panel className="mt-2">{g.done.map((n) => <NoteRow key={n.id} note={n} today={today} />)}</Panel>}
        </Section>
      )}
    </>
  )
}
