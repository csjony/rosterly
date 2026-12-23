import { buildGrid } from './grid';
import { Employee, Leave, Shift } from './models';

const people: Employee[] = [
  { id: 1, name: 'Priya Nair', role: 'EMPLOYEE', position: 'reception', contractMinutes: 2250 },
  { id: 2, name: 'Tom Becker', role: 'EMPLOYEE', position: 'reception', contractMinutes: 2250 },
];

function shift(id: number, employeeId: number | null, startsAt: string, endsAt: string): Shift {
  return {
    id,
    employeeId,
    employeeName: null,
    position: 'reception',
    startsAt,
    endsAt,
    note: null,
    version: 0,
  };
}

describe('buildGrid', () => {
  const days = ['2027-01-04', '2027-01-05', '2027-01-06'];

  it('puts shifts on the right person and day, with an open-shifts row last', () => {
    const shifts = [
      shift(1, 1, '2027-01-04T09:00:00Z', '2027-01-04T17:00:00Z'),
      shift(2, null, '2027-01-05T09:00:00Z', '2027-01-05T13:00:00Z'),
      // Starts late on the 5th in London, ends on the 6th: belongs to the 5th.
      shift(3, 2, '2027-01-05T22:00:00Z', '2027-01-06T06:00:00Z'),
    ];
    const rows = buildGrid(people, shifts, [], days, 'Europe/London');
    expect(rows.map((r) => r.employee?.name ?? 'open')).toEqual([
      'Priya Nair',
      'Tom Becker',
      'open',
    ]);
    expect(rows[0].cells[0].shifts.map((s) => s.id)).toEqual([1]);
    expect(rows[1].cells[1].shifts.map((s) => s.id)).toEqual([3]);
    expect(rows[1].cells[2].shifts).toEqual([]);
    expect(rows[2].cells[1].shifts.map((s) => s.id)).toEqual([2]);
    expect(rows[0].hours).toBe(8);
  });

  it('marks approved leave days', () => {
    const leave: Leave[] = [
      {
        id: 9,
        employeeId: 2,
        employeeName: 'Tom Becker',
        firstDay: '2027-01-05',
        lastDay: '2027-01-06',
        type: 'ANNUAL',
        status: 'APPROVED',
        reason: null,
        decisionNote: null,
        version: 1,
      },
    ];
    const rows = buildGrid(people, [], leave, days, 'Europe/London');
    expect(rows[1].cells.map((c) => !!c.onLeave)).toEqual([false, true, true]);
    expect(rows[0].cells.every((c) => c.onLeave === null)).toBe(true);
  });
});
