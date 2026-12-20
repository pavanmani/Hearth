import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import { CalendarPlus } from 'lucide-react'
import { Button, Field, PageHeader, Segmented } from '../../components/ui'
import { useRows, useWrite } from '../../lib/queries'
import { todayISO } from '../../lib/dates'
import type { New } from '../../lib/db'
import type { Note } from '../../lib/types'
import { googleCalendarUrl } from './gcal'

export function NoteForm() {
  const { id } = useParams()
  const isNew = id === 'new'
  const navigate = useNavigate()
  const notes = useRows('notes').data
  const write = useWrite('notes')
  const existing = notes?.find((n) => n.id === id)
  const [form, setForm] = useState<New<Note>>({ title: '', body: null, due_date: todayISO(), due_time: null, done: false, pinned: false })

  useEffect(() => {
    if (existing) {
      const { id: _id, created_at: _c, ...rest } = existing
      setForm({ ...rest, due_time: rest.due_time?.slice(0, 5) ?? null })
    }
  }, [existing])

  if (!isNew && notes && !existing) return <PageHeader back title="Note not found" />

  const set = <K extends keyof New<Note>>(k: K, v: New<Note>[K]) => setForm((f) => ({ ...f, [k]: v }))

  async function save(e: FormEvent) {
    e.preventDefault()
    const clean = { ...form, title: form.title.trim(), body: form.body?.trim() || null, due_date: form.due_date || null, due_time: form.due_date ? form.due_time || null : null }
    if (isNew) await write.insert([clean])
    else await write.update(id!, clean)
    navigate(-1)
  }

  async function remove() {
    if (!confirm(`Delete "${form.title}"?`)) return
    await write.remove(id!)
    navigate(-1)
  }

  const calendarUrl = form.title.trim() && form.due_date
    ? googleCalendarUrl({ title: form.title.trim(), details: form.body, date: form.due_date, time: form.due_time })
    : null

  return (
    <>
      <PageHeader back title={isNew ? 'New reminder' : 'Edit note'} />
      <form onSubmit={save} className="space-y-5 px-5 pb-8">
        <Field label="Title">
          <input required value={form.title} onChange={(e) => set('title', e.target.value)} placeholder="e.g. Renew gym membership" />
        </Field>
        <Field label="Details">
          <textarea rows={4} value={form.body ?? ''} onChange={(e) => set('body', e.target.value)} />
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="Date" hint="Leave empty for a plain note.">
            <input type="date" value={form.due_date ?? ''} onChange={(e) => set('due_date', e.target.value || null)} />
          </Field>
          <Field label="Time">
            <input type="time" disabled={!form.due_date} value={form.due_time ?? ''} onChange={(e) => set('due_time', e.target.value || null)} />
          </Field>
        </div>
        <Field label="Pin to the top of Notes">
          <Segmented label="Pinned" value={form.pinned ? 'yes' : 'no'} onChange={(v) => set('pinned', v === 'yes')} options={[{ value: 'no', label: 'Not pinned' }, { value: 'yes', label: 'Pinned' }]} />
        </Field>

        {calendarUrl && (
          <a href={calendarUrl} target="_blank" rel="noreferrer" className="flex min-h-11 items-center justify-center gap-2 rounded-full border border-line bg-surface px-4 text-[15px] font-semibold text-leaf">
            <CalendarPlus size={18} /> Add to Google Calendar
          </a>
        )}

        <div className="flex gap-3 pt-2">
          <Button type="submit" className="flex-1">{isNew ? 'Save reminder' : 'Save changes'}</Button>
          {!isNew && <Button type="button" variant="danger" onClick={remove}>Delete</Button>}
        </div>
      </form>
    </>
  )
}
