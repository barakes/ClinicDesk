import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { problemText } from '../core/auth';
import { looksLikeIsraeliPhone, showPhone } from '../core/phone';
import { WAKING, slowAfter } from '../core/slow';
import { Patient, PatientForm, Patients as PatientsApi } from './patients.service';

/** What's being edited: a new patient, or one from the list. */
type Editing = { id: number | null; name: string; phone: string; price: string };

const empty = (): Editing => ({ id: null, name: '', phone: '', price: '' });

/** The therapist's patients: search, add, change, delete. */
@Component({
  selector: 'app-patients',
  imports: [FormsModule],
  templateUrl: './patients.html',
  styleUrl: './patients.css',
})
export class PatientsPage {
  private readonly api = inject(PatientsApi);

  protected readonly patients = signal<Patient[] | null>(null);
  protected readonly loadProblem = signal<string | null>(null);
  protected readonly search = signal('');
  protected readonly editing = signal<Editing | null>(null);
  protected readonly confirmDelete = signal<number | null>(null);
  protected readonly busy = signal(false);
  protected readonly problem = signal<string | null>(null);
  protected readonly loading = computed(() => this.patients() === null && !this.loadProblem());
  protected readonly slow = slowAfter(computed(() => this.busy() || this.loading()));
  protected readonly waking = WAKING;
  protected readonly showPhone = showPhone;

  /** Matches the name, or the phone however it's typed (050..., 50..., 972...). */
  protected readonly shown = computed(() => {
    const all = this.patients() ?? [];
    const q = this.search().trim();
    if (!q) return all;
    const digits = q.replace(/\D/g, '').replace(/^0/, '');
    return all.filter(
      (p) => p.name.includes(q) || (digits.length >= 3 && p.phone.slice(3).includes(digits)),
    );
  });

  constructor() {
    void this.load();
  }

  protected async load() {
    this.loadProblem.set(null);
    try {
      this.patients.set(await this.api.list());
    } catch (e) {
      this.loadProblem.set(problemText(e, 'save'));
    }
  }

  protected startAdding() {
    this.problem.set(null);
    this.editing.set(empty());
  }

  protected startEditing(p: Patient) {
    this.problem.set(null);
    this.confirmDelete.set(null);
    this.editing.set({
      id: p.id,
      name: p.name,
      phone: showPhone(p.phone),
      price: p.sessionPrice?.toString() ?? '',
    });
  }

  protected cancel() {
    this.editing.set(null);
    this.problem.set(null);
  }

  /** The form's own check first, in words the therapist can act on; then the server. */
  protected async save() {
    const e = this.editing();
    if (!e || this.busy()) return;
    const name = e.name.trim();
    const price = e.price.trim() === '' ? null : Number(e.price);
    if (!name) return this.problem.set('צריך שם.');
    if (name.length > 60) return this.problem.set('השם ארוך מדי (עד 60 תווים).');
    if (!looksLikeIsraeliPhone(e.phone))
      return this.problem.set('מספר הטלפון לא נראה תקין. לדוגמה: 050-1234567.');
    if (price !== null && (!Number.isInteger(price) || price < 0 || price > 10000)) {
      return this.problem.set('המחיר לפגישה הוא מספר שלם בין 0 ל־10,000 ₪, או ריק.');
    }
    const form: PatientForm = { name, phone: e.phone, sessionPrice: price };
    this.busy.set(true);
    this.problem.set(null);
    try {
      const saved = e.id === null ? await this.api.add(form) : await this.api.change(e.id, form);
      this.patients.update((all) =>
        [...(all ?? []).filter((p) => p.id !== saved.id), saved].sort((a, b) =>
          a.name.localeCompare(b.name, 'he'),
        ),
      );
      this.editing.set(null);
    } catch (err) {
      this.problem.set(problemText(err, 'save'));
    } finally {
      this.busy.set(false);
    }
  }

  protected async remove(p: Patient) {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await this.api.remove(p.id);
      this.patients.update((all) => (all ?? []).filter((x) => x.id !== p.id));
      this.confirmDelete.set(null);
    } catch (err) {
      this.loadProblem.set(problemText(err, 'save'));
    } finally {
      this.busy.set(false);
    }
  }

  protected update(field: keyof Omit<Editing, 'id'>, value: string) {
    this.editing.update((e) => (e ? { ...e, [field]: value } : e));
  }
}
