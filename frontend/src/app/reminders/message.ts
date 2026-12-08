import { addDays, clock, sameDay } from '../calendar/week';

const DAYS = ['ראשון', 'שני', 'שלישי', 'רביעי', 'חמישי', 'שישי', 'שבת'];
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

/** The placeholders a reminder can use, as the therapist sees them. */
export const PLACEHOLDERS = [
  { key: '{שם}', what: 'השם הפרטי' },
  { key: '{יום}', what: '"מחר", "היום" או "ביום שני"' },
  { key: '{תאריך}', what: '"14 בדצמבר"' },
  { key: '{שעה}', what: '"10:00"' },
  { key: '{קישור}', what: 'קישור לאישור הגעה או ביטול' },
];

/** The patient's page for answering, on this site. */
export const answerUrl = (token: string, origin = location.origin) => `${origin}/c/${token}`;

/** "מחר" / "היום" / "ביום שני": how the day is said, seen from `now`. */
export function dayWord(at: Date, now: Date): string {
  if (sameDay(at, now)) return 'היום';
  if (sameDay(at, addDays(now, 1))) return 'מחר';
  return `ביום ${DAYS[at.getDay()]}`;
}

/** The reminder for one session: the therapist's wording, with its placeholders filled. */
export function fillMessage(
  text: string,
  patientName: string,
  startsAt: Date,
  now: Date,
  link = '',
): string {
  const first = patientName.trim().split(/\s+/)[0] ?? '';
  return text
    .replaceAll('{שם}', first)
    .replaceAll('{יום}', dayWord(startsAt, now))
    .replaceAll('{תאריך}', `${startsAt.getDate()} ב${MONTHS[startsAt.getMonth()]}`)
    .replaceAll('{שעה}', clock(startsAt))
    .replaceAll('{קישור}', link);
}

/** A link that opens WhatsApp (the app, or WhatsApp Web) on a chat with this number, the message already typed. */
export function whatsappLink(phoneDigits: string, message: string): string {
  return `https://wa.me/${phoneDigits}?text=${encodeURIComponent(message)}`;
}

/** The day whose reminders are usually sent today: tomorrow, or Sunday when tomorrow is Saturday. */
export function nextWorkday(now: Date): Date {
  const d = addDays(new Date(now.getFullYear(), now.getMonth(), now.getDate()), 1);
  return d.getDay() === 6 ? addDays(d, 1) : d;
}
