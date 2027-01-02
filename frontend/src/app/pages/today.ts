import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { RosterApi, problemOf } from '../core/api';
import {
  LEAVE_TYPE,
  ago,
  dayLabel,
  hours,
  initials,
  money,
  positionLabel,
  rangeLabel,
  tone,
} from '../core/fmt';
import { Dashboard, MyOverview, Shift } from '../core/models';
import { Session } from '../core/session';
import { localDate, localTime } from '../core/time';
import { Toast } from '../core/toast';

@Component({
  selector: 'app-today',
  imports: [RouterLink],
  styles: `
    .shift-line {
      display: grid;
      grid-template-columns: 92px 1fr auto;
      gap: 10px;
      align-items: center;
      padding: 8px 0;
      border-bottom: 1px solid var(--line-soft);
    }
    .shift-line:last-child {
      border-bottom: 0;
    }
    .time {
      font-variant-numeric: tabular-nums;
      font-weight: 600;
    }
    .chip {
      font-size: 11.5px;
      font-weight: 600;
      padding: 2px 8px;
      border-radius: 999px;
    }
    .hrow {
      display: grid;
      grid-template-columns: 170px 1fr 92px;
      gap: 10px;
      align-items: center;
      padding: 5px 0;
      font-size: 13px;
    }
    .next {
      display: flex;
      gap: 14px;
      align-items: center;
    }
    .big-day {
      width: 64px;
      text-align: center;
      border-radius: 12px;
      padding: 8px 0;
    }
    .big-day b {
      display: block;
      font-size: 24px;
      line-height: 1.1;
    }
  `,
  template: `
    <div class="page">
      @if (error()) {
        <div class="note bad">{{ error() }}</div>
      }
      @if (session.isManager()) {
        @if (dash(); as d) {
          <div class="head">
            <div>
              <h1>Today</h1>
              <p>
                {{ dayLabel(d.date, { weekday: 'long', day: 'numeric', month: 'long' }) }} at
                {{ me()?.team?.name }}
              </p>
            </div>
            <div class="actions">
              <a routerLink="/week"><button class="primary">Open the rota</button></a>
            </div>
          </div>
          <div class="cards">
            <div class="kpi">
              <div class="label">On shift now</div>
              <div class="value">{{ d.onNow.length }}</div>
              <div class="sub">{{ d.today.length }} shifts today</div>
            </div>
            <div class="kpi" [class.alert]="d.openShifts.length">
              <div class="label">Open shifts, next 14 days</div>
              <div class="value">{{ d.openShifts.length }}</div>
              <div class="sub">{{ openToday() }} today</div>
            </div>
            <div class="kpi" [class.alert]="d.shortDays.length">
              <div class="label">Days short-staffed</div>
              <div class="value">{{ d.shortDays.length }}</div>
              <div class="sub">this week and next</div>
            </div>
            <div class="kpi">
              <div class="label">Leave to decide</div>
              <div class="value">{{ d.pendingLeave }}</div>
              <div class="sub">{{ d.onLeave.length }} off in the next 2 weeks</div>
            </div>
            <div class="kpi">
              <div class="label">Hours this week</div>
              <div class="value">{{ hours(d.hours.scheduledMinutes) }}</div>
              <div class="sub">of {{ hours(d.hours.contractMinutes) }} contracted</div>
            </div>
            <div class="kpi">
              <div class="label">Pay this week</div>
              <div class="value">{{ money(d.hours.costCents, d.hours.currency) }}</div>
              <div class="sub">rostered hours × rates</div>
            </div>
          </div>
          <div class="grid2">
            <div class="panel">
              <h2>
                Today's shifts <small>{{ d.onNow.length }} on now</small>
              </h2>
              @for (s of d.today; track s.id) {
                <div class="shift-line">
                  <span class="time">{{ t(s.startsAt) }}–{{ t(s.endsAt) }}</span>
                  @if (s.employeeId) {
                    <span class="who"
                      ><span class="avatar {{ tone(s.position) }}">{{
                        initials(s.employeeName)
                      }}</span
                      ><span
                        ><b>{{ s.employeeName }}</b
                        ><span>{{ positionLabel(s.position) }}</span></span
                      ></span
                    >
                  } @else {
                    <span class="who"
                      ><span class="avatar" style="background:var(--bad-soft);color:var(--bad)"
                        >!</span
                      ><span
                        ><b style="color:var(--bad)">{{ isPast(s) ? 'Nobody' : 'Nobody yet' }}</b
                        ><span
                          >{{ positionLabel(s.position)
                          }}{{ isPast(s) ? '' : ' · needs cover' }}</span
                        ></span
                      ></span
                    >
                  }
                  @if (!s.employeeId) {
                    <span class="badge bad">{{ isPast(s) ? 'Went uncovered' : 'Uncovered' }}</span>
                  } @else if (isNow(s)) {
                    <span class="badge ok">On now</span>
                  } @else if (isPast(s)) {
                    <span class="badge">Done</span>
                  } @else {
                    <span class="badge">Later</span>
                  }
                </div>
              } @empty {
                <div class="empty">No shifts today.</div>
              }
            </div>
            <div class="panel">
              <h2>
                Needs attention <small>{{ attention().length }}</small>
              </h2>
              <div class="list">
                @for (a of attention().slice(0, 7); track a.title) {
                  <a class="item" [routerLink]="a.link" style="color:inherit"
                    ><span class="icon {{ a.tone }}">
                      @switch (a.icon) {
                        @case ('alert') {
                          <svg
                            viewBox="0 0 24 24"
                            width="16"
                            height="16"
                            fill="none"
                            stroke="currentColor"
                            stroke-width="2"
                            stroke-linecap="round"
                            stroke-linejoin="round"
                            aria-hidden="true"
                          >
                            <circle cx="12" cy="12" r="10" />
                            <line x1="12" x2="12" y1="8" y2="12" />
                            <line x1="12" x2="12.01" y1="16" y2="16" />
                          </svg>
                        }
                        @case ('more') {
                          <svg
                            viewBox="0 0 24 24"
                            width="16"
                            height="16"
                            fill="none"
                            stroke="currentColor"
                            stroke-width="2"
                            stroke-linecap="round"
                            stroke-linejoin="round"
                            aria-hidden="true"
                          >
                            <circle cx="12" cy="12" r="1" />
                            <circle cx="19" cy="12" r="1" />
                            <circle cx="5" cy="12" r="1" />
                          </svg>
                        }
                        @case ('leave') {
                          <svg
                            viewBox="0 0 24 24"
                            width="16"
                            height="16"
                            fill="none"
                            stroke="currentColor"
                            stroke-width="2"
                            stroke-linecap="round"
                            stroke-linejoin="round"
                            aria-hidden="true"
                          >
                            <circle cx="12" cy="12" r="4" />
                            <path d="M12 2v2" />
                            <path d="M12 20v2" />
                            <path d="m4.93 4.93 1.41 1.41" />
                            <path d="m17.66 17.66 1.41 1.41" />
                            <path d="M2 12h2" />
                            <path d="M20 12h2" />
                            <path d="m6.34 17.66-1.41 1.41" />
                            <path d="m19.07 4.93-1.41 1.41" />
                          </svg>
                        }
                        @default {
                          <svg
                            viewBox="0 0 24 24"
                            width="16"
                            height="16"
                            fill="none"
                            stroke="currentColor"
                            stroke-width="2"
                            stroke-linecap="round"
                            stroke-linejoin="round"
                            aria-hidden="true"
                          >
                            <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
                            <path d="M16 3.128a4 4 0 0 1 0 7.744" />
                            <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
                            <circle cx="9" cy="7" r="4" />
                          </svg>
                        }
                      }
                    </span>
                    <div>
                      <b>{{ a.title }}</b>
                      <div class="meta">{{ a.meta }}</div>
                    </div>
                    <span class="muted">›</span></a
                  >
                } @empty {
                  <div class="empty">Nothing needs you today.</div>
                }
              </div>
              @if (attention().length > 7) {
                <p class="muted small" style="margin:10px 0 0">
                  {{ attention().length - 7 }} more: short-staffed days are under
                  <a routerLink="/coverage">Coverage</a>, open shifts on the
                  <a routerLink="/week">rota</a>
                </p>
              }
            </div>
          </div>
          <div class="grid2e">
            <div class="panel">
              <h2>
                Hours against contracts
                <small
                  >this week ·
                  <a routerLink="/hours" style="text-decoration:underline">details</a></small
                >
              </h2>
              @for (p of d.hours.people; track p.id) {
                <div class="hrow">
                  <span class="who"
                    ><span
                      class="avatar {{ tone(p.position) }}"
                      style="width:24px;height:24px;font-size:10px"
                      >{{ initials(p.name) }}</span
                    ><span>{{ p.name }}</span></span
                  >
                  <div class="meter">
                    <i
                      [class.over]="p.scheduledMinutes > p.contractMinutes"
                      [class.under]="p.scheduledMinutes < p.contractMinutes * 0.75"
                      [style.width.%]="pct(p.scheduledMinutes, p.contractMinutes)"
                    ></i>
                  </div>
                  <span class="num small"
                    >{{ hours(p.scheduledMinutes) }} / {{ hours(p.contractMinutes) }}</span
                  >
                </div>
              }
            </div>
            <div class="panel">
              <h2>
                Latest changes <small><a routerLink="/activity">all activity</a></small>
              </h2>
              <div class="list feed">
                @for (a of d.activity.slice(0, 8); track a.id) {
                  <div class="item">
                    <span class="dot {{ dot(a.type) }}"></span><span>{{ a.summary }}</span
                    ><span class="muted small">{{ ago(a.occurredAt) }}</span>
                  </div>
                }
              </div>
            </div>
          </div>
        }
      } @else if (mine(); as m) {
        <div class="head">
          <div>
            <h1>Hello, {{ firstName() }}</h1>
            <p>{{ positionLabel(me()?.position) }} at {{ me()?.team?.name }}</p>
          </div>
          <div class="actions">
            <a routerLink="/leave"><button>Ask for leave</button></a>
          </div>
        </div>
        <div class="cards">
          <div class="kpi">
            <div class="label">Hours this week</div>
            <div class="value">{{ hours(m.weekMinutes) }}</div>
            <div class="sub">of {{ hours(m.contractMinutes) }} in your contract</div>
          </div>
          <div class="kpi">
            <div class="label">Shifts in the next 14 days</div>
            <div class="value">{{ m.myShifts.length }}</div>
            <div class="sub">
              {{ m.myShifts.length ? 'next on ' + dayLabel(day(m.myShifts[0])) : 'none booked' }}
            </div>
          </div>
          <div class="kpi" [class.good]="m.openForMe.length">
            <div class="label">Open shifts you could take</div>
            <div class="value">{{ m.openForMe.length }}</div>
            <div class="sub">{{ positionLabel(me()?.position) }} shifts</div>
          </div>
          <div class="kpi">
            <div class="label">Leave left this year</div>
            <div class="value">{{ m.balance.remaining }} days</div>
            <div class="sub">{{ m.balance.taken }} taken · {{ m.balance.pending }} waiting</div>
          </div>
        </div>
        <div class="grid2">
          <div class="panel">
            <h2>Your next shifts</h2>
            @for (s of m.myShifts; track s.id) {
              <div class="next" style="padding:6px 0">
                <div class="big-day {{ tone(s.position) }}">
                  <span class="small">{{ dayLabel(day(s), { weekday: 'short' }) }}</span><b>{{
                    dayLabel(day(s), { day: 'numeric' })
                  }}</b>
                </div>
                <div>
                  <b>{{ t(s.startsAt) }}–{{ t(s.endsAt) }}</b>
                  <span class="muted">&nbsp;· {{ len(s) }}</span>
                  <div class="muted small">
                    {{ positionLabel(s.position) }}{{ s.note ? ' · ' + s.note : '' }}
                  </div>
                </div>
              </div>
            } @empty {
              <div class="empty">No shifts booked in the next two weeks.</div>
            }
          </div>
          <div>
            <div class="panel">
              <h2>Open shifts you could take</h2>
              @for (s of m.openForMe; track s.id) {
                <div class="item" style="grid-template-columns:1fr auto">
                  <div>
                    <b>{{ dayLabel(day(s)) }}, {{ t(s.startsAt) }}–{{ t(s.endsAt) }}</b>
                    <div class="meta">{{ positionLabel(s.position) }} · {{ len(s) }}</div>
                  </div>
                  <button class="primary sm" (click)="claim(s)" [disabled]="busy()">Take it</button>
                </div>
              } @empty {
                <div class="empty">
                  No open {{ positionLabel(me()?.position)?.toLowerCase() }} shifts right now.
                </div>
              }
            </div>
            <div class="panel">
              <h2>Your leave</h2>
              @for (l of m.upcomingLeave; track l.id) {
                <div class="item" style="grid-template-columns:1fr auto">
                  <div>
                    <b>{{ rangeLabel(l.firstDay, l.lastDay) }}</b>
                    <div class="meta">
                      {{ LEAVE_TYPE[l.type] }}{{ l.reason ? ' · ' + l.reason : '' }}
                    </div>
                  </div>
                  <span class="badge {{ l.status === 'APPROVED' ? 'ok' : 'warn' }}">{{
                    l.status === 'APPROVED' ? 'Approved' : 'Waiting'
                  }}</span>
                </div>
              } @empty {
                <div class="empty">No leave coming up.</div>
              }
            </div>
          </div>
        </div>
        <div class="panel">
          <h2>Working today</h2>
          <div style="display:flex;gap:10px;flex-wrap:wrap">
            @for (s of m.teamToday; track s.id) {
              <span
                class="who"
                style="border:1px solid var(--line);border-radius:999px;padding:4px 12px 4px 4px"
                ><span class="avatar {{ tone(s.position) }}">{{ initials(s.employeeName) }}</span
                ><span
                  ><b>{{ s.employeeName }}</b
                  ><span>{{ t(s.startsAt) }}–{{ t(s.endsAt) }}</span></span
                ></span
              >
            } @empty {
              <span class="muted">Nobody is working today.</span>
            }
          </div>
        </div>
      }
    </div>
  `,
})
export class TodayPage {
  private readonly api = inject(RosterApi);
  private readonly toast = inject(Toast);
  protected readonly session = inject(Session);
  protected readonly me = this.session.me;
  protected readonly dash = signal<Dashboard | null>(null);
  protected readonly mine = signal<MyOverview | null>(null);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly hours = hours;
  protected readonly money = money;
  protected readonly dayLabel = dayLabel;
  protected readonly rangeLabel = rangeLabel;
  protected readonly initials = initials;
  protected readonly tone = tone;
  protected readonly positionLabel = positionLabel;
  protected readonly ago = ago;
  protected readonly LEAVE_TYPE = LEAVE_TYPE;

