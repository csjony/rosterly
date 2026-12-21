import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { RosterApi } from '../core/api';
import { DayCoverage } from '../core/models';
import { Session } from '../core/session';
import { addDays, weekStart } from '../core/time';

@Component({
  selector: 'app-coverage',
  template: `
    <header class="toolbar">
      <button (click)="move(-1)" aria-label="Previous week">&larr;</button>
      <h1>Coverage, week of {{ monday() }}</h1>
      <button (click)="move(1)" aria-label="Next week">&rarr;</button>
    </header>
    <table class="list">
      <thead>
        <tr>
          <th>Day</th>
          <th>Position</th>
          <th>Needed</th>
          <th>Booked</th>
          <th>Open shifts</th>
          <th>Short</th>
        </tr>
      </thead>
      <tbody>
        @for (day of days(); track day.date) {
          @for (p of day.positions; track p.position; let first = $first) {
            <tr [class.short]="p.gap > 0">
              <td>{{ first ? day.date : '' }}</td>
              <td>{{ p.position }}</td>
              <td class="num">{{ p.required }}</td>
              <td class="num">{{ p.assigned }}</td>
              <td class="num">{{ p.open }}</td>
              <td class="num">{{ p.gap || '' }}</td>
            </tr>
          } @empty {
            <tr>
              <td>{{ day.date }}</td>
              <td colspan="5" class="muted">Nothing needed</td>
            </tr>
          }
        }
      </tbody>
    </table>
  `,
})
export class CoveragePage {
  private readonly api = inject(RosterApi);
  private readonly session = inject(Session);
  protected readonly monday = signal(weekStart(new Date().toISOString().slice(0, 10)));
  protected readonly days = signal<DayCoverage[]>([]);

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    const me = this.session.me() ?? (await this.session.load());
    this.days.set(await firstValueFrom(this.api.coverage(me.team.id, this.monday())));
  }

  move(weeks: number): void {
    this.monday.set(addDays(this.monday(), 7 * weeks));
    void this.load();
  }
}
