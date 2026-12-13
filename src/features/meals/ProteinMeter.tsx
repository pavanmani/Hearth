export function ProteinMeter({ value, target }: { value: number; target: number }) {
  const pct = Math.min(100, Math.round((value / Math.max(target, 1)) * 100))
  const met = value >= target
  return (
    <div>
      <div className="flex justify-between text-sm">
        <span className="font-semibold">{value} g protein</span>
        <span className="text-muted">{met ? 'Target met' : `${target - value} g short of ${target} g`}</span>
      </div>
      <div className="mt-1.5 h-2 overflow-hidden rounded-full bg-leaf-soft" role="progressbar" aria-valuenow={value} aria-valuemax={target} aria-label="Protein">
        <div className={met ? 'h-full bg-leaf' : 'h-full bg-turmeric'} style={{ width: `${pct}%` }} />
      </div>
    </div>
  )
}
