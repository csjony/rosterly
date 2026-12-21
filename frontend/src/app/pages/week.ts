import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { RosterApi, ShiftDraft, problemOf } from '../core/api';
import { GridRow, buildGrid } from '../core/grid';
import { Employee, Roster, Shift, Violation } from '../core/models';
import { Session } from '../core/session';
import { addDays, localDate, localTime, weekDays, weekStart, zonedToInstant } from '../core/time';

interface Editor {
  shift: Shift | null; // null = new shift
  employeeId: number | null;
  position: string;
  date: string;
  start: string;
  end: string;
  note: string;
}

@Component({
  selector: 'app-week',
  imports: [FormsModule],
  templateUrl: './week.html',
})
export class WeekPage {
  private readonly api = inject(RosterApi);
  protected readonly session = inject(Session);

  protected readonly monday = signal(weekStart(new Date().toISOString().slice(0, 10)));
  protected readonly days = computed(() => weekDays(this.monday()));
  protected readonly employees = signal<Employee[]>([]);
  protected readonly roster = signal<Roster | null>(null);
  protected readonly editor = signal<Editor | null>(null);
  protected readonly violations = signal<Violation[]>([]);
  protected readonly error = signal('');

  protected readonly zone = computed(() => this.session.me()?.team.timeZone ?? 'UTC');
  protected readonly rows = computed<GridRow[]>(() => {
    const r = this.roster();
    return r ? buildGrid(this.employees(), r.shifts, r.leave, this.days(), this.zone()) : [];
  });

  constructor() {
    void this.load();
  }

  private get teamId(): number {
    return this.session.me()!.team.id;
  }

  async load(): Promise<void> {
    if (!this.session.me()) {
      await this.session.load();
    }
    const [employees, roster] = await Promise.all([
      firstValueFrom(this.api.employees(this.teamId)),
      firstValueFrom(this.api.roster(this.teamId, this.monday())),
    ]);
    this.employees.set(employees);
    this.roster.set(roster);
  }

  move(weeks: number): void {
    this.monday.set(addDays(this.monday(), 7 * weeks));
    void this.load();
  }

  time(instant: string): string {
    return localTime(instant, this.zone());
  }

  startNew(date: string, employeeId: number | null): void {
    if (!this.session.isManager()) {
      return;
    }
    this.violations.set([]);
    this.error.set('');
    this.editor.set({
      shift: null,
      employeeId,
      position: 'reception',
      date,
      start: '09:00',
      end: '17:00',
      note: '',
    });
  }

  edit(shift: Shift): void {
    if (!this.session.isManager()) {
      return;
    }
    this.violations.set([]);
    this.error.set('');
    this.editor.set({
      shift,
      employeeId: shift.employeeId,
      position: shift.position,
      date: localDate(shift.startsAt, this.zone()),
      start: this.time(shift.startsAt),
      end: this.time(shift.endsAt),
      note: shift.note ?? '',
    });
  }

  /** A shift that ends at or before it starts runs past midnight into the next day. */
  draft(e: Editor): ShiftDraft {
    const endDate = e.end <= e.start ? addDays(e.date, 1) : e.date;
    return {
      employeeId: e.employeeId,
      position: e.position.trim(),
      startsAt: zonedToInstant(e.date, e.start, this.zone()),
      endsAt: zonedToInstant(endDate, e.end, this.zone()),
      note: e.note || null,
    };
  }

  async check(): Promise<void> {
    const e = this.editor();
    if (!e || e.employeeId == null) {
      this.violations.set([]);
      return;
    }
    const d = this.draft(e);
    this.violations.set(
      await firstValueFrom(
        this.api.checkShift(this.teamId, e.employeeId, d.startsAt, d.endsAt, e.shift?.id),
      ),
    );
  }

  async save(): Promise<void> {
    const e = this.editor();
    if (!e) {
      return;
    }
    try {
      const d = this.draft(e);
      await firstValueFrom(
        e.shift ? this.api.updateShift(e.shift, d) : this.api.createShift(this.teamId, d),
      );
      this.editor.set(null);
      await this.load();
    } catch (err) {
      const p = problemOf(err);
      this.error.set(p.detail ?? 'Could not save the shift.');
      this.violations.set(p.violations ?? []);
    }
  }

  async remove(): Promise<void> {
    const shift = this.editor()?.shift;
    if (shift) {
      await firstValueFrom(this.api.deleteShift(shift.id));
      this.editor.set(null);
      await this.load();
    }
  }

  update(patch: Partial<Editor>): void {
    const e = this.editor();
    if (e) {
      this.editor.set({ ...e, ...patch });
      void this.check();
    }
  }
}
