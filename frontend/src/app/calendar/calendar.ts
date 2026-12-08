import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { problemText } from '../core/auth';
import { WAKING, slowAfter } from '../core/slow';
import { Patient, Patients } from '../patients/patients.service';
import { METHODS, Method, Payments, methodName, shekels } from '../payments/payments.service';
import { Appointment, Calendar, takenTimes } from './calendar.service';
import {
  DAYS_SHOWN,
  DAY_LETTERS,
  DAY_NAMES,
  addDays,
  clock,
  dateValue,
  dayTitle,
  fromInputs,
  minutesOfDay,
  sameDay,
  weekStart,
  weekTitle,
} from './week';

/** One row of the grid is half an hour, this tall. */
const ROW = 28;
const SLOT = 30;
/** The day shown from 07:00 to 21:00, or wider if a session is earlier or later. */
const DAY_FROM = 7 * 60;
const DAY_TO = 21 * 60;
/** Friday is a short day: after this it's shaded (still bookable). */
const FRIDAY_UNTIL = 14 * 60;
const DEFAULT_MINUTES = 50;
const DEFAULT_WEEKS = 12;

/** The panel beside the week: booking a new session, or one session's details. */
type Panel =
  | {
      kind: 'book';
      patientId: number | null;
      date: string;
      time: string;
      minutes: number;
      weekly: boolean;
      weeks: number;
    }
  | {
      kind: 'details';
      appointment: Appointment;
      date: string;
      time: string;
      minutes: number;
      confirmCancel: boolean;
    };

interface Placed {
  appointment: Appointment;
  day: number;
  top: number;
  height: number;
  label: string;
}

/** The week's calendar: see it, book a session (or the same one every week), move or cancel one. */
@Component({
  selector: 'app-calendar',
  imports: [FormsModule, RouterLink],
  templateUrl: './calendar.html',
  styleUrl: './calendar.css',
})
export class CalendarPage {
  private readonly api = inject(Calendar);
  private readonly patientsApi = inject(Patients);
  private readonly paymentsApi = inject(Payments);
  protected readonly methods = METHODS;
  protected readonly methodName = methodName;
  protected readonly shekels = shekels;

  protected readonly start = signal(weekStart(new Date()));
  protected readonly appointments = signal<Appointment[] | null>(null);
  protected readonly patients = signal<Patient[] | null>(null);
  protected readonly loadProblem = signal<string | null>(null);
  protected readonly panel = signal<Panel | null>(null);
  protected readonly problem = signal<string | null>(null);
  protected readonly busy = signal(false);
  /** On a phone, one day at a time: which. */
  protected readonly phoneDay = signal(Math.min(new Date().getDay(), DAYS_SHOWN - 1));
  protected readonly slow = slowAfter(computed(() => this.busy() || this.appointments() === null));
  protected readonly waking = WAKING;
  protected readonly ROW = ROW;
  protected readonly dayLetters = DAY_LETTERS;

  protected readonly title = computed(() => weekTitle(this.start()));
  protected readonly days = computed(() =>
    Array.from({ length: DAYS_SHOWN }, (_, i) => {
      const date = addDays(this.start(), i);
      return {
        index: i,
        date,
        name: DAY_NAMES[i],
        number: date.getDate(),
        today: sameDay(date, new Date()),
      };
    }),
  );

  /** From the earliest to the latest of 07:00, 21:00 and this week's sessions, in whole hours. */
  protected readonly range = computed(() => {
    let from = DAY_FROM;
    let to = DAY_TO;
    for (const a of this.appointments() ?? []) {
      const s = new Date(a.startsAt);
      const e = new Date(a.endsAt);
      from = Math.min(from, Math.floor(minutesOfDay(s) / 60) * 60);
      to = Math.max(to, sameDay(s, e) ? Math.ceil(minutesOfDay(e) / 60) * 60 : 24 * 60);
    }
    return { from, to };
  });

