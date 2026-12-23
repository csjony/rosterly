import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { RosterApi } from '../core/api';
import { ago, initials } from '../core/fmt';
import { Activity } from '../core/models';
import { Session } from '../core/session';

const KIND: Record<string, [string, string]> = {
  shift_created: ['Added', 'brand'],
  shift_changed: ['Changed', 'brand'],
  shift_deleted: ['Removed', 'bad'],
  shift_claimed: ['Took a shift', 'ok'],
  week_copied: ['Copied a week', 'brand'],
  leave_requested: ['Asked for leave', 'warn'],
  leave_approved: ['Approved', 'ok'],
  leave_rejected: ['Turned down', 'bad'],
  leave_cancelled: ['Cancelled', ''],
};

@Component({
  selector: 'app-activity',
  template: `
    <div class="page">
      <div class="head">
        <div>
          <h1>Activity</h1>
          <p>Every change to the rota and to leave, newest first.</p>
        </div>
      </div>
      <div class="panel">
        <div class="list">
          @for (a of items(); track a.id) {
            <div class="item">
              <span class="avatar" style="background:#eef2f4;color:#334155">{{
                initials(a.actorName)
              }}</span>
              <div>
                <span>{{ a.summary }}</span>
                <div class="meta">
                  <span class="badge {{ kind(a.type)[1] }}">{{ kind(a.type)[0] }}</span>
                </div>
              </div>
              <span class="muted small" [title]="a.occurredAt">{{ ago(a.occurredAt) }}</span>
            </div>
          } @empty {
            <div class="empty">Nothing has changed yet.</div>
          }
        </div>
      </div>
    </div>
  `,
})
export class ActivityPage {
  private readonly api = inject(RosterApi);
  private readonly session = inject(Session);
  protected readonly items = signal<Activity[]>([]);
  protected readonly ago = ago;
  protected readonly initials = initials;

  constructor() {
    void firstValueFrom(this.api.activity(this.session.me()!.team.id, 100)).then((a) =>
      this.items.set(a),
    );
  }

  protected kind(type: string): [string, string] {
    return KIND[type] ?? [type, ''];
  }
}