  private readonly zone = computed(() => this.me()?.team.timeZone ?? 'UTC');
  protected readonly firstName = computed(() => {
    const name = this.me()?.name ?? '';
    return name.startsWith('Dr ') ? `Dr ${name.split(' ').at(-1)}` : name.split(' ')[0];
  });
  protected readonly openToday = computed(
    () => (this.dash()?.openShifts ?? []).filter((s) => this.day(s) === this.dash()?.date).length,
  );
  protected readonly attention = computed(() => {
    const d = this.dash();
    if (!d) return [];
    const out: { icon: string; tone: string; title: string; meta: string; link: string }[] = [];
    for (const s of d.openShifts.slice(0, 5)) {
      out.push({
        icon: 'alert',
        tone: this.day(s) === d.date ? 'bad' : 'warn',
        title: `${positionLabel(s.position)} shift ${this.day(s) === d.date ? 'today' : 'on ' + dayLabel(this.day(s))} has nobody`,
        meta: `${this.t(s.startsAt)}–${this.t(s.endsAt)} · open to anyone in the role`,
        link: '/week',
      });
    }
    if (d.openShifts.length > 5) {
      out.push({
        icon: 'more',
        tone: 'warn',
        title: `${d.openShifts.length - 5} more open shift${d.openShifts.length - 5 === 1 ? '' : 's'}`,
        meta: 'See them on the rota',
        link: '/week',
      });
    }
    if (d.pendingLeave) {
      out.push({
        icon: 'leave',
        tone: 'brand',
        title: `${d.pendingLeave} leave request${d.pendingLeave === 1 ? '' : 's'} to decide`,
        meta: 'With the shifts each one would leave empty',
        link: '/approvals',
      });
    }
    for (const c of d.shortDays.slice(0, 3)) {
      const short = c.positions
        .filter((p) => p.gap > 0)
        .map((p) => `${p.gap} ${positionLabel(p.position).toLowerCase()}`)
        .join(', ');
      out.push({
        icon: 'short',
        tone: 'warn',
        title: `${dayLabel(c.date)} is short-staffed`,
        meta: `Short by ${short}`,
        link: '/coverage',
      });
    }
    for (const l of d.onLeave.filter((x) => x.firstDay <= d.date && d.date <= x.lastDay)) {
      out.push({
        icon: 'leave',
        tone: '',
        title: `${l.employeeName} is off today`,
        meta: `${LEAVE_TYPE[l.type]}${l.reason ? ' · ' + l.reason : ''}`,
        link: '/week',
      });
    }
    return out;
  });

