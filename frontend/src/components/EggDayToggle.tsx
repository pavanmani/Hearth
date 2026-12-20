import { cx } from './ui'

/** The day's diet switch. On: a fried egg slides across a yolk-tinted track. */
export function EggDayToggle({ isEggDay, onChange, compact }: { isEggDay: boolean; onChange: (v: boolean) => void; compact?: boolean }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={isEggDay}
      aria-label="Egg day"
      onClick={() => onChange(!isEggDay)}
      className={cx(
        'group relative flex items-center rounded-full transition-colors duration-300',
        compact ? 'h-9 w-[124px]' : 'h-12 w-[164px]',
        isEggDay ? 'bg-yolk' : 'bg-leaf-soft',
      )}
    >
      <span
        className={cx(
          'absolute font-semibold transition-all duration-300',
          compact ? 'text-[13px]' : 'text-[15px]',
          isEggDay ? 'left-4 text-[#7a5507]' : 'right-4 text-leaf',
        )}
      >
        {isEggDay ? 'Egg day' : 'Veg day'}
      </span>
      <span
        aria-hidden
        className={cx(
          'absolute top-1/2 grid -translate-y-1/2 place-items-center rounded-full transition-all duration-300 ease-out',
          compact ? 'size-7' : 'size-10',
          isEggDay
            ? cx('bg-white shadow-[0_1px_3px_rgba(122,85,7,0.35)]', compact ? 'left-[calc(100%-2rem)]' : 'left-[calc(100%-2.75rem)]')
            : cx('bg-leaf', compact ? 'left-1' : 'left-1'),
        )}
      >
        <span
          className={cx(
            'rounded-full transition-all duration-300',
            isEggDay ? 'bg-turmeric' : 'bg-leaf-soft/40',
            compact ? 'size-3' : 'size-4',
          )}
        />
      </span>
    </button>
  )
}
