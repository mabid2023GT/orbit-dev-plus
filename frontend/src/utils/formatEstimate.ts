const HOURS_PER_DAY = 8

export function formatHours(hours: number): string {
  if (!hours || hours <= 0) return '—'
  if (hours >= HOURS_PER_DAY) {
    const days = hours / HOURS_PER_DAY
    return days % 1 === 0 ? `${days}d` : `${days.toFixed(1)}d`
  }
  return hours % 1 === 0 ? `${hours}h` : `${hours.toFixed(1)}h`
}

export function formatSpeedup(human: number, vibe: number): string {
  if (!human || !vibe || vibe <= 0 || human <= vibe) return ''
  const ratio = human / vibe
  return `${ratio.toFixed(1)}x faster`
}
