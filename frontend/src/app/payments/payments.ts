import { Component, computed, inject, signal } from '@angular/core';
import { problemText } from '../core/auth';
import { WAKING, slowAfter } from '../core/slow';
import { clock, dayTitle } from '../calendar/week';
import { whatsappLink } from '../reminders/message';
import {
  METHODS,
  Method,
  Overview,
  Owing,
  Payments,
  addMonths,
  methodName,
  monthOf,
  monthTitle,
  owedMessage,
  shekels,
} from './payments.service';

/** Who still owes (with a gentle WhatsApp note), and what came in this month. */
@Component({
  selector: 'app-payments',
  templateUrl: './payments.html',
  styleUrl: './payments.css',
})
export class PaymentsPage {
  private readonly api = inject(Payments);

  protected readonly month = signal(monthOf(new Date()));
  protected readonly data = signal<Overview | null>(null);
  protected readonly problem = signal<string | null>(null);
  protected readonly busy = signal(false);
  /** The patient whose sessions are open, and the one being marked "all paid". */
  protected readonly open = signal<number | null>(null);
  protected readonly payingAll = signal<number | null>(null);
  protected readonly slow = slowAfter(computed(() => this.data() === null && !this.problem()));
  protected readonly waking = WAKING;
  protected readonly methods = METHODS;
  protected readonly shekels = shekels;
  protected readonly methodName = methodName;
  protected readonly monthName = computed(() => monthTitle(this.month()));
  protected readonly isThisMonth = computed(() => this.month() === monthOf(new Date()));

  constructor() {
    void this.load();
  }

  protected async load() {
    this.problem.set(null);
    const month = this.month();
    try {
      const data = await this.api.overview(month);
      if (this.month() === month) this.data.set(data);
    } catch (e) {
      this.problem.set(problemText(e, 'save'));
    }
  }

  protected goMonth(step: -1 | 1) {
    this.month.set(addMonths(this.month(), step));
    this.data.set(null);
    void this.load();
  }

  protected when(iso: string) {
    const d = new Date(iso);
    return `${dayTitle(d)}, ${clock(d)}`;
  }

  protected short(iso: string) {
    const d = new Date(iso);
    return `${d.getDate()}.${d.getMonth() + 1}`;
  }

  protected link(o: Owing) {
    return whatsappLink(o.phone, owedMessage(o));
  }

  protected async payOne(sessionId: number, method: Method) {
    await this.run(() => this.api.pay(sessionId, method));
  }

  protected async payAll(o: Owing, method: Method) {
    await this.run(() => this.api.payAll(o.patientId, method));
    this.payingAll.set(null);
  }

  protected async unpay(sessionId: number) {
    await this.run(() => this.api.unpay(sessionId));
  }

  private async run(call: () => Promise<unknown>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.problem.set(null);
    try {
      await call();
      await this.load();
    } catch (e) {
      this.problem.set(problemText(e, 'save'));
    } finally {
      this.busy.set(false);
    }
  }
}
