import { Component, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { RosterApi } from '../core/api';
import { dayLabel, hours, initials, money, positionLabel, today, tone } from '../core/fmt';
import { WeekHours } from '../core/models';
import { Session } from '../core/session';
import { addDays, weekStart } from '../core/time';

@Component({
  selector: 'app-hours',
  styles: `
    /* On a phone: who, how many hours, by how much, and the pay. */
    @media (max-width: 640px) {
      .t :is(th, td) {
        padding-inline: 6px;
      }
      .t :is(th, td):is(:nth-child(2), :nth-child(3)),
      .bar,
      .wide,
      .who .avatar {
        display: none;
      }
      .who b {
        white-space: normal;
      }
    }

    .bar {
      width: 160px;
    }
    .diff.over {
      color: var(--bad);
      font-weight: 600;
    }
    .diff.under {
      color: var(--warn);
      font-weight: 600;
    }
  `,
  template: `
    <div class="page">
      <div class="head">
        <div>
          <h1>Hours and cost</h1>
          <p>
            Rostered hours against each person's contract, and what the week costs at their hourly
            rates.
          </p>
        </div>
        <div class="actions">
          <div class="seg">
            <button (click)="move(-1)">‹</button
            ><button (click)="move(0)">
              Week of {{ dayLabel(monday(), { day: 'numeric', month: 'short' }) }}</button
            ><button (click)="move(1)">›</button>
          </div>
        </div>
      </div>
      @if (data(); as d) {
        <div class="cards">
          <div class="kpi">
            <div class="label">Rostered</div>
            <div class="value">{{ hours(d.scheduledMinutes) }}</div>
            <div class="sub">of {{ hours(d.contractMinutes) }} contracted</div>
          </div>
          <div class="kpi">
            <div class="label">Pay for the week</div>
            <div class="value">{{ money(d.costCents, d.currency) }}</div>
            <div class="sub">before open shifts are filled</div>
          </div>
          <div class="kpi" [class.alert]="d.openShifts">
            <div class="label">Open shifts</div>
            <div class="value">{{ d.openShifts }}</div>
            <div class="sub">{{ hours(d.openMinutes) }} not yet covered</div>
          </div>
          <div class="kpi">
            <div class="label">Over contract</div>
            <div class="value">{{ over() }}</div>
            <div class="sub">{{ under() }} people under three-quarters</div>
          </div>
        </div>
        <div class="panel">
          <table class="t">
            <thead>
              <tr>
                <th>Person</th>
                <th>Role</th>
                <th class="num">Shifts</th>
                <th>Rostered <span class="wide">against contract</span></th>
                <th class="num">Difference</th>
                <th class="num">Pay</th>
              </tr>
            </thead>
            <tbody>
              @for (p of d.people; track p.id) {
                <tr>
                  <td>
                    <span class="who"
                      ><span class="avatar {{ tone(p.position) }}">{{ initials(p.name) }}</span
                      ><b>{{ p.name }}</b></span
                    >
                  </td>
                  <td>
                    <span class="badge {{ tone(p.position) }}">{{
                      positionLabel(p.position)
                    }}</span>
                  </td>
                  <td class="num">{{ p.shifts }}</td>
                  <td>
                    <div style="display:flex;gap:10px;align-items:center">
                      <div class="meter bar">
                        <i
                          [class.over]="p.scheduledMinutes > p.contractMinutes"
                          [class.under]="p.scheduledMinutes < p.contractMinutes * 0.75"
                          [style.width.%]="pct(p.scheduledMinutes, p.contractMinutes)"
                        ></i>
                      </div>
                      <span class="small"
                        >{{ hours(p.scheduledMinutes) }} / {{ hours(p.contractMinutes) }}</span
                      >
                    </div>
                  </td>
                  <td class="num">
                    <span
                      class="diff"
                      [class.over]="p.scheduledMinutes > p.contractMinutes"
                      [class.under]="p.scheduledMinutes < p.contractMinutes * 0.75"
                      >{{ diff(p.scheduledMinutes - p.contractMinutes) }}</span
                    >
                  </td>
                  <td class="num">{{ money(p.costCents, d.currency) }}</td>
                </tr>
              }
            </tbody>
            <tfoot>
              <tr>
                <td><b>Team</b></td>
                <td></td>
                <td></td>
                <td>
                  <span class="small"
                    >{{ hours(d.scheduledMinutes) }} / {{ hours(d.contractMinutes) }}</span
                  >
                </td>
                <td class="num">{{ diff(d.scheduledMinutes - d.contractMinutes) }}</td>
                <td class="num">
                  <b>{{ money(d.costCents, d.currency) }}</b>
                </td>
              </tr>
            </tfoot>
          </table>
        </div>
      }
    </div>
  `,
})
export class HoursPage {
  private readonly api = inject(RosterApi);
  private readonly session = inject(Session);
  protected readonly monday = signal(weekStart(today(this.session.me()?.team.timeZone ?? 'UTC')));
  protected readonly data = signal<WeekHours | null>(null);
  protected readonly hours = hours;
  protected readonly money = money;
  protected readonly dayLabel = dayLabel;
  protected readonly initials = initials;
  protected readonly tone = tone;
  protected readonly positionLabel = positionLabel;
  protected readonly over = computed(
    () => (this.data()?.people ?? []).filter((p) => p.scheduledMinutes > p.contractMinutes).length,
  );
  protected readonly under = computed(
    () =>
      (this.data()?.people ?? []).filter((p) => p.scheduledMinutes < p.contractMinutes * 0.75)
        .length,
  );

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    this.data.set(await firstValueFrom(this.api.hours(this.session.me()!.team.id, this.monday())));
  }

  move(weeks: number): void {
    this.monday.set(
      weeks === 0
        ? weekStart(today(this.session.me()?.team.timeZone ?? 'UTC'))
        : addDays(this.monday(), 7 * weeks),
    );
    void this.load();
  }

  protected pct(a: number, b: number): number {
    return Math.min(100, b ? (100 * a) / b : 0);
  }

  protected diff(m: number): string {
    return m === 0 ? 'on contract' : `${m > 0 ? '+' : '−'}${hours(Math.abs(m))}`;
  }
}
