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
              ><i
                ><svg
                  viewBox="0 0 24 24"
                  width="18"
                  height="18"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="2"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  aria-hidden="true"
                >
                  <path d="M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8" />
                  <path
                    d="M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"
                  /></svg></i
              >{{ session.isManager() ? 'Today' : 'My week' }}</a
            >
            <a routerLink="/week" routerLinkActive="active"
              ><i
                ><svg
                  viewBox="0 0 24 24"
                  width="18"
                  height="18"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="2"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  aria-hidden="true"
                >
                  <path d="M8 2v3" />
                  <path d="M16 2v3" />
                  <rect x="3" y="3" width="18" height="18" rx="2" />
                  <path d="M3 9h18" />
                  <path d="M8 13h.01" />
                  <path d="M12 13h.01" />
                  <path d="M16 13h.01" />
                  <path d="M8 17h.01" />
                  <path d="M12 17h.01" />
                  <path d="M16 17h.01" /></svg></i
              >Rota</a
            >
            <a routerLink="/coverage" routerLinkActive="active"
              ><i
                ><svg
                  viewBox="0 0 24 24"
                  width="18"
                  height="18"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="2"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  aria-hidden="true"
                >
                  <path d="M3 3v16a2 2 0 0 0 2 2h16" />
                  <path d="M18 17V9" />
                  <path d="M13 17V5" />
                  <path d="M8 17v-3" /></svg></i
              >Coverage</a
            >
            <a routerLink="/leave" routerLinkActive="active"
              ><i
                ><svg
                  viewBox="0 0 24 24"
                  width="18"
                  height="18"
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
                  <path d="m19.07 4.93-1.41 1.41" /></svg></i
              >My leave</a
            >
            @if (session.isManager()) {
              <a routerLink="/approvals" routerLinkActive="active"
                ><i
                  ><svg
                    viewBox="0 0 24 24"
                    width="18"
                    height="18"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M18 6 7 17l-5-5" />
                    <path d="m22 10-7.5 7.5L13 16" /></svg></i
                >Approvals
                @if (pending()) {
                  <span class="pill">{{ pending() }}</span>
                }
              </a>
              <a routerLink="/hours" routerLinkActive="active"
                ><i
                  ><svg
                    viewBox="0 0 24 24"
                    width="18"
                    height="18"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                    aria-hidden="true"
                  >
                    <circle cx="12" cy="12" r="10" />
                    <path d="M12 6v6l4 2" /></svg></i
                >Hours and cost</a
              >
            }
            <a routerLink="/activity" routerLinkActive="active"
              ><i
                ><svg
                  viewBox="0 0 24 24"
                  width="18"
                  height="18"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="2"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  aria-hidden="true"
                >
                  <path d="M3 5h.01" />
                  <path d="M3 12h.01" />
                  <path d="M3 19h.01" />
                  <path d="M8 5h13" />
                  <path d="M8 12h13" />
                  <path d="M8 19h13" /></svg></i
              >Activity</a
            >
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
