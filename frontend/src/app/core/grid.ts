import { Employee, TeamLeave, Shift } from './models';
import { hoursBetween, localDate } from './time';

export interface GridRow {
  employee: Employee | null; // null = open shifts
  cells: { date: string; shifts: Shift[]; onLeave: TeamLeave | null }[];
  hours: number;
}

/** Arranges a week's shifts and leave into one row per employee plus a row for open shifts. */
export function buildGrid(
  employees: Employee[],
  shifts: Shift[],
  leave: TeamLeave[],
  days: string[],
  timeZone: string,
): GridRow[] {
  const rows: GridRow[] = employees.map((employee) => ({ employee, cells: [], hours: 0 }));
  rows.push({ employee: null, cells: [], hours: 0 });
  for (const row of rows) {
    const id = row.employee?.id ?? null;
    const mine = shifts.filter((s) => s.employeeId === id);
    row.cells = days.map((date) => ({
      date,
      shifts: mine.filter((s) => localDate(s.startsAt, timeZone) === date),
      onLeave:
        id === null
          ? null
          : (leave.find((l) => l.employeeId === id && l.firstDay <= date && date <= l.lastDay) ??
            null),
    }));
    row.hours = mine.reduce((sum, s) => sum + hoursBetween(s.startsAt, s.endsAt), 0);
  }
  return rows;
}
