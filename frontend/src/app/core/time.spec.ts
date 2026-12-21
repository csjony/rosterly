import { addDays, localDate, localTime, weekDays, weekStart, zonedToInstant } from './time';

describe('time helpers', () => {
  it('finds the Monday of a week', () => {
    expect(weekStart('2027-01-07')).toBe('2027-01-04'); // Thursday
    expect(weekStart('2027-01-04')).toBe('2027-01-04'); // Monday
    expect(weekStart('2027-01-10')).toBe('2027-01-04'); // Sunday
    expect(weekDays('2026-12-28')).toEqual([
      '2026-12-28',
      '2026-12-29',
      '2026-12-30',
      '2026-12-31',
      '2027-01-01',
      '2027-01-02',
      '2027-01-03',
    ]);
    expect(addDays('2027-02-28', 1)).toBe('2027-03-01');
  });

  it('reads instants in the team time zone, not the browser zone', () => {
    expect(localTime('2027-07-01T08:00:00Z', 'Europe/London')).toBe('09:00');
    expect(localTime('2027-01-01T08:00:00Z', 'Europe/London')).toBe('08:00');
    expect(localDate('2027-01-01T23:30:00Z', 'Asia/Dhaka')).toBe('2027-01-02');
  });

  it('turns team wall-clock time into UTC, across daylight saving', () => {
    expect(zonedToInstant('2027-01-04', '09:00', 'Europe/London')).toBe('2027-01-04T09:00:00.000Z');
    expect(zonedToInstant('2027-07-05', '09:00', 'Europe/London')).toBe('2027-07-05T08:00:00.000Z');
    // Clocks go forward at 01:00 on 28 March 2027; 03:00 local is 02:00 UTC.
    expect(zonedToInstant('2027-03-28', '03:00', 'Europe/London')).toBe('2027-03-28T02:00:00.000Z');
    expect(zonedToInstant('2027-01-04', '09:00', 'Asia/Dhaka')).toBe('2027-01-04T03:00:00.000Z');
  });
});