  protected readonly slots = computed(() => {
    const { from, to } = this.range();
    return Array.from({ length: (to - from) / SLOT }, (_, i) => {
      const m = from + i * SLOT;
      const time = `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
      return { minutes: m, time, label: m % 60 === 0 ? time : '' };
    });
  });

  protected readonly placed = computed<Placed[]>(() => {
    const { from } = this.range();
    return (this.appointments() ?? []).map((a) => {
      const s = new Date(a.startsAt);
      const e = new Date(a.endsAt);
      const minutes = (e.getTime() - s.getTime()) / 60000;
      return {
        appointment: a,
        day: s.getDay(),
        top: ((minutesOfDay(s) - from) / SLOT) * ROW,
        height: Math.max((minutes / SLOT) * ROW - 2, 18),
        label: `${clock(s)}–${clock(e)}`,
      };
    });
  });

  constructor() {
    void this.loadPatients();
    void this.loadWeek();
  }

  protected isShortDay(day: number, minutes: number) {
    return day === 5 && minutes >= FRIDAY_UNTIL;
  }

  protected async loadPatients() {
    try {
      this.patients.set(await this.patientsApi.list());
    } catch (e) {
      this.loadProblem.set(problemText(e, 'save'));
    }
  }

  protected async loadWeek() {
    this.loadProblem.set(null);
    this.appointments.set(null);
    const start = this.start();
    try {
      const list = await this.api.between(start, addDays(start, 7));
      if (this.start() === start) this.appointments.set(list);
    } catch (e) {
      this.loadProblem.set(problemText(e, 'save'));
    }
  }

  protected goWeek(step: -1 | 0 | 1) {
    this.start.set(step === 0 ? weekStart(new Date()) : addDays(this.start(), 7 * step));
    if (step === 0) this.phoneDay.set(Math.min(new Date().getDay(), DAYS_SHOWN - 1));
    this.panel.set(null);
    void this.loadWeek();
  }

  /** A tap on an empty half hour: book there. */
  protected openBooking(day: number, minutes: number) {
    const date = addDays(this.start(), day);
    date.setHours(0, minutes, 0, 0);
    const only = this.patients()?.length === 1 ? this.patients()![0].id : null;
    this.problem.set(null);
    this.panel.set({
      kind: 'book',
      patientId: only,
      date: dateValue(date),
      time: clock(date),
      minutes: DEFAULT_MINUTES,
      weekly: true,
      weeks: DEFAULT_WEEKS,
    });
  }

  protected openDetails(a: Appointment) {
    const s = new Date(a.startsAt);
    this.problem.set(null);
    this.panel.set({
      kind: 'details',
      appointment: a,
      date: dateValue(s),
      time: clock(s),
      minutes: (new Date(a.endsAt).getTime() - s.getTime()) / 60000,
      confirmCancel: false,
    });
  }

  protected set(field: string, value: unknown) {
    this.panel.update((p) => (p ? ({ ...p, [field]: value } as Panel) : p));
  }

  protected close() {
    this.panel.set(null);
    this.problem.set(null);
  }

  protected async book() {
    const p = this.panel();
    if (!p || p.kind !== 'book' || this.busy()) return;
    if (p.patientId === null) return this.problem.set('צריך לבחור מטופל.');
    const at = fromInputs(p.date, p.time);
    if (!at) return this.problem.set('צריך תאריך ושעה.');
    if (!this.minutesOk(p.minutes)) return;
    const weeks = p.weekly ? Number(p.weeks) : 1;
    if (!Number.isInteger(weeks) || weeks < 1 || weeks > 52)
      return this.problem.set('מספר השבועות הוא בין 1 ל־52.');
    await this.send(() => this.api.book(Number(p.patientId), at, Number(p.minutes), weeks));
  }

  protected async move() {
    const p = this.panel();
    if (!p || p.kind !== 'details' || this.busy()) return;
    const at = fromInputs(p.date, p.time);
    if (!at) return this.problem.set('צריך תאריך ושעה.');
    if (!this.minutesOk(p.minutes)) return;
    await this.send(() => this.api.move(p.appointment.id, at, Number(p.minutes)));
  }

  protected async cancel(andFollowing: boolean) {
    const p = this.panel();
    if (!p || p.kind !== 'details' || this.busy()) return;
    await this.send(() => this.api.cancel(p.appointment.id, andFollowing));
  }

  /** Over already: its payment can be marked here too. */
  protected isOver(a: Appointment) {
    return new Date(a.endsAt).getTime() <= Date.now();
  }

  protected async pay(method: Method) {
    const p = this.panel();
    if (!p || p.kind !== 'details' || this.busy()) return;
    await this.send(() => this.paymentsApi.pay(p.appointment.id, method));
  }

  protected async unpay() {
    const p = this.panel();
    if (!p || p.kind !== 'details' || this.busy()) return;
    await this.send(() => this.paymentsApi.unpay(p.appointment.id));
  }

  private minutesOk(minutes: number) {
    const m = Number(minutes);
    if (Number.isInteger(m) && m >= 10 && m <= 240 && m % 5 === 0) return true;
    this.problem.set('אורך פגישה הוא בין 10 ל־240 דקות, בקפיצות של 5.');
    return false;
  }

  /** Sends, then shows the week again; a taken time is said with its date and hour. */
  private async send(call: () => Promise<unknown>) {
    this.busy.set(true);
    this.problem.set(null);
    try {
      await call();
      this.panel.set(null);
      await this.loadWeek();
    } catch (e) {
      const taken = takenTimes(e);
      this.problem.set(
        taken
          ? 'השעה תפוסה' +
              (taken.length > 1 || this.panel()?.kind === 'book'
                ? ': ' + taken.map((t) => `${dayTitle(t)} ב־${clock(t)}`).join('; ')
                : '') +
              '. אפשר לבחור שעה אחרת.'
          : problemText(e, 'save'),
      );
    } finally {
      this.busy.set(false);
    }
  }
}
