import { addDays, dayTitle, fromInputs, isoWithOffset, weekStart, weekTitle } from './week';

describe('the week', () => {
  it('starts on Sunday at midnight', () => {
    const tuesday = new Date(2026, 11, 8, 15, 30);
    expect(weekStart(tuesday)).toEqual(new Date(2026, 11, 6));
    expect(weekStart(new Date(2026, 11, 6, 0, 0))).toEqual(new Date(2026, 11, 6));
    expect(weekStart(new Date(2026, 11, 12, 23, 0))).toEqual(new Date(2026, 11, 6)); // Saturday
  });

  it('is named Sunday to Friday, across months and years', () => {
    expect(weekTitle(new Date(2026, 11, 6))).toBe('6–11 בדצמבר 2026');
    expect(weekTitle(new Date(2026, 10, 29))).toBe('29 בנובמבר – 4 בדצמבר 2026');
    expect(weekTitle(new Date(2026, 11, 27))).toBe('27 בדצמבר 2026 – 1 בינואר 2027');
  });

  it('keeps the clock time a week later', () => {
    const d = addDays(new Date(2027, 2, 21, 10, 0), 7); // over the change to summer time
    expect([d.getDate(), d.getHours(), d.getMinutes()]).toEqual([28, 10, 0]);
  });

  it('reads a date and a time from the form, and sends them with their offset', () => {
    const d = fromInputs('2026-12-14', '10:30')!;
    expect([d.getFullYear(), d.getMonth(), d.getDate(), d.getHours(), d.getMinutes()]).toEqual([
      2026, 11, 14, 10, 30,
    ]);
    expect(isoWithOffset(d)).toMatch(/^2026-12-14T10:30:00[+-]\d{2}:\d{2}$/);
    expect(new Date(isoWithOffset(d)).getTime()).toBe(d.getTime());
    expect(fromInputs('', '10:30')).toBeNull();
    expect(fromInputs('2026-12-14', '')).toBeNull();
  });

  it('names a day in Hebrew', () => {
    expect(dayTitle(new Date(2026, 11, 14))).toBe('יום שני, 14 בדצמבר');
  });
});
