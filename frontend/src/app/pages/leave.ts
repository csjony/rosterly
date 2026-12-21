import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { RosterApi, problemOf } from '../core/api';
import { Balance, Leave, LeaveType } from '../core/models';

@Component({
  selector: 'app-leave',
  imports: [FormsModule],
  template: `
    <h1>My leave</h1>
    @if (balance(); as b) {
      <p class="stats">
        <span
          ><strong>{{ b.remaining }}</strong> days left in {{ b.year }}</span
        >
        <span>{{ b.taken }} taken</span>
        <span>{{ b.pending }} waiting for approval</span>
        <span>{{ b.allowance }} a year</span>
      </p>
    }

    <form class="card" (ngSubmit)="submit()">
      <h2>Ask for leave</h2>
      <label>From <input type="date" name="first" [(ngModel)]="first" required /></label>
      <label>To <input type="date" name="last" [(ngModel)]="last" required /></label>
      <label>
        Type
        <select name="type" [(ngModel)]="type">
          <option value="ANNUAL">Annual leave</option>
          <option value="SICK">Sick leave</option>
          <option value="UNPAID">Unpaid leave</option>
        </select>
      </label>
      <label>Reason <input name="reason" [(ngModel)]="reason" maxlength="500" /></label>
      <button class="primary" type="submit">Send request</button>
      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
    </form>

    <table class="list">
      <thead>
        <tr>
          <th>Dates</th>
          <th>Type</th>
          <th>Status</th>
          <th></th>
        </tr>
      </thead>
      <tbody>
        @for (l of requests(); track l.id) {
          <tr>
            <td>{{ l.firstDay }} to {{ l.lastDay }}</td>
            <td>{{ l.type.toLowerCase() }}</td>
            <td>
              {{ l.status.toLowerCase() }}
              @if (l.decisionNote) {
                <span class="muted">: {{ l.decisionNote }}</span>
              }
            </td>
            <td>
              @if (l.status === 'PENDING' || l.status === 'APPROVED') {
                <button (click)="cancel(l)">Cancel</button>
              }
            </td>
          </tr>
        } @empty {
          <tr>
            <td colspan="4" class="muted">No leave requested yet.</td>
          </tr>
        }
      </tbody>
    </table>
  `,
})
export class LeavePage {
  private readonly api = inject(RosterApi);
  protected readonly requests = signal<Leave[]>([]);
  protected readonly balance = signal<Balance | null>(null);
  protected readonly error = signal('');
  protected first = '';
  protected last = '';
  protected type: LeaveType = 'ANNUAL';
  protected reason = '';

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    const year = new Date().getFullYear();
    this.requests.set(await firstValueFrom(this.api.myLeave()));
    this.balance.set(await firstValueFrom(this.api.balance(year)));
  }

  async submit(): Promise<void> {
    this.error.set('');
    try {
      await firstValueFrom(
        this.api.requestLeave(this.first, this.last || this.first, this.type, this.reason),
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
      await this.load();
    } catch (err) {
      this.error.set(problemOf(err).detail ?? 'Could not cancel.');
    }
  }
}
