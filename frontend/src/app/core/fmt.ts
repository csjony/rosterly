/** Words and colours for the screens: dates, hours, money, people and positions. */

const POSITIONS: Record<string, { label: string; tone: string }> = {
  reception: { label: 'Reception', tone: 'sky' },
  nurse: { label: 'Nurse', tone: 'teal' },
  doctor: { label: 'Doctor', tone: 'violet' },
  assistant: { label: 'Healthcare assistant', tone: 'amber' },
};

export function positionLabel(position: string | null | undefined): string {
  if (!position) {
    return '';
  }
  return POSITIONS[position]?.label ?? position.charAt(0).toUpperCase() + position.slice(1);
}

/** A colour name for a position, used as a CSS class (tone-sky, tone-teal...). */
export function tone(position: string | null | undefined): string {
  return `tone-${POSITIONS[position ?? '']?.tone ?? 'slate'}`;
}

export const POSITION_ORDER = Object.keys(POSITIONS);

export function initials(name: string | null | undefined): string {
  return (name ?? '?')
    .replace(/^Dr /, '')
    .split(/\s+/)
    .map((w) => w.charAt(0))
    .slice(0, 2)
    .join('')
    .toUpperCase();
}

export function hours(minutes: number): string {
  const h = Math.floor(minutes / 60);
  const m = Math.round(minutes % 60);
  return m ? `${h}h ${m}m` : `${h}h`;
}

export function money(cents: number, currency = 'GBP'): string {
  return new Intl.NumberFormat('en-GB', {
    style: 'currency',
    currency,
    maximumFractionDigits: 0,
  }).format(cents / 100);
}

/** "Mon 4 Jan" for a 'YYYY-MM-DD' date. */
export function dayLabel(
  date: string,
  opts: Intl.DateTimeFormatOptions = { weekday: 'short', day: 'numeric', month: 'short' },
): string {
  return new Date(`${date}T12:00:00Z`).toLocaleDateString('en-GB', { ...opts, timeZone: 'UTC' });
}

export function rangeLabel(first: string, last: string): string {
  return first === last ? dayLabel(first) : `${dayLabel(first)} – ${dayLabel(last)}`;
}

/** "3 min ago", "yesterday", "Mon 4 Jan". */
export function ago(instant: string, now = Date.now()): string {
  const s = (now - Date.parse(instant)) / 1000;
  if (s < 60) return 'just now';
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  if (s < 172800) return 'yesterday';
  if (s < 7 * 86400) return `${Math.floor(s / 86400)} days ago`;
  return new Date(instant).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' });
}

export const LEAVE_TYPE: Record<string, string> = {
  ANNUAL: 'Annual leave',
  SICK: 'Sick leave',
  UNPAID: 'Unpaid leave',
};

export function today(timeZone: string): string {
  const p = Object.fromEntries(
    new Intl.DateTimeFormat('en-GB', {
      timeZone,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
    })
      .formatToParts(new Date())
      .map((x) => [x.type, x.value]),
  );
  return `${p['year']}-${p['month']}-${p['day']}`;
}
