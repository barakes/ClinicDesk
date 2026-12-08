import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { dateValue } from '../calendar/week';
import { nextWorkday } from './message';
import { RemindersPage } from './reminders';

const day = nextWorkday(new Date());
const at = (h: number) =>
  new Date(day.getFullYear(), day.getMonth(), day.getDate(), h).toISOString();
const text = 'היי {שם}, נתראה {יום} ב־{שעה}. {קישור}';

describe('the reminders page', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [RemindersPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function open(sessions: unknown[]) {
    const fixture = TestBed.createComponent(RemindersPage);
    const req = http.expectOne((r) => r.url === '/api/reminders');
    expect(req.request.params.get('day')).toBe(dateValue(day));
    req.flush({ text, sessions });
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  it("lists the day's sessions, each with a WhatsApp link holding its own message", async () => {
    const { page } = await open([
      {
        id: 1,
        patientName: 'נועה לוי',
        phone: '972501234567',
        startsAt: at(9),
        endsAt: at(10),
        remindedAt: null,
        answerToken: '1.sig',
        response: 'coming',
      },
      {
        id: 2,
        patientName: 'אבי',
        phone: '97248123456',
        startsAt: at(11),
        endsAt: at(12),
        remindedAt: at(8),
        answerToken: '2.sig',
        response: null,
      },
    ]);
    const link = page.querySelector<HTMLAnchorElement>('a.send')!;
    expect(link.href.startsWith('https://wa.me/972501234567?text=')).toBe(true);
    expect(decodeURIComponent(link.href.split('text=')[1])).toMatch(
      new RegExp(`^היי נועה, נתראה (מחר|ביום ראשון) ב־09:00\\. ${location.origin}/c/1\\.sig$`),
    );
    // The patient's answer so far.
    expect(page.querySelector('.answer.coming')!.textContent).toContain('אישור הגעה');
    expect(link.target).toBe('_blank');
    // One left, the other already sent.
    expect(page.querySelectorAll('a.send').length).toBe(1);
    expect(page.textContent).toContain('נשארו 1 מתוך 2.');
  });

  it('marks a reminder as sent when its WhatsApp opens', async () => {
    const { fixture, page } = await open([
      {
        id: 1,
        patientName: 'נועה',
        phone: '972501234567',
        startsAt: at(9),
        endsAt: at(10),
        remindedAt: null,
        answerToken: '1.sig',
        response: null,
      },
    ]);
    const link = page.querySelector<HTMLAnchorElement>('a.send')!;
    link.addEventListener('click', (e) => e.preventDefault()); // not really opening WhatsApp in a test
    link.click();
    http
      .expectOne({ method: 'POST', url: '/api/appointments/1/reminded' })
      .flush({ remindedAt: at(8) });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.querySelector('a.send')).toBeNull();
    expect(page.textContent).toContain('כל התזכורות נשלחו.');
  });

  it('says so when there are no sessions that day', async () => {
    const { page } = await open([]);
    expect(page.textContent).toContain('אין פגישות ביום הזה.');
  });
});
