import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export interface Patient {
  id: number;
  name: string;
  /** Digits, starting with 972. */
  phone: string;
  /** In shekels, or null. */
  sessionPrice: number | null;
}

export interface PatientForm {
  name: string;
  phone: string;
  sessionPrice: number | null;
}

@Injectable({ providedIn: 'root' })
export class Patients {
  private readonly http = inject(HttpClient);

  list = () => firstValueFrom(this.http.get<Patient[]>('/api/patients'));
  add = (form: PatientForm) => firstValueFrom(this.http.post<Patient>('/api/patients', form));
  change = (id: number, form: PatientForm) =>
    firstValueFrom(this.http.put<Patient>(`/api/patients/${id}`, form));
  remove = (id: number) => firstValueFrom(this.http.delete<void>(`/api/patients/${id}`));
}
