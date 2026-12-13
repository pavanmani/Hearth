import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useParams } from 'react-router'
import { Check } from 'lucide-react'
import { Button, Field, PageHeader, Segmented, cx } from '../../components/ui'
import { useRows, useWrite } from '../../lib/queries'
import type { New } from '../../lib/db'
import type { Activity } from '../../lib/types'
import { ACTIVITY_COLORS } from '../../data/starterActivities'

const DAYS = [1, 2, 3, 4, 5, 6, 0]
const DAY_NAMES = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday']

export function ActivityForm() {
  const { id } = useParams()
  const isNew = id === 'new'
  const navigate = useNavigate()
  const activities = useRows('activities').data
  const write = useWrite('activities')
  const existing = activities?.find((a) => a.id === id)
  const [form, setForm] = useState<New<Activity>>({
    name: '', kind: 'checkbox', target_minutes: 30, weekdays: [0, 1, 2, 3, 4, 5, 6], color: ACTIVITY_COLORS[0], active: true, sort_order: activities?.length ?? 0,
  })

  useEffect(() => {
    if (existing) {
      const { id: _id, created_at: _c, ...rest } = existing
      setForm(rest)
    }
  }, [existing])

  if (!isNew && activities && !existing) return <PageHeader back title="Habit not found" />

  const set = <K extends keyof New<Activity>>(k: K, v: New<Activity>[K]) => setForm((f) => ({ ...f, [k]: v }))
  const toggleDay = (d: number) => set('weekdays', form.weekdays.includes(d) ? form.weekdays.filter((x) => x !== d) : [...form.weekdays, d].sort())

  async function save(e: FormEvent) {
    e.preventDefault()
    const clean = { ...form, name: form.name.trim(), target_minutes: form.kind === 'timed' ? form.target_minutes || 30 : null }
    if (isNew) await write.insert([clean])
    else await write.update(id!, clean)
    navigate(-1)
  }

  async function remove() {
    if (!confirm(`Delete ${form.name} and all its history? To keep the history, pause it instead.`)) return
    await write.remove(id!)
    navigate(-1)
  }

  return (
    <>
      <PageHeader back title={isNew ? 'New habit' : 'Edit habit'} />
      <form onSubmit={save} className="space-y-5 px-5 pb-8">
        <Field label="Name">
          <input required value={form.name} onChange={(e) => set('name', e.target.value)} placeholder="e.g. Gym, Study, Walk" />
        </Field>
        <Field label="How you log it">
          <Segmented label="How you log it" value={form.kind} onChange={(v) => set('kind', v)} options={[{ value: 'checkbox', label: 'Done / not done' }, { value: 'timed', label: 'Minutes' }]} />
        </Field>
        {form.kind === 'timed' && (
          <Field label="Daily goal (minutes)">
            <input type="number" inputMode="numeric" min={5} step={5} value={form.target_minutes ?? 30} onChange={(e) => set('target_minutes', Number(e.target.value))} />
          </Field>
        )}
        <fieldset>
          <legend className="mb-1.5 text-sm font-semibold">Days</legend>
          <div className="flex gap-1.5">
            {DAYS.map((d) => (
              <button
                key={d}
                type="button"
                aria-pressed={form.weekdays.includes(d)}
                aria-label={DAY_NAMES[d]}
                onClick={() => toggleDay(d)}
                className={cx('h-11 flex-1 rounded-xl border text-sm font-semibold', form.weekdays.includes(d) ? 'border-leaf bg-leaf text-white' : 'border-line bg-surface text-muted')}
              >
                {DAY_NAMES[d][0]}
              </button>
            ))}
          </div>
        </fieldset>
        <fieldset>
          <legend className="mb-1.5 text-sm font-semibold">Colour</legend>
          <div className="flex gap-3">
            {ACTIVITY_COLORS.map((c) => (
              <button key={c} type="button" aria-label={`Colour ${c}`} aria-pressed={form.color === c} onClick={() => set('color', c)} className="grid size-11 place-items-center rounded-full text-white" style={{ background: c }}>
                {form.color === c && <Check size={20} strokeWidth={3} />}
              </button>
            ))}
          </div>
        </fieldset>
        {!isNew && (
          <Field label="Status">
            <Segmented label="Status" value={form.active ? 'on' : 'off'} onChange={(v) => set('active', v === 'on')} options={[{ value: 'on', label: 'Tracking' }, { value: 'off', label: 'Paused' }]} />
          </Field>
        )}
        <div className="flex gap-3 pt-2">
          <Button type="submit" className="flex-1" disabled={form.weekdays.length === 0}>{isNew ? 'Add habit' : 'Save changes'}</Button>
          {!isNew && <Button type="button" variant="danger" onClick={remove}>Delete</Button>}
        </div>
      </form>
    </>
  )
}
