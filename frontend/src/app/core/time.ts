/**
 * Date helpers that work in the team's time zone, whatever zone the browser is in.
 * Calendar dates are plain 'YYYY-MM-DD' strings; instants are ISO strings in UTC.
 */

export function addDays(date: string, days: number): string {
  const d = new Date(`${date}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

/** The Monday on or before the given date. */
export function weekStart(date: string): string {
  const day = new Date(`${date}T00:00:00Z`).getUTCDay(); // 0 = Sunday
  return addDays(date, -((day + 6) % 7));
}

export function weekDays(monday: string): string[] {
  return Array.from({ length: 7 }, (_, i) => addDays(monday, i));
}

function parts(instant: Date, timeZone: string): Record<string, string> {
  const fmt = new Intl.DateTimeFormat('en-GB', {
    timeZone,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
  return Object.fromEntries(fmt.formatToParts(instant).map((p) => [p.type, p.value]));
}

/** The calendar date an instant falls on in a time zone. */
export function localDate(instant: string, timeZone: string): string {
  const p = parts(new Date(instant), timeZone);
  return `${p['year']}-${p['month']}-${p['day']}`;
}

/** 'HH:mm' wall-clock time of an instant in a time zone. */
export function localTime(instant: string, timeZone: string): string {
  const p = parts(new Date(instant), timeZone);
  return `${p['hour']}:${p['minute']}`;
}

/**
 * The UTC instant for a wall-clock time in a time zone. Finds the zone's offset at that
 * moment and corrects once more, which is enough across daylight saving changes.
 */
export function zonedToInstant(date: string, time: string, timeZone: string): string {
  const wanted = Date.parse(`${date}T${time}:00Z`);
  let guess = wanted;
  for (let i = 0; i < 2; i++) {
    const p = parts(new Date(guess), timeZone);
    const shown = Date.parse(
      `${p['year']}-${p['month']}-${p['day']}T${p['hour']}:${p['minute']}:00Z`,
    );
    guess += wanted - shown;
  }
  return new Date(guess).toISOString();
}

export function hoursBetween(startsAt: string, endsAt: string): number {
  return (Date.parse(endsAt) - Date.parse(startsAt)) / 3_600_000;
}
