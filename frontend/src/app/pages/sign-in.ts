import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth';
import { POSITION_ORDER, initials, positionLabel, tone } from '../core/fmt';
import { Session } from '../core/session';

interface DemoUser {
  email: string;
  name: string;
  role: string;
  position?: string;
}

@Component({
  selector: 'app-sign-in',
  styles: `
    .wrap {
      min-height: calc(100vh - 32px);
      display: grid;
      place-items: center;
      padding: 32px 16px;
    }
    .box {
      width: 760px;
      max-width: 100%;
    }
    .hero {
      display: flex;
      gap: 14px;
      align-items: center;
      margin-bottom: 18px;
    }
    .hero .logo {
      width: 46px;
      height: 46px;
      font-size: 20px;
      border-radius: 12px;
    }
    .hero h1 {
      font-size: 24px;
    }
    .people {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
      gap: 10px;
    }
    .person {
      display: flex;
      gap: 10px;
      align-items: center;
      text-align: left;
      padding: 10px 12px;
      font-weight: 400;
      white-space: normal;
      min-width: 0;
    }
    .person:hover {
      border-color: var(--brand);
      background: #fbfefd;
    }
    .person b {
      display: block;
      font-weight: 600;
    }
    .group {
      margin: 16px 0 8px;
      font-size: 12px;
      font-weight: 700;
      text-transform: uppercase;
      letter-spacing: 0.06em;
      color: var(--muted);
    }
    .manager {
      border-color: #99d5cc;
      background: #f3fbf9;
    }
  `,
  template: `
    <div class="wrap">
      <div class="box">
        <div class="hero">
          <span class="logo">R</span>
          <div>
            <h1>Rosterly</h1>
            <p class="muted" style="margin:0">Shifts, leave and coverage for a small team</p>
          </div>
        </div>
        @if (auth.mode === 'entra') {
          <div class="panel">
            <button class="primary" (click)="entra()">Sign in with Microsoft</button>
          </div>
        } @else {
          <div class="panel">
            <h2 style="font-size:16px">Sign in as someone at Harbour Street Clinic</h2>
            <p class="muted" style="margin:4px 0 0">
              The manager plans the rota and approves leave. Everyone else sees their own week, asks
              for leave and takes open shifts.
            </p>
            @for (g of groups(); track g.title) {
              <div class="group">{{ g.title }}</div>
              <div class="people">
                @for (u of g.users; track u.email) {
                  <button
                    class="person"
                    [class.manager]="u.role === 'MANAGER'"
                    (click)="signIn(u.email)"
                    [disabled]="busy()"
                  >
                    <span class="avatar lg {{ tone(u.position) }}">{{ initials(u.name) }}</span>
                    <span
                      ><b>{{ u.name }}</b
                      ><span class="muted small">{{
                        u.role === 'MANAGER'
                          ? 'Practice manager · plans the rota'
                          : positionLabel(u.position)
                      }}</span></span
                    >
                  </button>
                }
              </div>
            } @empty {
              @if (loaded()) {
                <p class="muted">Start the API with the dev profile to load demo users.</p>
              } @else {
                <p class="muted">Loading the clinic's people…</p>
              }
            }
          </div>
        }
        @if (error()) {
          <p class="error">{{ error() }}</p>
        }
      </div>
    </div>
  `,
})
export class SignInPage implements OnInit {
  protected readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);
  private readonly router = inject(Router);
  protected readonly users = signal<DemoUser[]>([]);
  protected readonly loaded = signal(false);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly initials = initials;
  protected readonly tone = tone;
  protected readonly positionLabel = positionLabel;

  protected readonly groups = computed(() => {
    const all = this.users();
    const managers = all.filter((u) => u.role === 'MANAGER');
    const out = managers.length ? [{ title: 'Manager', users: managers }] : [];
    const staff = all.filter((u) => u.role !== 'MANAGER');
    const positions = [...new Set([...POSITION_ORDER, ...staff.map((u) => u.position ?? '')])];
    for (const p of positions) {
      const users = staff.filter((u) => (u.position ?? '') === p);
      if (users.length) {
        out.push({ title: positionLabel(p) || 'Team', users });
      }
    }
    return out;
  });

  async ngOnInit(): Promise<void> {
    if (this.auth.mode === 'dev') {
      // Right after the free server wakes up the list can come back empty for a moment, so try a few times.
      for (let attempt = 0; attempt < 6; attempt++) {
        const list = await firstValueFrom(this.http.get<DemoUser[]>('/dev/users')).catch(() => []);
        if (list.length) {
          this.users.set(list);
          break;
        }
        await new Promise((r) => setTimeout(r, 2000));
      }
      // The demo opens as the manager, so a visitor lands on the clinic's day at once; "View as" switches person.
      // After a sign-out, or with ?people in the address, the page lists everyone instead.
      const pick =
        new URLSearchParams(location.search).has('people') ||
        sessionStorage.getItem('rosterly.pick');
      const managerUser = this.users().find((u) => u.role === 'MANAGER');
      if (!pick && managerUser) {
        await this.signIn(managerUser.email);
        return;
      }
      this.loaded.set(true);
    }
  }

  async signIn(email: string): Promise<void> {
    this.busy.set(true);
    try {
      await this.auth.signInAs(email);
      await this.session.load();
      await this.router.navigate(['/today']);
    } catch {
      this.error.set('Could not sign in. Is the API running?');
    } finally {
      this.busy.set(false);
    }
  }

  entra(): void {
    void this.auth.signInWithEntra();
  }
}
