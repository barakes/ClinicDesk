import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { clock, dayTitle } from '../calendar/week';
import { WAKING, slowAfter } from '../core/slow';

interface Seen {
  startsAt: string;
  endsAt: string;
  status: 'booked' | 'cancelled';
  response: 'coming' | 'cancel' | null;
  open: boolean;
}

type State = 'loading' | 'ready' | 'notFound' | 'over' | 'error';

/**
 * The patient's page, from the link in the reminder: no sign-in, only the session's time and two answers.
 * Written to anyone (no "you" as male or female), short, and in plain words.
 */
@Component({
  selector: 'app-answer',
  templateUrl: './answer.html',
  styleUrl: './answer.css',
})
export class AnswerPage {
  private readonly http = inject(HttpClient);

  /** From the address: /c/{token}. */
  readonly token = input.required<string>();

  protected readonly state = signal<State>('loading');
  protected readonly seen = signal<Seen | null>(null);
  protected readonly busy = signal(false);
  protected readonly failed = signal(false);
  protected readonly slow = slowAfter(computed(() => this.state() === 'loading' || this.busy()));
  protected readonly waking = WAKING;

  protected readonly when = computed(() => {
    const s = this.seen();
    if (!s) return '';
    const at = new Date(s.startsAt);
    return `${dayTitle(at)}, בשעה ${clock(at)}`;
  });

  ngOnInit() {
    void this.load();
  }

  private async load() {
    try {
      this.seen.set(
        await firstValueFrom(
          this.http.get<Seen>(`/api/answers/${encodeURIComponent(this.token())}`),
        ),
      );
      this.state.set('ready');
    } catch (e) {
      this.state.set(this.stateOf(e));
    }
  }

  protected async answer(response: 'coming' | 'cancel') {
    if (this.busy()) return;
    this.busy.set(true);
    this.failed.set(false);
    try {
      await firstValueFrom(
        this.http.post(`/api/answers/${encodeURIComponent(this.token())}`, { response }),
      );
      this.seen.update((s) => (s ? { ...s, response } : s));
    } catch (e) {
      const state = this.stateOf(e);
      if (state === 'over') this.seen.update((s) => (s ? { ...s, open: false } : s));
      else this.failed.set(true);
    } finally {
      this.busy.set(false);
    }
  }

  private stateOf(e: unknown): State {
    if (e instanceof HttpErrorResponse && e.status === 404) return 'notFound';
    if (e instanceof HttpErrorResponse && e.status === 410) return 'over';
    return 'error';
  }
}
