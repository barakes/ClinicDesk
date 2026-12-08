import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export type Method = 'bit' | 'cash' | 'transfer' | 'other';

export const METHODS: { id: Method; name: string }[] = [
  { id: 'bit', name: 'ביט' },
  { id: 'cash', name: 'מזומן' },
  { id: 'transfer', name: 'העברה' },
  { id: 'other', name: 'אחר' },
];

export const methodName = (m: string | null) => METHODS.find((x) => x.id === m)?.name ?? '';

export interface OwedSession {
  id: number;
  startsAt: string;
  price: number | null;
}

export interface Owing {
  patientId: number;
  name: string;
  phone: string;
  sessions: OwedSession[];
  total: number;
  unpriced: number;
}

export interface PaidSession {
  id: number;
  patientName: string;
  startsAt: string;
  price: number | null;
  method: Method;
  paidAt: string;
}

export interface Overview {
  owing: Owing[];
  owedTotal: number;
  month: { month: string; total: number; sessions: PaidSession[] };
}

@Injectable({ providedIn: 'root' })
export class Payments {
  private readonly http = inject(HttpClient);

  overview = (month: string) =>
    firstValueFrom(this.http.get<Overview>('/api/payments', { params: { month } }));
  pay = (appointmentId: number, method: Method, price?: number | null) =>
    firstValueFrom(
      this.http.post<void>(`/api/appointments/${appointmentId}/payment`, {
        method,
        price: price ?? null,
      }),
    );
  unpay = (appointmentId: number) =>
    firstValueFrom(this.http.delete<void>(`/api/appointments/${appointmentId}/payment`));
  payAll = (patientId: number, method: Method) =>
    firstValueFrom(
      this.http.post<{ paid: number }>(`/api/patients/${patientId}/payment`, { method }),
    );
}

const MONTHS = [
  'ינואר',
  'פברואר',
  'מרץ',
  'אפריל',
  'מאי',
  'יוני',
  'יולי',
  'אוגוסט',
  'ספטמבר',
  'אוקטובר',
  'נובמבר',
  'דצמבר',
];

/** "2026-12" for a date's month. */
export const monthOf = (d: Date) =>
  `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;

/** "דצמבר 2026" */
export function monthTitle(month: string): string {
  const [y, m] = month.split('-').map(Number);
  return `${MONTHS[m - 1]} ${y}`;
}

export function addMonths(month: string, n: number): string {
  const [y, m] = month.split('-').map(Number);
  return monthOf(new Date(y, m - 1 + n, 1));
}

/** "1,250 ₪" */
export const shekels = (n: number) => `${n.toLocaleString('he-IL')} ₪`;

/** A gentle note about what's owed, for WhatsApp. Written to anyone: no "you" as male or female. */
export function owedMessage(o: Owing): string {
  const first = o.name.trim().split(/\s+/)[0];
  const count = o.sessions.length === 1 ? 'פגישה אחת' : `${o.sessions.length} פגישות`;
  const amount = o.total > 0 ? ` (${shekels(o.total)})` : '';
  return `היי ${first}, תזכורת קטנה לגבי התשלום על ${count}${amount}. תודה!`;
}
