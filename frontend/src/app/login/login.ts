import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { Auth, problemText } from '../core/auth';
import { WAKING, slowAfter } from '../core/slow';

/** Signing in, or opening an account (the first time). */
@Component({
  selector: 'app-login',
  imports: [FormsModule],
  templateUrl: './login.html',
  styleUrl: './login.css',
})
export class Login {
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);

  protected readonly mode = signal<'in' | 'up'>('in');
  protected email = '';
  protected password = '';
  protected readonly busy = signal(false);
  protected readonly problem = signal<string | null>(null);
  protected readonly slow = slowAfter(this.busy);
  protected readonly waking = WAKING;

  protected switchMode() {
    this.mode.update((m) => (m === 'in' ? 'up' : 'in'));
    this.problem.set(null);
  }

  protected async submit() {
    if (this.busy()) return;
    if (this.mode() === 'up' && this.password.length < 8) {
      this.problem.set('הסיסמה צריכה להיות באורך 8 תווים לפחות.');
      return;
    }
    this.busy.set(true);
    this.problem.set(null);
    try {
      if (this.mode() === 'in') await this.auth.signIn(this.email, this.password);
      else await this.auth.signUp(this.email, this.password);
      await this.router.navigateByUrl('/patients');
    } catch (e) {
      this.problem.set(problemText(e, this.mode() === 'in' ? 'signIn' : 'signUp'));
    } finally {
      this.busy.set(false);
    }
  }
}
