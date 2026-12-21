import { HttpClient } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth';
import { Session } from '../core/session';

interface DemoUser {
  email: string;
  name: string;
  role: string;
}

@Component({
  selector: 'app-sign-in',
  template: `
    <section class="card narrow">
      <h1>Sign in to Rosterly</h1>
      @if (auth.mode === 'entra') {
        <button class="primary" (click)="entra()">Sign in with Microsoft</button>
      } @else {
        <p class="muted">Local demo: pick a person to sign in as.</p>
        <ul class="users">
          @for (u of users(); track u.email) {
            <li>
              <button (click)="signIn(u.email)">{{ u.name }}</button>
              <span class="muted">{{ u.role === 'MANAGER' ? 'Manager' : 'Employee' }}</span>
            </li>
          } @empty {
            <li class="muted">Start the API with the dev profile to load demo users.</li>
          }
        </ul>
      }
      @if (error()) {
        <p class="error">{{ error() }}</p>
      }
    </section>
  `,
})
export class SignInPage implements OnInit {
  protected readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);
  private readonly router = inject(Router);
  protected readonly users = signal<DemoUser[]>([]);
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    if (this.auth.mode === 'dev') {
      this.users.set(await firstValueFrom(this.http.get<DemoUser[]>('/dev/users')).catch(() => []));
    }
  }

  async signIn(email: string): Promise<void> {
    try {
      await this.auth.signInAs(email);
      await this.session.load();
      await this.router.navigate(['/week']);
    } catch {
      this.error.set('Could not sign in. Is the API running?');
    }
  }

  entra(): void {
    void this.auth.signInWithEntra();
  }
}
