// Dates for the calendar, in the browser's own time (the therapist's, in Israel).
// A week is Sunday to Friday; Saturday isn't shown.

export const DAYS_SHOWN = 6;
export const DAY_NAMES = ['ראשון', 'שני', 'שלישי', 'רביעי', 'חמישי', 'שישי', 'שבת'];
export const DAY_LETTERS = ['א׳', 'ב׳', 'ג׳', 'ד׳', 'ה׳', 'ו׳'];
const MONTHS = [
  'ינואר',
  'פברואר',
  'מרץ',
  'אפריל',
  'מאי',
  'יוני',
  'יולי',
  'אוגוסט',
  'ספטמבר',
  'אוקטובר',
  'נובמבר',
  'דצמבר',
];

/** Sunday, 00:00, of the week `date` is in. */
export function weekStart(date: Date): Date {
  const d = new Date(date.getFullYear(), date.getMonth(), date.getDate());
  d.setDate(d.getDate() - d.getDay());
  return d;
}

/** The same clock time, `n` days later (also across summer time). */
export function addDays(date: Date, n: number): Date {
  const d = new Date(date);
  d.setDate(d.getDate() + n);
  return d;
}

export function sameDay(a: Date, b: Date): boolean {
  return (
    a.getFullYear() === b.getFullYear() &&
    a.getMonth() === b.getMonth() &&
    a.getDate() === b.getDate()
  );
}

/** Minutes since that day's midnight. */
export const minutesOfDay = (d: Date) => d.getHours() * 60 + d.getMinutes();

/** "13–18 בדצמבר 2026", or across months "29 בנובמבר – 4 בדצמבר 2026". */
export function weekTitle(start: Date): string {
  const end = addDays(start, DAYS_SHOWN - 1);
  if (start.getMonth() === end.getMonth()) {
    return `${start.getDate()}–${end.getDate()} ב${MONTHS[end.getMonth()]} ${end.getFullYear()}`;
  }
  const first = `${start.getDate()} ב${MONTHS[start.getMonth()]}${start.getFullYear() !== end.getFullYear() ? ' ' + start.getFullYear() : ''}`;
  return `${first} – ${end.getDate()} ב${MONTHS[end.getMonth()]} ${end.getFullYear()}`;
}

/** "יום שני, 14 בדצמבר" */
export function dayTitle(d: Date): string {
  return `יום ${DAY_NAMES[d.getDay()]}, ${d.getDate()} ב${MONTHS[d.getMonth()]}`;
}

/** "10:30" */
export function clock(d: Date): string {
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

/** "2026-12-14", for a date input. */
export function dateValue(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** A date input's "2026-12-14" and a time input's "10:30", as a moment in the browser's time. */
export function fromInputs(date: string, time: string): Date | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(date);
  const t = /^(\d{2}):(\d{2})$/.exec(time);
  if (!m || !t) return null;
  return new Date(+m[1], +m[2] - 1, +m[3], +t[1], +t[2]);
}

/** As the server wants it: ISO, with the offset (2026-12-14T10:30:00+02:00), so the time is exact. */
export function isoWithOffset(d: Date): string {
  const offset = -d.getTimezoneOffset();
  const sign = offset >= 0 ? '+' : '-';
  const abs = Math.abs(offset);
  const pad = (n: number) => String(n).padStart(2, '0');
  return (
    `${dateValue(d)}T${pad(d.getHours())}:${pad(d.getMinutes())}:00` +
    `${sign}${pad(Math.floor(abs / 60))}:${pad(abs % 60)}`
  );
}
