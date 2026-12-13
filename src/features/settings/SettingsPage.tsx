import { useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { LogOut } from 'lucide-react'
import { Button, Field, PageHeader, Section, cx } from '../../components/ui'
import { useProfile, useWrite } from '../../lib/queries'
import { isDemo, supabase } from '../../lib/supabase'

const DAYS = [1, 2, 3, 4, 5, 6, 0]
const DAY_NAMES = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday']

export function SettingsPage() {
  const profile = useProfile()
  const write = useWrite('profiles')
  const qc = useQueryClient()
  const [protein, setProtein] = useState(profile.protein_target_g)
  const [noRepeat, setNoRepeat] = useState(profile.no_repeat_days)

  useEffect(() => {
    setProtein(profile.protein_target_g)
    setNoRepeat(profile.no_repeat_days)
  }, [profile.protein_target_g, profile.no_repeat_days])

  const save = (changes: Parameters<typeof write.update>[1]) => profile.id && write.update(profile.id, changes)
  const toggleEggWeekday = (d: number) =>
    save({ egg_weekdays: profile.egg_weekdays.includes(d) ? profile.egg_weekdays.filter((x) => x !== d) : [...profile.egg_weekdays, d] })

  return (
    <>
      <PageHeader back title="Settings" />
      <Section>
        <div className="space-y-5 rounded-2xl bg-surface p-4">
          <Field label="Protein goal for lunch (g)" hint="Side suggestions top lunch up to this.">
            <input type="number" inputMode="numeric" min={0} value={protein} onChange={(e) => setProtein(Number(e.target.value))} onBlur={() => save({ protein_target_g: protein || 0 })} />
          </Field>
          <Field label="Don't repeat a dish within (days)" hint="Suggestions skip dishes planned this close to the day.">
            <input type="number" inputMode="numeric" min={0} max={60} value={noRepeat} onChange={(e) => setNoRepeat(Number(e.target.value))} onBlur={() => save({ no_repeat_days: noRepeat || 0 })} />
          </Field>
          <fieldset>
            <legend className="mb-1.5 text-sm font-semibold">Egg days by default</legend>
            <div className="flex gap-1.5">
              {DAYS.map((d) => (
                <button
                  key={d}
                  type="button"
                  aria-pressed={profile.egg_weekdays.includes(d)}
                  aria-label={DAY_NAMES[d]}
                  onClick={() => toggleEggWeekday(d)}
                  className={cx('h-11 flex-1 rounded-xl border text-sm font-semibold', profile.egg_weekdays.includes(d) ? 'border-turmeric bg-yolk text-[#7a5507]' : 'border-line bg-surface text-muted')}
                >
                  {DAY_NAMES[d][0]}
                </button>
              ))}
            </div>
            <p className="mt-1 text-[13px] text-muted">Days you pick start as egg days. The switch on any day still overrides this.</p>
          </fieldset>
        </div>
      </Section>
      <Section>
        {isDemo ? (
          <p className="px-1 text-[13px] text-muted">Demo mode: data is stored in this browser only.</p>
        ) : (
          <Button variant="secondary" className="w-full" onClick={async () => { await supabase!.auth.signOut(); qc.clear() }}>
            <LogOut size={18} /> Sign out
          </Button>
        )}
      </Section>
    </>
  )
}
