import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { RosterApi, problemOf } from '../core/api';
import { Leave, Violation } from '../core/models';
import { Session } from '../core/session';

@Component({
  selector: 'app-approvals',
  imports: [FormsModule],
  template: `
    <h1>Leave to approve</h1>
    @for (l of pending(); track l.id) {
      <article class="card">
        <h2>{{ l.employeeName }}: {{ l.firstDay }} to {{ l.lastDay }}</h2>
        <p>
          {{ l.type.toLowerCase() }} leave
          @if (l.reason) {
            : {{ l.reason }}
          }
        </p>
        <label>Note <input [(ngModel)]="notes[l.id]" [name]="'note' + l.id" /></label>
        @if (conflicts()[l.id]; as list) {
          <p class="error">These shifts would be left without anyone:</p>
          <ul class="violations">
            @for (c of list; track c.message) {
              <li>{{ c.message }}</li>
            }
          </ul>
          <button class="primary" (click)="approve(l, true)">Approve and open those shifts</button>
        } @else {
          <button class="primary" (click)="approve(l, false)">Approve</button>
        }
        <button (click)="reject(l)">Reject</button>
      </article>
    } @empty {
      <p class="muted">Nothing waiting.</p>
    }
    @if (error()) {
      <p class="error">{{ error() }}</p>
    }
  `,
})
export class ApprovalsPage {
  private readonly api = inject(RosterApi);
  private readonly session = inject(Session);
  protected readonly pending = signal<Leave[]>([]);
  protected readonly conflicts = signal<Record<number, Violation[]>>({});
  protected readonly error = signal('');
  protected notes: Record<number, string> = {};

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    const me = this.session.me() ?? (await this.session.load());
    this.pending.set(await firstValueFrom(this.api.pendingLeave(me.team.id)));
  }

  async approve(l: Leave, unassign: boolean): Promise<void> {
    this.error.set('');
    try {
      await firstValueFrom(this.api.approveLeave(l.id, this.notes[l.id] ?? '', unassign));
      await this.load();
    } catch (err) {
      const p = problemOf(err);
      if (p.status === 409 && p.violations?.length) {
        this.conflicts.set({ ...this.conflicts(), [l.id]: p.violations });
      } else {
        this.error.set(p.detail ?? 'Could not approve.');
      }
    }
  }

  async reject(l: Leave): Promise<void> {
    const note = (this.notes[l.id] ?? '').trim();
    if (!note) {
      this.error.set('Add a note saying why before rejecting.');
      return;
    }
    await firstValueFrom(this.api.rejectLeave(l.id, note));
    await this.load();
  }
}
