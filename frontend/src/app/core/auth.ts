import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';

const TOKEN_KEY = 'clinicdesk.token';

function readToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

/** The therapist's sign-in: a token the server gave, kept in this browser until signing out. */
@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  readonly token = signal<string | null>(readToken());
  readonly signedIn = computed(() => this.token() !== null);

  async signIn(email: string, password: string) {
    await this.start('/api/sessions', email, password);
  }

  async signUp(email: string, password: string) {
    await this.start('/api/therapists', email, password);
  }

  async signOut() {
    if (this.token())
      await firstValueFrom(this.http.delete('/api/sessions')).catch(() => undefined);
    this.forget();
  }

  /** The server no longer knows this token (expired, or signed out elsewhere): back to signing in. */
  forget() {
    this.keep(null);
    void this.router.navigateByUrl('/login');
  }

  private async start(url: string, email: string, password: string) {
    const answer = await firstValueFrom(
      this.http.post<{ token: string }>(url, { email, password }),
    );
    this.keep(answer.token);
  }

  private keep(token: string | null) {
    this.token.set(token);
    try {
      if (token) localStorage.setItem(TOKEN_KEY, token);
      else localStorage.removeItem(TOKEN_KEY);
    } catch {
      // Not kept: signed in only until the page closes.
    }
  }
}

/** What to tell the therapist when the server said no. */
export function problemText(error: unknown, about: 'signIn' | 'signUp' | 'save'): string {
  if (!(error instanceof HttpErrorResponse)) return 'משהו השתבש. כדאי לנסות שוב.';
  switch (error.status) {
    case 0:
      return 'אין חיבור לשרת. כדאי לבדוק את האינטרנט ולנסות שוב.';
    case 401:
      return about === 'signIn' ? 'המייל או הסיסמה לא נכונים.' : 'צריך להתחבר מחדש.';
    case 409:
      return 'למייל הזה כבר יש חשבון. אפשר להתחבר אליו.';
    case 429:
      return 'יותר מדי ניסיונות. כדאי לחכות כמה דקות ולנסות שוב.';
    case 400:
      return about === 'save'
        ? 'משהו בפרטים לא תקין. כדאי לבדוק אותם.'
        : 'צריך מייל תקין וסיסמה של 8 תווים לפחות.';
    default:
      return 'משהו השתבש בשרת. כדאי לנסות שוב בעוד כמה דקות.';
  }
}
