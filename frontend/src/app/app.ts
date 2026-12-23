import { Component, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter, firstValueFrom } from 'rxjs';
import { RosterApi } from './core/api';
import { AuthService } from './core/auth';
import { initials, positionLabel, tone } from './core/fmt';
import { Session } from './core/session';
import { Toast } from './core/toast';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    @if (auth.mode === 'dev') {
      <div class="banner">
        Public demo: Harbour Street Clinic and its people are made up. Sign in as anyone; the data
        resets when the server restarts.
        <a href="https://github.com/csjony/rosterly">Source on GitHub</a>
      </div>
    }
    @if (auth.signedIn() && session.me(); as me) {
      <div class="shell">
        <aside class="side">
          <div class="brand">
            <span class="logo">R</span>
            <div>
              <b>Rosterly</b><small>{{ me.team.name }}</small>
            </div>
          </div>
          <nav>
            <a routerLink="/today" routerLinkActive="active"
              ><i>◉</i>{{ session.isManager() ? 'Today' : 'My week' }}</a
            >
            <a routerLink="/week" routerLinkActive="active"><i>▦</i>Rota</a>
            <a routerLink="/coverage" routerLinkActive="active"><i>◧</i>Coverage</a>
            <a routerLink="/leave" routerLinkActive="active"><i>☼</i>My leave</a>
            @if (session.isManager()) {
              <a routerLink="/approvals" routerLinkActive="active"
                ><i>✓</i>Approvals
                @if (pending()) {
                  <span class="pill">{{ pending() }}</span>
                }
              </a>
              <a routerLink="/hours" routerLinkActive="active"><i>◷</i>Hours and cost</a>
            }
            <a routerLink="/activity" routerLinkActive="active"><i>☰</i>Activity</a>
          </nav>
          <div class="me">
            <span class="avatar {{ tone(me.position) }}">{{ initials(me.name) }}</span>
            <div>
              <b>{{ me.name }}</b><small>{{
                me.role === 'MANAGER' ? 'Practice manager' : positionLabel(me.position)
              }}</small>
            </div>
            <button class="sm" (click)="signOut()" title="Sign out">⏻</button>
          </div>
        </aside>
        <div class="main"><router-outlet /></div>
      </div>
    } @else {
      <router-outlet />
    }
    @if (toast.text()) {
      <div class="toast" role="status">{{ toast.text() }}</div>
    }
  `,
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly session = inject(Session);
  protected readonly toast = inject(Toast);
  private readonly api = inject(RosterApi);
  private readonly router = inject(Router);
  protected readonly pending = signal(0);
  protected readonly initials = initials;
  protected readonly tone = tone;
  protected readonly positionLabel = positionLabel;

  constructor() {
    if (this.auth.signedIn()) {
      void this.session.load().catch(() => undefined);
    }
    // Keep the approvals count fresh as the manager moves around.
    this.router.events
      .pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe(() => void this.refreshPending());
  }

  private async refreshPending(): Promise<void> {
    const me = this.session.me();
    if (me?.role === 'MANAGER') {
      const list = await firstValueFrom(this.api.pendingLeave(me.team.id)).catch(() => []);
      this.pending.set(list.length);
    }
  }

  signOut(): void {
    this.auth.signOut();
    this.session.clear();
    void this.router.navigate(['/sign-in']);
  }
}
