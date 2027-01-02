import { Component, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { RosterApi } from '../core/api';
import { POSITION_ORDER, dayLabel, positionLabel, today, tone } from '../core/fmt';
import { DayCoverage } from '../core/models';
import { Session } from '../core/session';
import { addDays, weekStart } from '../core/time';

@Component({
  selector: 'app-coverage',
  styles: `
    .heat {
      width: 100%;
      border-collapse: separate;
      border-spacing: 6px;
    }
    .heat th {
      font-size: 12.5px;
      color: var(--muted);
      font-weight: 600;
      text-align: center;
    }
    .heat th.pos {
      text-align: left;
      color: var(--ink);
      width: 170px;
    }
    .heat td {
      border-radius: 10px;
      text-align: center;
      padding: 12px 6px;
      font-weight: 700;
      font-size: 15px;
    }
    .heat td small {
      display: block;
      font-weight: 500;
      font-size: 11px;
      opacity: 0.85;
    }
    .full {
      background: #dcfce7;
      color: #166534;
    }
    .short1 {
      background: #fee2e2;
      color: #991b1b;
    }
    .short2 {
      background: #fca5a5;
      color: #7f1d1d;
    }
    .extra {
      background: #e0f2fe;
      color: #075985;
    }
    .none {
      background: #f1f5f9;
      color: #5b6779;
      font-weight: 500;
    }
    th.today {
      color: var(--brand);
    }
  `,
  template: `
    <div class="page">
      <div class="head">
        <div>
          <h1>Coverage</h1>
          <p>
            People booked against what the clinic needs, by role and day. Red days need more people;
            open shifts don't count until someone takes them.
          </p>
        </div>
        <div class="actions">
          <div class="seg">
            <button (click)="move(-1)">‹</button><button (click)="move(0)">{{ label() }}</button
            ><button (click)="move(1)">›</button>
          </div>
        </div>
      </div>
      <div class="cards">
        <div class="kpi" [class.alert]="shortDays()">
          <div class="label">Days short</div>
          <div class="value">{{ shortDays() }}</div>
          <div class="sub">of {{ openDays() }} working days</div>
        </div>
        <div class="kpi" [class.alert]="gap()">
          <div class="label">People missing</div>
          <div class="value">{{ gap() }}</div>
          <div class="sub">across all roles</div>
        </div>
        <div class="kpi">
          <div class="label">Open shifts</div>
          <div class="value">{{ open() }}</div>
          <div class="sub">waiting for someone</div>
        </div>
      </div>
      <div
        class="panel"
        style="overflow-x:auto"
        role="region"
        aria-label="Cover by role and day"
        tabindex="0"
      >
        <table class="heat">
          <thead>
            <tr>
              <th class="pos"><span class="sr">Role</span></th>
              @for (d of days(); track d.date) {
                <th [class.today]="d.date === todayDate()">{{ dayLabel(d.date) }}</th>
              }
            </tr>
          </thead>
          <tbody>
            @for (p of positions(); track p) {
              <tr>
                <th class="pos">
                  <span class="badge {{ tone(p) }}">{{ positionLabel(p) }}</span>
                </th>
                @for (d of days(); track d.date) {
                  @if (cell(d, p); as c) {
                    <td
                      [class]="cls(c.required, c.assigned)"
                      [title]="
                        c.assigned +
                        ' booked of ' +
                        c.required +
                        ' needed' +
                        (c.open ? ', ' + c.open + ' open' : '')
                      "
                    >
                      {{ c.assigned }}/{{ c.required
                      }}<small
                        >{{
                          c.gap ? c.gap + ' short' : c.assigned > c.required ? 'extra' : 'covered'
                        }}{{ c.open ? ' · ' + c.open + ' open' : '' }}</small
                      >
                    </td>
                  } @else {
                    <td class="none">closed</td>
                  }
                }
              </tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `,
})
export class CoveragePage {
  private readonly api = inject(RosterApi);
  private readonly session = inject(Session);
  protected readonly todayDate = computed(() => today(this.session.me()?.team.timeZone ?? 'UTC'));
  protected readonly monday = signal(weekStart(today(this.session.me()?.team.timeZone ?? 'UTC')));
  protected readonly days = signal<DayCoverage[]>([]);
  protected readonly dayLabel = dayLabel;
  protected readonly positionLabel = positionLabel;
  protected readonly tone = tone;
  protected readonly positions = computed(() => {
    const seen = new Set(this.days().flatMap((d) => d.positions.map((p) => p.position)));
    return [
      ...POSITION_ORDER.filter((p) => seen.has(p)),
      ...[...seen].filter((p) => !POSITION_ORDER.includes(p)),
    ];
  });
  protected readonly shortDays = computed(() => this.days().filter((d) => !d.covered).length);
  protected readonly openDays = computed(
    () => this.days().filter((d) => d.positions.some((p) => p.required > 0)).length,
  );
  protected readonly gap = computed(() =>
    this.days().reduce((n, d) => n + d.positions.reduce((m, p) => m + p.gap, 0), 0),
  );
  protected readonly open = computed(() =>
    this.days().reduce((n, d) => n + d.positions.reduce((m, p) => m + p.open, 0), 0),
  );

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    this.days.set(
      await firstValueFrom(this.api.coverage(this.session.me()!.team.id, this.monday())),
    );
  }

  move(weeks: number): void {
    this.monday.set(weeks === 0 ? weekStart(this.todayDate()) : addDays(this.monday(), 7 * weeks));
    void this.load();
  }

  protected label(): string {
    return `Week of ${dayLabel(this.monday(), { day: 'numeric', month: 'short' })}`;
  }

  protected cell(d: DayCoverage, position: string) {
    const c = d.positions.find((p) => p.position === position);
    return c && (c.required > 0 || c.assigned > 0) ? c : null;
  }

  protected cls(required: number, assigned: number): string {
    return assigned >= required
      ? assigned > required
        ? 'extra'
        : 'full'
      : required - assigned >= 2
        ? 'short2'
        : 'short1';
  }
}
