import { HttpClient, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import type { PublicClientApplication } from '@azure/msal-browser';
import { firstValueFrom, from, switchMap, tap } from 'rxjs';

/**
 * Runtime settings from /config.json, so one build runs locally and in Azure.
 * - dev: sign in as a demo user through the API's /dev/token (dev profile only)
 * - entra: Microsoft Entra ID through MSAL, with the API's scope
 */
export type AuthConfig =
  { auth: 'dev' } | { auth: 'entra'; clientId: string; tenantId: string; apiScope: string };

const TOKEN_KEY = 'rosterly.token';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private config: AuthConfig = { auth: 'dev' };
  private msal: PublicClientApplication | null = null;
  readonly signedIn = signal(false);

  async init(): Promise<void> {
    this.config = await firstValueFrom(this.http.get<AuthConfig>('/config.json'));
    if (this.config.auth === 'entra') {
      // Loaded only when Entra sign-in is configured, so the local build stays small.
      const { PublicClientApplication } = await import('@azure/msal-browser');
      this.msal = new PublicClientApplication({
        auth: {
          clientId: this.config.clientId,
          authority: `https://login.microsoftonline.com/${this.config.tenantId}`,
          redirectUri: window.location.origin,
        },
        cache: { cacheLocation: 'sessionStorage' },
      });
      await this.msal.initialize();
      const result = await this.msal.handleRedirectPromise();
      const account = result?.account ?? this.msal.getAllAccounts()[0];
      if (account) {
        this.msal.setActiveAccount(account);
      }
      this.signedIn.set(!!account);
    } else {
      this.signedIn.set(!!sessionStorage.getItem(TOKEN_KEY));
    }
  }

  get mode(): AuthConfig['auth'] {
    return this.config.auth;
  }

  async signInAs(email: string): Promise<void> {
    const res = await firstValueFrom(this.http.post<{ token: string }>('/dev/token', { email }));
    sessionStorage.setItem(TOKEN_KEY, res.token);
    this.signedIn.set(true);
  }

  async signInWithEntra(): Promise<void> {
    if (this.msal && this.config.auth === 'entra') {
      await this.msal.loginRedirect({ scopes: [this.config.apiScope] });
    }
  }

  async token(): Promise<string | null> {
    if (this.config.auth === 'entra') {
      const account = this.msal?.getActiveAccount();
      if (!this.msal || !account) {
        return null;
      }
      const result = await this.msal.acquireTokenSilent({
        scopes: [this.config.apiScope],
        account,
      });
      return result.accessToken;
    }
    return sessionStorage.getItem(TOKEN_KEY);
  }

  signOut(): void {
    sessionStorage.removeItem(TOKEN_KEY);
    this.signedIn.set(false);
    if (this.msal) {
      void this.msal.logoutRedirect();
    }
  }
}

/** Adds the bearer token to API calls and sends the user to sign in when it is refused. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith('/api/')) {
    return next(req);
  }
  const auth = inject(AuthService);
  const router = inject(Router);
  return from(auth.token()).pipe(
    switchMap((token) =>
      next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req),
    ),
    tap({
      error: (err: { status?: number }) => {
        if (err.status === 401) {
          auth.signOut();
          void router.navigate(['/sign-in']);
        }
      },
    }),
  );
};
