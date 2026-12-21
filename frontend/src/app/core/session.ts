import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { RosterApi } from './api';
import { Me } from './models';

/** The signed-in employee, loaded once after sign-in. */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly api = inject(RosterApi);
  readonly me = signal<Me | null>(null);
  readonly isManager = computed(() => this.me()?.role === 'MANAGER');

  async load(): Promise<Me> {
    const me = await firstValueFrom(this.api.me());
    this.me.set(me);
    return me;
  }

  clear(): void {
    this.me.set(null);
  }
}
