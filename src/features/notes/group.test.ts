import { describe, expect, it } from 'vitest'
import { groupNotes } from './group'
import type { Note } from '../../lib/types'

const note = (p: Partial<Note>): Note => ({ id: Math.random().toString(), title: 't', body: null, due_date: null, due_time: null, done: false, pinned: false, ...p })

describe('groupNotes', () => {
  it('sorts notes into overdue, today, next 7 days, later and undated', () => {
    const g = groupNotes(
      [
        note({ title: 'old', due_date: '2026-12-10' }),
        note({ title: 'now-late', due_date: '2026-12-12', due_time: '18:00' }),
        note({ title: 'now-early', due_date: '2026-12-12', due_time: '08:00' }),
        note({ title: 'soon', due_date: '2026-12-19' }),
        note({ title: 'far', due_date: '2026-12-20' }),
        note({ title: 'idea' }),
        note({ title: 'pinned', pinned: true }),
        note({ title: 'finished', due_date: '2026-12-01', done: true }),
      ],
      '2026-12-12',
    )
    expect(g.overdue.map((n) => n.title)).toEqual(['old'])
    expect(g.today.map((n) => n.title)).toEqual(['now-early', 'now-late'])
    expect(g.upcoming.map((n) => n.title)).toEqual(['soon'])
    expect(g.later.map((n) => n.title)).toEqual(['far'])
    expect(g.undated.map((n) => n.title)).toEqual(['pinned', 'idea'])
    expect(g.done.map((n) => n.title)).toEqual(['finished'])
  })
})
