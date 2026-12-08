import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { withSignIn } from '../core/http';
import { PatientsPage } from './patients';

const dana = { id: 1, name: 'דנה לוי', phone: '972501234567', sessionPrice: 350 };
const avi = { id: 2, name: 'אבי כהן', phone: '97248123456', sessionPrice: null };

describe('the patients page', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.setItem('clinicdesk.token', 'test-token');
    TestBed.configureTestingModule({
      imports: [PatientsPage],
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([withSignIn])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  async function open(patients: unknown[]) {
    const fixture = TestBed.createComponent(PatientsPage);
    const list = http.expectOne('/api/patients');
    expect(list.request.headers.get('Authorization')).toBe('Bearer test-token');
    list.flush(patients);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  const click = (page: HTMLElement, text: string) =>
    [...page.querySelectorAll('button')].find((b) => b.textContent!.trim() === text)!.click();

  function type(page: HTMLElement, id: string, value: string) {
    const input = page.querySelector<HTMLInputElement>(`#${id}`)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  it('lists the patients with their phones the Israeli way', async () => {
    const { page } = await open([avi, dana]);
    const rows = [...page.querySelectorAll('.row')].map((r) =>
      r.textContent!.replace(/\s+/g, ' ').trim(),
    );
    expect(rows[0]).toContain('אבי כהן');
    expect(rows[0]).toContain('04-812-3456');
    expect(rows[1]).toContain('050-123-4567');
    expect(rows[1]).toContain('350 ₪');
  });

  it('says what to do when there are none yet', async () => {
    const { page } = await open([]);
    expect(page.textContent).toContain('עוד אין מטופלים.');
  });

  it('finds a patient by name or by phone, however it is typed', async () => {
    const { fixture, page } = await open([avi, dana]);
    type(page, 'search', '050-123');
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.querySelectorAll('.row').length).toBe(1);
    expect(page.querySelector('.row')!.textContent).toContain('דנה');
  });

  it('adds a patient, after checking the phone first', async () => {
    const { fixture, page } = await open([]);
    click(page, '+ מטופל חדש');
    await fixture.whenStable();
    fixture.detectChanges();
    type(page, 'p-name', 'נועה');
    type(page, 'p-phone', '123');
    await fixture.whenStable();
    click(page, 'שמירה');
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.querySelector('.problem')!.textContent).toContain('מספר הטלפון לא נראה תקין');
    http.expectNone('/api/patients');

    type(page, 'p-phone', '052-7654321');
    type(page, 'p-price', '300');
    await fixture.whenStable();
    click(page, 'שמירה');
    const add = http.expectOne({ method: 'POST', url: '/api/patients' });
    expect(add.request.body).toEqual({ name: 'נועה', phone: '052-7654321', sessionPrice: 300 });
    add.flush({ id: 9, name: 'נועה', phone: '972527654321', sessionPrice: 300 });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.querySelector('.row')!.textContent).toContain('052-765-4321');
    expect(page.querySelector('form')).toBeNull();
  });

  it('deletes only after a second, clear yes', async () => {
    const { fixture, page } = await open([dana]);
    click(page, 'מחיקה');
    await fixture.whenStable();
    fixture.detectChanges();
    http.expectNone({ method: 'DELETE' });
    expect(page.textContent).toContain('למחוק את דנה לוי?');
    click(page, 'מחיקה');
    http
      .expectOne({ method: 'DELETE', url: '/api/patients/1' })
      .flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.textContent).toContain('עוד אין מטופלים.');
  });
});
