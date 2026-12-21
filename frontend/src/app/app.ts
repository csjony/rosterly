import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth';
import { Session } from './core/session';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <nav class="top">
      <strong class="brand">Rosterly</strong>
      @if (auth.signedIn()) {
        <a routerLink="/week" routerLinkActive="active">Week</a>
        <a routerLink="/leave" routerLinkActive="active">My leave</a>
        <a routerLink="/coverage" routerLinkActive="active">Coverage</a>
        @if (session.isManager()) {
          <a routerLink="/approvals" routerLinkActive="active">Approvals</a>
        }
        <span class="spacer"></span>
        <span class="muted">{{ session.me()?.name }}</span>
        <button (click)="signOut()">Sign out</button>
      }
    </nav>
    <main><router-outlet /></main>
  `,
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly session = inject(Session);
  private readonly router = inject(Router);

  constructor() {
    if (this.auth.signedIn()) {
      void this.session.load().catch(() => undefined);
    }
  }

  signOut(): void {
    this.auth.signOut();
    this.session.clear();
    void this.router.navigate(['/sign-in']);
  }
}
