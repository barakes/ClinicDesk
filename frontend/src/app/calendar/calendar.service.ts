import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { isoWithOffset } from './week';

export interface Appointment {
  id: number;
  patientId: number;
  patientName: string;
  startsAt: string;
  endsAt: string;
  weekly: boolean;
  /** The patient's answer through the reminder's link. */
  response: 'coming' | 'cancel' | null;
  /** This session's price, or the patient's usual one. */
  price: number | null;
  /** How it was paid, or null. */
  paidMethod: 'bit' | 'cash' | 'transfer' | 'other' | null;
}

@Injectable({ providedIn: 'root' })
export class Calendar {
  private readonly http = inject(HttpClient);

  between = (from: Date, to: Date) =>
    firstValueFrom(
      this.http.get<Appointment[]>('/api/appointments', {
        params: { from: from.toISOString(), to: to.toISOString() },
      }),
    );

  book = (patientId: number, startsAt: Date, minutes: number, weeks: number) =>
    firstValueFrom(
      this.http.post<Appointment[]>('/api/appointments', {
        patientId,
        startsAt: isoWithOffset(startsAt),
        minutes,
        weeks,
      }),
    );

  move = (id: number, startsAt: Date, minutes: number) =>
    firstValueFrom(
      this.http.put<Appointment>(`/api/appointments/${id}`, {
        startsAt: isoWithOffset(startsAt),
        minutes,
      }),
    );

  cancel = (id: number, andFollowing: boolean) =>
    firstValueFrom(
      this.http.delete<{ cancelled: number }>(`/api/appointments/${id}`, {
        params: { andFollowing },
      }),
    );
}

/** The times the server said are taken (409), or null if that wasn't the problem. */
export function takenTimes(error: unknown): Date[] | null {
  if (
    error instanceof HttpErrorResponse &&
    error.status === 409 &&
    Array.isArray(error.error?.taken)
  ) {
    return (error.error.taken as string[]).map((t) => new Date(t));
  }
  return null;
}
