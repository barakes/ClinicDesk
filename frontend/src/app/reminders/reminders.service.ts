import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { dateValue } from '../calendar/week';

export interface ReminderSession {
  id: number;
  patientName: string;
  phone: string;
  startsAt: string;
  endsAt: string;
  remindedAt: string | null;
  /** For the patient's link, /c/{answerToken}. */
  answerToken: string;
  response: 'coming' | 'cancel' | null;
}

export interface ReminderDay {
  text: string;
  sessions: ReminderSession[];
}

@Injectable({ providedIn: 'root' })
export class Reminders {
  private readonly http = inject(HttpClient);

  day = (day: Date) =>
    firstValueFrom(
      this.http.get<ReminderDay>('/api/reminders', { params: { day: dateValue(day) } }),
    );
  setText = (text: string) => firstValueFrom(this.http.put<void>('/api/reminders/text', { text }));
  sent = (id: number) =>
    firstValueFrom(this.http.post<{ remindedAt: string }>(`/api/appointments/${id}/reminded`, {}));
  notSent = (id: number) =>
    firstValueFrom(this.http.delete<void>(`/api/appointments/${id}/reminded`));
}
