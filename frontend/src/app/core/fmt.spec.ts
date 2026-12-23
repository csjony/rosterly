import { hours, initials, money, positionLabel, rangeLabel } from './fmt';

describe('fmt', () => {
  it('writes hours, money and dates the way people read them', () => {
    expect(hours(450)).toBe('7h 30m');
    expect(hours(480)).toBe('8h');
    expect(money(941400, 'GBP')).toBe('£9,414');
    expect(rangeLabel('2027-01-04', '2027-01-04')).toBe('Mon 4 Jan');
    expect(rangeLabel('2027-01-04', '2027-01-08')).toBe('Mon 4 Jan – Fri 8 Jan');
  });

  it('names people and roles', () => {
    expect(initials('Dr Mei Chen')).toBe('MC');
    expect(initials('Priya Nair')).toBe('PN');
    expect(positionLabel('assistant')).toBe('Healthcare assistant');
    expect(positionLabel('porter')).toBe('Porter');
  });
});
