import { answerUrl, dayWord, fillMessage, nextWorkday, whatsappLink } from './message';

const now = new Date(2026, 11, 8, 20, 0); // Tuesday evening

describe('a reminder', () => {
  it('fills the wording: first name, the day said naturally, the date and the hour', () => {
    const text = 'היי {שם}, תזכורת לפגישה שלנו {יום}, {תאריך} בשעה {שעה}. נתראה!';
    expect(fillMessage(text, 'נועה לוי', new Date(2026, 11, 9, 9, 0), now)).toBe(
      'היי נועה, תזכורת לפגישה שלנו מחר, 9 בדצמבר בשעה 09:00. נתראה!',
    );
  });

  it('says today, tomorrow, or the day of the week', () => {
    expect(dayWord(new Date(2026, 11, 8, 21), now)).toBe('היום');
    expect(dayWord(new Date(2026, 11, 9, 9), now)).toBe('מחר');
    expect(dayWord(new Date(2026, 11, 13, 9), now)).toBe('ביום ראשון');
  });

  it('opens WhatsApp on the number, with the message typed', () => {
    expect(whatsappLink('972501234567', 'היי נועה & שלום')).toBe(
      'https://wa.me/972501234567?text=' + encodeURIComponent('היי נועה & שלום'),
    );
  });

  it("is usually sent for tomorrow's sessions, and on Friday for Sunday's", () => {
    expect(nextWorkday(now)).toEqual(new Date(2026, 11, 9));
    expect(nextWorkday(new Date(2026, 11, 11, 12))).toEqual(new Date(2026, 11, 13)); // Friday → Sunday
  });
});

describe('the link in a reminder', () => {
  it('is put where the wording says, and leads to the patient page of this site', () => {
    const text = 'נתראה {יום}. לאישור: {קישור}';
    expect(
      fillMessage(
        text,
        'נועה',
        new Date(2026, 11, 9, 9),
        now,
        answerUrl('12.abc', 'https://clinic.example'),
      ),
    ).toBe('נתראה מחר. לאישור: https://clinic.example/c/12.abc');
  });
});
