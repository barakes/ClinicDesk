import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CalendarPage } from './calendar';
import { weekStart } from './week';

const at = (dayOffset: number, h: number, m = 0) => {
  const d = weekStart(new Date());
  d.setDate(d.getDate() + dayOffset);
  d.setHours(h, m, 0, 0);
  return d;
};

const patients = [
  { id: 1, name: 'אבי כהן', phone: '97248123456', sessionPrice: null },
  { id: 2, name: 'דנה לוי', phone: '972501234567', sessionPrice: 350 },
];

describe('the calendar', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [CalendarPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function open(appointments: unknown[]) {
    const fixture = TestBed.createComponent(CalendarPage);
    http.expectOne('/api/patients').flush(patients);
    const week = http.expectOne((r) => r.url === '/api/appointments');
    expect(week.request.params.get('from')).toBe(weekStart(new Date()).toISOString());
    week.flush(appointments);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  const settle = async (fixture: {
    whenStable: () => Promise<unknown>;
    detectChanges: () => void;
  }) => {
    await fixture.whenStable();
    fixture.detectChanges();
  };

  const click = (page: HTMLElement, text: string) =>
    [...page.querySelectorAll('button')].find((b) => b.textContent!.trim() === text)!.click();

  it("shows the week's sessions in their day, at their time", async () => {
    const { page } = await open([
      {
        id: 7,
        patientId: 2,
        patientName: 'דנה לוי',
        startsAt: at(1, 9).toISOString(),
        endsAt: at(1, 9, 50).toISOString(),
        weekly: true,
      },
    ]);
    const columns = page.querySelectorAll('.column');
    expect(columns.length).toBe(6);
    const session = columns[1].querySelector<HTMLElement>('.session')!;
    expect(session.textContent).toContain('דנה לוי');
    expect(session.textContent).toContain('09:00–09:50');
    // 07:00 is the top: two hours down is four half-hour rows.
    expect(session.style.top).toBe(`${4 * 28}px`);
  });

  it('books the same session every week from a tap on an empty half hour', async () => {
    const { fixture, page } = await open([]);
    page
      .querySelectorAll<HTMLButtonElement>('.column')[2]
      .querySelectorAll<HTMLButtonElement>('.slot')[6]
      .click(); // Tuesday 10:00
    await settle(fixture);
    const select = page.querySelector<HTMLSelectElement>('#b-patient')!;
    select.value = select.options[2].value; // דנה לוי
    select.dispatchEvent(new Event('change'));
    await settle(fixture);
    click(page, 'קביעה');
    const book = http.expectOne({ method: 'POST', url: '/api/appointments' });
    expect(book.request.body.patientId).toBe(2);
    expect(book.request.body.minutes).toBe(50);
    expect(book.request.body.weeks).toBe(12);
    expect(new Date(book.request.body.startsAt).getTime()).toBe(at(2, 10).getTime());
    book.flush([]);
    await settle(fixture);
    http.expectOne((r) => r.url === '/api/appointments' && r.method === 'GET').flush([]);
    await settle(fixture);
    expect(page.querySelector('.panel')).toBeNull();
  });

  it('says which week is taken', async () => {
    const { fixture, page } = await open([]);
    page
      .querySelectorAll<HTMLButtonElement>('.column')[0]
      .querySelectorAll<HTMLButtonElement>('.slot')[0]
      .click();
    await settle(fixture);
    const select = page.querySelector<HTMLSelectElement>('#b-patient')!;
    select.value = select.options[1].value;
    select.dispatchEvent(new Event('change'));
    await settle(fixture);
    click(page, 'קביעה');
    http
      .expectOne({ method: 'POST', url: '/api/appointments' })
      .flush(
        { taken: [new Date(2026, 11, 22, 12, 0).toISOString()] },
        { status: 409, statusText: 'Conflict' },
      );
    await settle(fixture);
    expect(page.querySelector('.problem')!.textContent).toContain(
      'השעה תפוסה: יום שלישי, 22 בדצמבר ב־12:00',
    );
  });

  it('cancels a weekly session and the ones after it, only after asking', async () => {
    const { fixture, page } = await open([
      {
        id: 7,
        patientId: 2,
        patientName: 'דנה לוי',
        startsAt: at(1, 9).toISOString(),
        endsAt: at(1, 9, 50).toISOString(),
        weekly: true,
      },
    ]);
    page.querySelector<HTMLButtonElement>('.session')!.click();
    await settle(fixture);
    click(page, 'ביטול הפגישה...');
    await settle(fixture);
    http.expectNone({ method: 'DELETE' });
    click(page, 'את זו וכל הבאות');
    const cancel = http.expectOne((r) => r.method === 'DELETE' && r.url === '/api/appointments/7');
    expect(cancel.request.params.get('andFollowing')).toBe('true');
    cancel.flush({ cancelled: 5 });
    await settle(fixture);
    http.expectOne((r) => r.url === '/api/appointments' && r.method === 'GET').flush([]);
  });
});
