import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AnswerPage } from './answer';

const startsAt = new Date(2026, 11, 14, 10, 0).toISOString();
const endsAt = new Date(2026, 11, 14, 10, 50).toISOString();

describe("the patient's page", () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AnswerPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function open(answer: { status?: number; body?: object }) {
    const fixture = TestBed.createComponent(AnswerPage);
    fixture.componentRef.setInput('token', '7.sig');
    fixture.detectChanges();
    const req = http.expectOne('/api/answers/7.sig');
    expect(req.request.headers.has('Authorization')).toBe(false);
    if (answer.status) req.flush(null, { status: answer.status, statusText: 'x' });
    else req.flush(answer.body ?? null);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  const click = (page: HTMLElement, text: string) =>
    [...page.querySelectorAll('button')].find((b) => b.textContent!.trim() === text)!.click();

  it('shows only the time, and takes an answer', async () => {
    const { fixture, page } = await open({
      body: { startsAt, endsAt, status: 'booked', response: null, open: true },
    });
    expect(page.querySelector('h1')!.textContent).toContain('יום שני, 14 בדצמבר, בשעה 10:00');
    click(page, 'אגיע');
    const post = http.expectOne({ method: 'POST', url: '/api/answers/7.sig' });
    expect(post.request.body).toEqual({ response: 'coming' });
    post.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.textContent).toContain('ההגעה אושרה. נתראה!');
    expect(page.textContent).toContain('אפשר לשנות את התשובה');
  });

  it('says plainly when the session was cancelled, and asks nothing', async () => {
    const { page } = await open({
      body: { startsAt, endsAt, status: 'cancelled', response: null, open: false },
    });
    expect(page.textContent).toContain('הפגישה הזו בוטלה.');
    expect(page.querySelectorAll('button').length).toBe(0);
  });

  it('a wrong link', async () => {
    expect((await open({ status: 404 })).page.textContent).toContain('הקישור לא נמצא');
  });

  it('a session long past', async () => {
    expect((await open({ status: 410 })).page.textContent).toContain('הפגישה כבר עברה');
  });
});
