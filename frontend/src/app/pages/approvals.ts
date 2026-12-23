import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { RosterApi, problemOf } from '../core/api';
import { LEAVE_TYPE, ago, dayLabel, initials, positionLabel, rangeLabel, tone } from '../core/fmt';
import { PendingLeave } from '../core/models';
import { Session } from '../core/session';
import { localDate, localTime } from '../core/time';
import { Toast } from '../core/toast';

@Component({
  selector: 'app-approvals',
  imports: [FormsModule],
  styles: `
    .req {
      display: grid;
      gap: 12px;
    }
    .req-head {
      display: flex;
      gap: 12px;
      align-items: center;
      flex-wrap: wrap;
    }
    .req-head h2 {
      font-size: 17px;
    }
    .impact {
      display: grid;
      gap: 6px;
    }
    .impact .line {
      display: flex;
      gap: 10px;
      align-items: center;
      font-size: 13px;
    }
    .decide {
      display: flex;
      gap: 8px;
      align-items: center;
      flex-wrap: wrap;
    }
    .decide input {
      flex: 1;
      min-width: 220px;
    }
  `,
  template: `
    <div class="page">
      <div class="head">
        <div>
          <h1>Leave to approve</h1>
          <p>
            Each request shows the shifts it would leave empty. Approving opens those shifts so
            someone else can take them.
          </p>
        </div>
      </div>
      @if (error()) {
        <div class="note bad" style="margin-bottom:12px">{{ error() }}</div>
      }
      @for (p of pending(); track p.leave.id) {
        <div class="panel req">
          <div class="req-head">
            <span class="avatar lg {{ tone(positionOf(p)) }}">{{
              initials(p.leave.employeeName)
            }}</span>
            <div>
              <h2>
                {{ p.leave.employeeName }}: {{ rangeLabel(p.leave.firstDay, p.leave.lastDay) }}
              </h2>
              <div class="muted">
                {{ LEAVE_TYPE[p.leave.type]
                }}{{ p.leave.reason ? ' · “' + p.leave.reason + '”' : '' }}
              </div>
            </div>
            <span class="spacer"></span>
            <span class="badge"
              >{{ p.workingDays }} working day{{ p.workingDays === 1 ? '' : 's' }}</span
            >
            @if (p.leave.type === 'ANNUAL') {
              <span class="badge {{ p.remainingDays < 0 ? 'bad' : 'ok' }}"
                >{{ p.remainingDays }} days left after this</span
              >
            }
          </div>
          @if (p.clashingShifts.length) {
            <div class="note impact">
              <b
                >Approving leaves {{ p.clashingShifts.length }} shift{{
                  p.clashingShifts.length === 1 ? '' : 's'
                }}
                empty:</b
              >
              @for (s of p.clashingShifts; track s.id) {
                <div class="line">
                  <span class="badge {{ tone(s.position) }}">{{
                    positionLabel(s.position)
                  }}</span>{{ dayLabel(day(s.startsAt)) }}, {{ t(s.startsAt) }}–{{ t(s.endsAt) }}
                </div>
              }
            </div>
          } @else {
            <div class="note ok">No shifts are booked on these days, so nothing needs cover.</div>
          }
          <div class="decide">
            <input
              [(ngModel)]="notes[p.leave.id]"
              [name]="'note' + p.leave.id"
              placeholder="Note to {{ first(p.leave.employeeName) }} (needed to turn it down)"
              maxlength="500"
            />
            <button (click)="reject(p)" [disabled]="busy()">Turn down</button>
            <button class="primary" (click)="approve(p)" [disabled]="busy()">
              {{
                p.clashingShifts.length
                  ? 'Approve and open ' +
                    p.clashingShifts.length +
                    ' shift' +
                    (p.clashingShifts.length === 1 ? '' : 's')
                  : 'Approve'
              }}
            </button>
          </div>
        </div>
      } @empty {
        <div class="panel empty">
          No leave requests are waiting. Requests appear here as soon as someone sends one.
        </div>
      }
    </div>
  `,
})
export class ApprovalsPage {
  private readonly api = inject(RosterApi);
  private readonly session = inject(Session);
  private readonly toast = inject(Toast);
  protected readonly pending = signal<PendingLeave[]>([]);
  protected readonly positions = signal<Record<number, string>>({});
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected notes: Record<number, string> = {};
  protected readonly LEAVE_TYPE = LEAVE_TYPE;
  protected readonly rangeLabel = rangeLabel;
  protected readonly dayLabel = dayLabel;
  protected readonly initials = initials;
  protected readonly tone = tone;
  protected readonly positionLabel = positionLabel;
  protected readonly ago = ago;
  private readonly zone = computed(() => this.session.me()?.team.timeZone ?? 'UTC');

  constructor() {
    void this.load();
  }

  private get teamId(): number {
    return this.session.me()!.team.id;
  }

  async load(): Promise<void> {
    const [pending, people] = await Promise.all([
      firstValueFrom(this.api.pendingLeave(this.teamId)),
      firstValueFrom(this.api.employees(this.teamId)).catch(() => []),
    ]);
    this.pending.set(pending);
    this.positions.set(Object.fromEntries(people.map((p) => [p.id, p.position ?? ''])));
  }

  protected positionOf(p: PendingLeave): string {
    return this.positions()[p.leave.employeeId] ?? '';
  }

  protected first(name: string): string {
    return name.replace(/^Dr /, '').split(' ')[0];
  }

  protected t(i: string): string {
    return localTime(i, this.zone());
  }

  protected day(i: string): string {
    return localDate(i, this.zone());
  }

  async approve(p: PendingLeave): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(
        this.api.approveLeave(
          p.leave.id,
          this.notes[p.leave.id] ?? '',
          p.clashingShifts.length > 0,
        ),
      );
      this.toast.show(
        `Approved ${this.first(p.leave.employeeName)}'s leave${p.clashingShifts.length ? `; ${p.clashingShifts.length} shift${p.clashingShifts.length === 1 ? ' is' : 's are'} now open` : ''}`,
      );
      await this.load();
    } catch (err) {
      this.error.set(problemOf(err).detail ?? 'Could not approve.');
    } finally {
      this.busy.set(false);
    }
  }

  async reject(p: PendingLeave): Promise<void> {
    if (!(this.notes[p.leave.id] ?? '').trim()) {
      this.error.set(`Add a note so ${this.first(p.leave.employeeName)} knows why.`);
      return;
    }
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(this.api.rejectLeave(p.leave.id, this.notes[p.leave.id]));
      this.toast.show(`Turned down ${this.first(p.leave.employeeName)}'s request`);
      await this.load();
    } catch (err) {
      this.error.set(problemOf(err).detail ?? 'Could not turn it down.');
    } finally {
      this.busy.set(false);
    }
  }
}
