import { useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Button, Field, PageHeader, Section, cx } from '../../components/ui'
import { showToast } from '../../components/Toast'
import { reportError } from '../../lib/errors'
import { currentSubscription, disablePushOnThisDevice, enablePushOnThisDevice, pushStatus, pushSupported, sendTestPush } from '../../lib/push'
import { useProfile, useWrite } from '../../lib/queries'
import { isDemo } from '../../lib/db'

const DAYS = [1, 2, 3, 4, 5, 6, 0]
const DAY_NAMES = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday']

export function SettingsPage() {
  const profile = useProfile()
  const write = useWrite('profiles')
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
      {!isDemo && <MoneyReminder />}
      {isDemo && (
        <Section>
          <p className="px-1 text-[13px] text-muted">Demo mode: data is stored in this browser only.</p>
        </Section>
      )}
    </>
  )
}

/** The nightly "settle your money" push: when it goes out (stored on the server) and whether this phone gets it. */
function MoneyReminder() {
  const profile = useProfile()
  const write = useWrite('profiles')
  const status = useQuery({ queryKey: ['push-status'], queryFn: pushStatus })
  const device = useQuery({ queryKey: ['push-device'], queryFn: currentSubscription })
  const [time, setTime] = useState(profile.money_reminder_time ?? '21:30')
  const [busy, setBusy] = useState(false)
  useEffect(() => setTime(profile.money_reminder_time ?? '21:30'), [profile.money_reminder_time])

  const enabled = profile.money_reminder_enabled ?? true
  const permission = pushSupported() ? Notification.permission : 'unsupported'
  const run = async (work: () => Promise<unknown>) => {
    setBusy(true)
    try {
      await work()
    } catch (e) {
      reportError(e)
    } finally {
      setBusy(false)
      void device.refetch()
      void status.refetch()
    }
  }

  return (
    <Section title="Money reminder">
      <div className="space-y-4 rounded-2xl bg-surface p-4">
        <label className="flex min-h-11 items-center gap-3">
          <input type="checkbox" className="size-5 w-auto accent-leaf" checked={enabled} onChange={(e) => profile.id && write.update(profile.id, { money_reminder_enabled: e.target.checked })} />
          <span>Remind me every night to settle the day's money</span>
        </label>
        <Field label="At" hint="Sums up today's spending, what to confirm and bills due tomorrow.">
          <input type="time" value={time} disabled={!enabled} onChange={(e) => setTime(e.target.value)}
            onBlur={() => profile.id && time && write.update(profile.id, { money_reminder_time: time })} />
        </Field>
        {status.data && !status.data.configured ? (
          <p className="text-[13px] text-muted">Push isn't set up on the server yet: it needs the VAPID keys in .env (deploy/SERVER-SETUP.md).</p>
        ) : permission === 'unsupported' ? (
          <p className="text-[13px] text-muted">This browser can't receive notifications. On Android, open Hearth in Chrome and install it to the home screen.</p>
        ) : device.data ? (
          <div className="flex flex-wrap gap-2">
            <Button variant="secondary" disabled={busy} onClick={() => run(async () => {
              const r = await sendTestPush()
              showToast(r.sent > 0 ? `Sent to ${r.sent} device${r.sent > 1 ? 's' : ''}` : 'Nothing was delivered. Try turning it off and on here.')
            })}>Send a test</Button>
            <Button variant="ghost" disabled={busy} onClick={() => run(disablePushOnThisDevice)}>Stop on this phone</Button>
          </div>
        ) : (
          <>
            <Button disabled={busy || !status.data?.public_key} onClick={() => run(() => enablePushOnThisDevice(status.data!.public_key!))}>
              Get it on this phone
            </Button>
            {permission === 'denied' && <p className="text-[13px] text-chili">Notifications are blocked for this app. Allow them in the phone's settings, then try again.</p>}
          </>
        )}
      </div>
    </Section>
  )
}
