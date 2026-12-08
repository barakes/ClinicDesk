import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { problemText } from '../core/auth';
import { showPhone } from '../core/phone';
import { WAKING, slowAfter } from '../core/slow';
import { addDays, clock, dayTitle } from '../calendar/week';
import { PLACEHOLDERS, answerUrl, fillMessage, nextWorkday, whatsappLink } from './message';
import { ReminderDay, ReminderSession, Reminders } from './reminders.service';

/**
 * A day's reminders: each session with a button that opens WhatsApp with the message ready.
 * The therapist only presses "send" there; here it's marked as sent, so no one gets two.
 */
@Component({
  selector: 'app-reminders',
  imports: [FormsModule, RouterLink],
  templateUrl: './reminders.html',
  styleUrl: './reminders.css',
})
export class RemindersPage {
  private readonly api = inject(Reminders);

  protected readonly day = signal(nextWorkday(new Date()));
  protected readonly data = signal<ReminderDay | null>(null);
  protected readonly problem = signal<string | null>(null);
  protected readonly editingText = signal<string | null>(null);
  protected readonly savingText = signal(false);
  protected readonly slow = slowAfter(computed(() => this.data() === null && !this.problem()));
  protected readonly waking = WAKING;
  protected readonly placeholders = PLACEHOLDERS;
  protected readonly showPhone = showPhone;

  protected readonly title = computed(() => dayTitle(this.day()));
  protected readonly left = computed(
    () => (this.data()?.sessions ?? []).filter((s) => !s.remindedAt).length,
  );

  /** The wording being edited, filled for the day's first session (or an example). */
  protected readonly preview = computed(() => {
    const text = this.editingText() ?? this.data()?.text ?? '';
    const first = this.data()?.sessions[0];
    const at = first ? new Date(first.startsAt) : new Date(this.day().getTime() + 10 * 3600_000);
    return fillMessage(
      text,
      first?.patientName ?? 'נועה',
      at,
      new Date(),
      answerUrl(first?.answerToken ?? '12.abc'),
    );
  });

  constructor() {
    void this.load();
  }

  protected async load() {
    this.problem.set(null);
    this.data.set(null);
    const day = this.day();
    try {
      const data = await this.api.day(day);
      if (this.day() === day) this.data.set(data);
    } catch (e) {
      this.problem.set(problemText(e, 'save'));
    }
  }

  /** The day before or after; Saturday is skipped, there are no sessions then. */
  protected go(step: -1 | 1) {
    let d = addDays(this.day(), step);
    if (d.getDay() === 6) d = addDays(d, step);
    this.day.set(d);
    void this.load();
  }

  protected time(s: ReminderSession) {
    return clock(new Date(s.startsAt));
  }

  protected sentAt(s: ReminderSession) {
    return s.remindedAt ? clock(new Date(s.remindedAt)) : '';
  }

  protected link(s: ReminderSession) {
    return whatsappLink(
      s.phone,
      fillMessage(
        this.data()!.text,
        s.patientName,
        new Date(s.startsAt),
        new Date(),
        answerUrl(s.answerToken),
      ),
    );
  }

  /** WhatsApp opens in a new tab (the link itself); here the session is marked at once. */
  protected async markSent(s: ReminderSession) {
    this.patch(s.id, new Date().toISOString());
    try {
      const { remindedAt } = await this.api.sent(s.id);
      this.patch(s.id, remindedAt);
    } catch (e) {
      this.patch(s.id, null);
      this.problem.set(problemText(e, 'save'));
    }
  }

  protected async markNotSent(s: ReminderSession) {
    const before = s.remindedAt;
    this.patch(s.id, null);
    try {
      await this.api.notSent(s.id);
    } catch (e) {
      this.patch(s.id, before);
      this.problem.set(problemText(e, 'save'));
    }
  }

  protected async saveText(reset = false) {
    const text = reset ? '' : (this.editingText() ?? '');
    this.savingText.set(true);
    try {
      await this.api.setText(text);
      this.editingText.set(null);
      await this.load();
    } catch (e) {
      this.problem.set(problemText(e, 'save'));
    } finally {
      this.savingText.set(false);
    }
  }

  private patch(id: number, remindedAt: string | null) {
    this.data.update((d) =>
      d ? { ...d, sessions: d.sessions.map((s) => (s.id === id ? { ...s, remindedAt } : s)) } : d,
    );
  }
}