  constructor() {
    void this.load();
  }

  private async load(): Promise<void> {
    try {
      const me = this.me();
      if (me?.role === 'MANAGER') {
        this.dash.set(await firstValueFrom(this.api.dashboard(me.team.id)));
      } else {
        this.mine.set(await firstValueFrom(this.api.myOverview()));
      }
    } catch (e) {
      this.error.set(problemOf(e).detail ?? 'Could not load.');
    }
  }

  protected async claim(s: Shift): Promise<void> {
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.claim(s.id));
      this.toast.show(`The ${dayLabel(this.day(s))} shift is yours`);
      await this.load();
    } catch (e) {
      const p = problemOf(e);
      this.toast.show(p.violations?.[0]?.message ?? p.detail ?? 'Could not take the shift');
    } finally {
      this.busy.set(false);
    }
  }

  protected t(instant: string): string {
    return localTime(instant, this.zone());
  }

  protected day(s: Shift): string {
    return localDate(s.startsAt, this.zone());
  }

  protected len(s: Shift): string {
    return hours((Date.parse(s.endsAt) - Date.parse(s.startsAt)) / 60000);
  }

  protected isNow(s: Shift): boolean {
    const now = Date.now();
    return Date.parse(s.startsAt) <= now && now < Date.parse(s.endsAt);
  }

  protected isPast(s: Shift): boolean {
    return Date.parse(s.endsAt) <= Date.now();
  }

  protected pct(a: number, b: number): number {
    return Math.min(100, b ? (100 * a) / b : 0);
  }

  protected dot(type: string): string {
    return type.includes('approved') || type.includes('claimed')
      ? 'ok'
      : type.includes('rejected') || type.includes('deleted')
        ? 'bad'
        : type.includes('requested')
          ? 'warn'
          : 'brand';
  }
}
