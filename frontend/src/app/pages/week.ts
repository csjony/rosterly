import { Component, ElementRef, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { RosterApi, ShiftDraft, problemOf } from '../core/api';
import {
  LEAVE_TYPE,
  POSITION_ORDER,
  dayLabel,
  hours,
  initials,
  positionLabel,
  today,
  tone,
} from '../core/fmt';
import { GridRow, buildGrid } from '../core/grid';
import { CopyResult, DayCoverage, Employee, Roster, Shift, Violation } from '../core/models';
import { Session } from '../core/session';
import { addDays, localDate, localTime, weekDays, weekStart, zonedToInstant } from '../core/time';
import { Toast } from '../core/toast';

interface Editor {
  shift: Shift | null; // null = new shift
  employeeId: number | null;
  position: string;
  date: string;
  start: string;
  end: string;
  note: string;
}

interface Group {
  position: string;
  rows: GridRow[];
}

/** The usual shifts of each position, offered as one-click times in the editor. */
export const PRESETS: Record<string, [string, string, string][]> = {
  reception: [
    ['Early', '07:30', '15:30'],
    ['Middle', '10:00', '18:00'],
    ['Late', '12:30', '20:30'],
    ['Saturday', '09:00', '13:00'],
  ],
  nurse: [
    ['Day', '08:00', '16:00'],
    ['Late', '11:30', '19:30'],
    ['Saturday', '09:00', '13:00'],
  ],
  doctor: [
    ['Morning', '08:00', '16:30'],
    ['Evening', '11:30', '20:00'],
    ['Saturday', '09:00', '13:00'],
  ],
  assistant: [['Day', '09:00', '17:00']],
};

@Component({
  selector: 'app-week',
  imports: [FormsModule],
  templateUrl: './week.html',
  styleUrl: './week.css',
})
export class WeekPage {
  private readonly api = inject(RosterApi);
  private readonly toast = inject(Toast);
  protected readonly session = inject(Session);

  protected readonly zone = computed(() => this.session.me()?.team.timeZone ?? 'UTC');
  protected readonly today = computed(() => today(this.zone()));
  protected readonly monday = signal(weekStart(today(this.session.me()?.team.timeZone ?? 'UTC')));
  protected readonly days = computed(() => weekDays(this.monday()));
  protected readonly employees = signal<Employee[]>([]);
  protected readonly roster = signal<Roster | null>(null);
  protected readonly coverage = signal<DayCoverage[]>([]);
  protected readonly editor = signal<Editor | null>(null);
  protected readonly violations = signal<Violation[]>([]);
  protected readonly checked = signal(false);
  protected readonly error = signal('');
  protected readonly copyResult = signal<CopyResult | null>(null);
  protected readonly busy = signal(false);
  protected readonly dragging = signal<Shift | null>(null);
  protected readonly dropTarget = signal('');

  protected readonly positionLabel = positionLabel;
  protected readonly tone = tone;
  protected readonly initials = initials;
  protected readonly hours = hours;
  protected readonly dayLabel = dayLabel;
  protected readonly LEAVE_TYPE = LEAVE_TYPE;
  protected readonly PRESETS = PRESETS;
  protected readonly positions = POSITION_ORDER;

  protected readonly rows = computed<GridRow[]>(() => {
    const r = this.roster();
    const staff = this.employees().filter((e) => e.role !== 'MANAGER');
    return r ? buildGrid(staff, r.shifts, r.leave, this.days(), this.zone()) : [];
  });
  protected readonly openRow = computed(() => this.rows().find((r) => r.employee === null) ?? null);
  protected readonly groups = computed<Group[]>(() => {
    const rows = this.rows().filter((r) => r.employee);
    const order = [...new Set([...POSITION_ORDER, ...rows.map((r) => r.employee!.position ?? '')])];
    return order
      .map((position) => ({
        position,
        rows: rows.filter((r) => (r.employee!.position ?? '') === position),
      }))
      .filter((g) => g.rows.length);
  });
  protected readonly totals = computed(() => {
    const shifts = this.roster()?.shifts ?? [];
    const minutes = shifts.reduce(
      (m, s) => m + (Date.parse(s.endsAt) - Date.parse(s.startsAt)) / 60000,
      0,
    );
    return {
      shifts: shifts.length,
      open: shifts.filter((s) => s.employeeId === null).length,
      minutes,
    };
  });
  protected readonly empty = computed(
    () => this.roster() !== null && this.roster()!.shifts.length === 0,
  );

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;

  constructor() {
    void this.load();
  }

  private get teamId(): number {
    return this.session.me()!.team.id;
  }

  async load(): Promise<void> {
    const [employees, roster, coverage] = await Promise.all([
      firstValueFrom(this.api.employees(this.teamId)),
      firstValueFrom(this.api.roster(this.teamId, this.monday())),
      firstValueFrom(this.api.coverage(this.teamId, this.monday())),
    ]);
    this.employees.set(employees);
    this.roster.set(roster);
    this.coverage.set(coverage);
    // On a phone the week is wider than the screen, so it opens on today.
    setTimeout(() => {
      const today = this.host.querySelector<HTMLElement>('th.today');
      const names = this.host.querySelector<HTMLElement>('th.person-col');
      today
        ?.closest('.board-wrap')
        ?.scrollTo({ left: today.offsetLeft - (names?.offsetWidth ?? 0) });
    });
  }

  move(weeks: number): void {
    this.monday.set(weeks === 0 ? weekStart(this.today()) : addDays(this.monday(), 7 * weeks));
    void this.load();
  }

  protected weekLabel(): string {
    const m = this.monday();
    return `${dayLabel(m, { day: 'numeric', month: 'short' })} – ${dayLabel(addDays(m, 6), { day: 'numeric', month: 'short', year: 'numeric' })}`;
  }

  protected relative(): string {
    const diff = Math.round(
      (Date.parse(this.monday()) - Date.parse(weekStart(this.today()))) / (7 * 86400000),
    );
    return diff === 0
      ? 'This week'
      : diff === 1
        ? 'Next week'
        : diff === -1
          ? 'Last week'
          : diff > 0
            ? `In ${diff} weeks`
            : `${-diff} weeks ago`;
  }

  time(instant: string): string {
    return localTime(instant, this.zone());
  }

  protected dayCoverage(date: string): DayCoverage | undefined {
    return this.coverage().find((c) => c.date === date);
  }

  protected isMine(row: GridRow): boolean {
    return row.employee?.id === this.session.me()?.id;
  }

  protected canClaim(s: Shift): boolean {
    const me = this.session.me();
    return (
      !!me &&
      me.role !== 'MANAGER' &&
      s.employeeId === null &&
      s.position === me.position &&
      Date.parse(s.startsAt) > Date.now()
    );
  }

  protected hoursPct(row: GridRow): number {
    const c = row.employee?.contractMinutes ?? 0;
    return c ? Math.min(100, (100 * row.hours * 60) / c) : 0;
  }

  protected hoursClass(row: GridRow): string {
    const c = row.employee?.contractMinutes ?? 0;
    const m = row.hours * 60;
    return m > c ? 'over' : m < c * 0.75 ? 'under' : '';
  }

  // ---- editing ----

  startNew(date: string, employee: Employee | null, position?: string): void {
    if (!this.session.isManager()) {
      return;
    }
    const pos = employee?.position ?? position ?? 'reception';
    const [, start, end] = (date === addDays(this.monday(), 5)
      ? PRESETS[pos]?.find((p) => p[0] === 'Saturday')
      : null) ??
      PRESETS[pos]?.[0] ?? ['', '09:00', '17:00'];
    this.open({
      shift: null,
      employeeId: employee?.id ?? null,
      position: pos,
      date,
      start,
      end,
      note: '',
    });
  }

  edit(shift: Shift, event?: Event): void {
    event?.stopPropagation();
    if (!this.session.isManager()) {
      return;
    }
    this.open({
      shift,
      employeeId: shift.employeeId,
      position: shift.position,
      date: localDate(shift.startsAt, this.zone()),
      start: this.time(shift.startsAt),
      end: this.time(shift.endsAt),
      note: shift.note ?? '',
    });
  }

  private open(e: Editor): void {
    this.violations.set([]);
    this.error.set('');
    this.editor.set(e);
    void this.check();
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
    this.checked.set(false);
    if (!e || e.employeeId == null) {
      this.violations.set([]);
      return;
    }
    const d = this.draft(e);
    try {
      this.violations.set(
        await firstValueFrom(
          this.api.checkShift(
            this.teamId,
            e.employeeId,
            d.startsAt,
            d.endsAt,
            e.shift?.id ?? undefined,
          ),
        ),
      );
      this.checked.set(true);
    } catch {
      this.violations.set([]);
    }
  }

  update(patch: Partial<Editor>): void {
    const e = this.editor();
    if (e) {
      this.editor.set({ ...e, ...patch });
      void this.check();
    }
  }

  protected peopleFor(position: string): Employee[] {
    const staff = this.employees().filter((e) => e.role !== 'MANAGER');
    return [
      ...staff.filter((e) => e.position === position),
      ...staff.filter((e) => e.position !== position),
    ];
  }

  async save(): Promise<void> {
    const e = this.editor();
    if (!e) {
      return;
    }
    this.busy.set(true);
    try {
      const d = this.draft(e);
      await firstValueFrom(
        e.shift ? this.api.updateShift(e.shift, d) : this.api.createShift(this.teamId, d),
      );
      this.editor.set(null);
      this.toast.show(e.shift ? 'Shift saved' : 'Shift added');
      await this.load();
    } catch (err) {
      const p = problemOf(err);
      this.error.set(p.detail ?? 'Could not save the shift.');
      this.violations.set(p.violations ?? []);
    } finally {
      this.busy.set(false);
    }
  }

  async remove(): Promise<void> {
    const shift = this.editor()?.shift;
    if (shift) {
      await firstValueFrom(this.api.deleteShift(shift));
      this.editor.set(null);
      this.toast.show('Shift removed');
      await this.load();
    }
  }

  // ---- drag and drop: move a shift to another person or day, keeping its times ----

  protected dragStart(s: Shift, ev: DragEvent): void {
    if (!this.session.isManager()) {
      return;
    }
    this.dragging.set(s);
    ev.dataTransfer?.setData('text/plain', String(s.id));
    if (ev.dataTransfer) ev.dataTransfer.effectAllowed = 'move';
  }

  protected dragOver(key: string, ev: DragEvent): void {
    if (this.dragging()) {
      ev.preventDefault();
      this.dropTarget.set(key);
    }
  }

  protected dragEnd(): void {
    this.dragging.set(null);
    this.dropTarget.set('');
  }

  protected async drop(employee: Employee | null, date: string, ev: DragEvent): Promise<void> {
    ev.preventDefault();
    const s = this.dragging();
    this.dragEnd();
    if (!s) return;
    const from = localDate(s.startsAt, this.zone());
    if (from === date && s.employeeId === (employee?.id ?? null)) return;
    const e: Editor = {
      shift: s,
      employeeId: employee?.id ?? null,
      position: s.position,
      date,
      start: this.time(s.startsAt),
      end: this.time(s.endsAt),
      note: s.note ?? '',
    };
    try {
      await firstValueFrom(this.api.updateShift(s, this.draft(e)));
      this.toast.show(`Moved to ${employee ? employee.name : 'open shifts'}, ${dayLabel(date)}`);
      await this.load();
    } catch (err) {
      const p = problemOf(err);
      this.toast.show(
        p.violations?.length
          ? `Can't move it: ${p.violations[0].message}`
          : (p.detail ?? 'Could not move the shift'),
      );
    }
  }

  // ---- open shifts and copying ----

  async claim(s: Shift, event: Event): Promise<void> {
    event.stopPropagation();
    try {
      await firstValueFrom(this.api.claim(s.id));
      this.toast.show(`The ${dayLabel(localDate(s.startsAt, this.zone()))} shift is yours`);
      await this.load();
    } catch (err) {
      const p = problemOf(err);
      this.toast.show(p.violations?.[0]?.message ?? p.detail ?? 'Could not take the shift');
    }
  }

  async copyPrevious(): Promise<void> {
    this.busy.set(true);
    try {
      const result = await firstValueFrom(
        this.api.copyWeek(this.teamId, addDays(this.monday(), -7), this.monday()),
      );
      this.copyResult.set(result);
      await this.load();
    } catch (err) {
      this.toast.show(problemOf(err).detail ?? 'Could not copy the week');
    } finally {
      this.busy.set(false);
    }
  }
}
