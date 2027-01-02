import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { RosterApi, problemOf } from '../core/api';
import { LEAVE_TYPE, dayLabel, rangeLabel, today } from '../core/fmt';
import { Balance, Leave, LeaveType } from '../core/models';
import { Session } from '../core/session';
import { Toast } from '../core/toast';

const STATUS: Record<string, [string, string]> = {
  PENDING: ['Waiting', 'warn'],
  APPROVED: ['Approved', 'ok'],
  REJECTED: ['Turned down', 'bad'],
  CANCELLED: ['Cancelled', ''],
};

@Component({
  selector: 'app-leave',
  imports: [FormsModule],
  styles: `
    .ring {
      display: flex;
      gap: 18px;
      align-items: center;
    }
    .ring svg {
      width: 96px;
      height: 96px;
      transform: rotate(-90deg);
    }
    .ring .big {
      font-size: 28px;
      font-weight: 700;
      line-height: 1;
    }
    .types {
      display: flex;
      gap: 6px;
    }
    .types button.on {
      border-color: var(--brand);
      background: var(--brand-soft);
      color: var(--brand-dark);
    }
    form {
      display: grid;
      gap: 12px;
    }
  `,
  template: `
    <div class="page">
      <div class="head">
        <div>
          <h1>My leave</h1>
          <p>
            Ask for time off and see where your requests stand. Your manager sees which of your
            shifts each request would leave empty.
          </p>
        </div>
      </div>
      <div class="grid2">
        <div>
          @if (balance(); as b) {
            <div class="panel">
              <h2>{{ b.year }} allowance</h2>
              <div class="ring">
                <svg viewBox="0 0 36 36">
                  <circle
                    cx="18"
                    cy="18"
                    r="15.9"
                    fill="none"
                    stroke="#eef2f4"
                    stroke-width="3.4"
                  />
                  <circle
                    cx="18"
                    cy="18"
                    r="15.9"
                    fill="none"
                    stroke="#0f766e"
                    stroke-width="3.4"
                    [attr.stroke-dasharray]="usedPct() + ' 100'"
                  />
                  <circle
                    cx="18"
                    cy="18"
                    r="15.9"
                    fill="none"
                    stroke="#f59e0b"
                    stroke-width="3.4"
                    [attr.stroke-dasharray]="pendingPct() + ' 100'"
                    [attr.stroke-dashoffset]="-usedPct()"
                  />
                </svg>
                <div>
                  <div class="big">{{ b.remaining }}</div>
                  <div class="muted">days left of {{ b.allowance }}</div>
                  <div class="small" style="margin-top:6px">
                    <span class="badge ok">{{ b.taken }} taken</span>
                    <span class="badge warn">{{ b.pending }} waiting</span>
                  </div>
                </div>
              </div>
            </div>
          }
          <div class="panel">
            <h2>Your requests</h2>
            <table class="t">
              <thead>
                <tr>
                  <th>Dates</th>
                  <th>Type</th>
                  <th>Status</th>
                  <th><span class="sr">Actions</span></th>
                </tr>
              </thead>
              <tbody>
                @for (l of requests(); track l.id) {
                  <tr>
                    <td>
                      <b>{{ rangeLabel(l.firstDay, l.lastDay) }}</b>
                      @if (l.reason) {
                        <div class="muted small">{{ l.reason }}</div>
                      }
                    </td>
                    <td>{{ LEAVE_TYPE[l.type] }}</td>
                    <td>
                      <span class="badge {{ STATUS[l.status][1] }}">{{ STATUS[l.status][0] }}</span>
                      @if (l.decisionNote) {
                        <div class="muted small">“{{ l.decisionNote }}”</div>
                      }
                    </td>
                    <td class="num">
                      @if (cancellable(l)) {
                        <button class="sm" (click)="cancel(l)">Cancel</button>
                      }
                    </td>
                  </tr>
                } @empty {
                  <tr>
                    <td colspan="4" class="empty">No leave requested yet.</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </div>
        <div class="panel">
          <h2>Ask for leave</h2>
          <form (ngSubmit)="submit()">
            <div class="types">
              @for (t of types; track t) {
                <button type="button" [class.on]="type === t" (click)="type = t">
                  {{ LEAVE_TYPE[t] }}
                </button>
              }
            </div>
            <div class="fields">
              <label class="f"
                >First day<input type="date" name="first" [(ngModel)]="first" required
              /></label>
              <label class="f"
                >Last day<input type="date" name="last" [(ngModel)]="last" [min]="first"
              /></label>
            </div>
            <label class="f"
              >Reason<input
                name="reason"
                [(ngModel)]="reason"
                maxlength="500"
                placeholder="Optional"
              /><span class="hint">{{
                type === 'SICK'
                  ? 'Sick leave can start in the past.'
                  : "Weekends don't count against your allowance."
              }}</span></label
            >
            @if (error()) {
              <div class="note bad">{{ error() }}</div>
            }
            <div class="row">
              <button class="primary" type="submit" [disabled]="!first">Send request</button>
            </div>
          </form>
        </div>
      </div>
    </div>
  `,
})
export class LeavePage {
  private readonly api = inject(RosterApi);
  private readonly toast = inject(Toast);
  private readonly session = inject(Session);
  protected readonly requests = signal<Leave[]>([]);
  protected readonly balance = signal<Balance | null>(null);
  protected readonly error = signal('');
  protected readonly LEAVE_TYPE = LEAVE_TYPE;
  protected readonly STATUS = STATUS;
  protected readonly rangeLabel = rangeLabel;
  protected readonly types: LeaveType[] = ['ANNUAL', 'SICK', 'UNPAID'];
  protected first = '';
  protected last = '';
  protected type: LeaveType = 'ANNUAL';
  protected reason = '';
  protected readonly usedPct = computed(() => {
    const b = this.balance();
    return b && b.allowance ? (100 * b.taken) / b.allowance : 0;
  });
  protected readonly pendingPct = computed(() => {
    const b = this.balance();
    return b && b.allowance ? (100 * b.pending) / b.allowance : 0;
  });

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    const year = Number(today(this.session.me()?.team.timeZone ?? 'UTC').slice(0, 4));
    const [requests, balance] = await Promise.all([
      firstValueFrom(this.api.myLeave()),
      firstValueFrom(this.api.balance(year)),
    ]);
    this.requests.set(requests);
    this.balance.set(balance);
  }

  protected cancellable(l: Leave): boolean {
    return (
      l.status === 'PENDING' ||
      (l.status === 'APPROVED' && l.firstDay > today(this.session.me()?.team.timeZone ?? 'UTC'))
    );
  }

  async submit(): Promise<void> {
    this.error.set('');
    try {
      await firstValueFrom(
        this.api.requestLeave(this.first, this.last || this.first, this.type, this.reason),
      );
      this.toast.show(
        `Request for ${rangeLabel(this.first, this.last || this.first)} sent to your manager`,
      );
      this.first = this.last = this.reason = '';
      await this.load();
    } catch (err) {
      this.error.set(problemOf(err).detail ?? 'Could not send the request.');
    }
  }

  async cancel(l: Leave): Promise<void> {
    try {
      await firstValueFrom(this.api.cancelLeave(l.id));
      this.toast.show(`Cancelled your leave for ${dayLabel(l.firstDay)}`);
      await this.load();
    } catch (err) {
      this.error.set(problemOf(err).detail ?? 'Could not cancel.');
    }
  }
}
