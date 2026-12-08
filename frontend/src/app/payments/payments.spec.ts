import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PaymentsPage } from './payments';
import { addMonths, monthOf, monthTitle, owedMessage, shekels } from './payments.service';

const noa = {
  patientId: 1,
  name: 'נועה לוי',
  phone: '972501234567',
  sessions: [
    { id: 11, startsAt: new Date(2026, 10, 2, 10).toISOString(), price: 350 },
    { id: 12, startsAt: new Date(2026, 10, 9, 10).toISOString(), price: 350 },
  ],
  total: 700,
  unpriced: 0,
};

describe('payments, in words', () => {
  it('asks gently, to anyone', () => {
    expect(owedMessage(noa)).toBe(
      `היי נועה, תזכורת קטנה לגבי התשלום על 2 פגישות (${shekels(700)}). תודה!`,
    );
    expect(owedMessage({ ...noa, sessions: [noa.sessions[0]], total: 0, unpriced: 1 })).toBe(
      'היי נועה, תזכורת קטנה לגבי התשלום על פגישה אחת. תודה!',
    );
  });

  it('names and moves between months', () => {
    expect(monthOf(new Date(2026, 11, 8))).toBe('2026-12');
    expect(monthTitle('2026-12')).toBe('דצמבר 2026');
    expect(addMonths('2026-12', 1)).toBe('2027-01');
    expect(addMonths('2026-01', -1)).toBe('2025-12');
  });
});

describe('the payments page', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [PaymentsPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const overview = (owing: unknown[], total = 0) => ({
    owing,
    owedTotal: 700,
    month: { month: monthOf(new Date()), total, sessions: [] },
  });

  async function open(data: object) {
    const fixture = TestBed.createComponent(PaymentsPage);
    const req = http.expectOne((r) => r.url === '/api/payments');
    expect(req.request.params.get('month')).toBe(monthOf(new Date()));
    req.flush(data);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  const click = (page: HTMLElement, text: string) =>
    [...page.querySelectorAll('button')].find((b) => b.textContent!.trim() === text)!.click();

  it('shows who owes and how much, with a WhatsApp note ready', async () => {
    const { page } = await open(overview([noa]));
    expect(page.querySelector('.patient')!.textContent).toContain('נועה לוי');
    expect(page.querySelector('.patient')!.textContent).toContain('2 פגישות');
    const note = page.querySelector<HTMLAnchorElement>('.row a')!;
    expect(note.href).toContain('https://wa.me/972501234567?text=');
  });

  it('marks everything a patient owes as paid, after asking how', async () => {
    const { fixture, page } = await open(overview([noa]));
    click(page, 'שולם הכול');
    await fixture.whenStable();
    fixture.detectChanges();
    http.expectNone((r) => r.method === 'POST');
    click(page, 'ביט');
    const post = http.expectOne({ method: 'POST', url: '/api/patients/1/payment' });
    expect(post.request.body).toEqual({ method: 'bit' });
    post.flush({ paid: 2 });
    await fixture.whenStable();
    http.expectOne((r) => r.url === '/api/payments').flush(overview([], 700));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.textContent).toContain('כל הפגישות שעברו שולמו.');
  });
});
