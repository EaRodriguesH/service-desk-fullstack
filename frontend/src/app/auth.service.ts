import { Injectable, inject, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Router } from '@angular/router';
import { catchError, tap } from 'rxjs/operators';
import { throwError } from 'rxjs';
import { AuthResponse, UserSummary } from './models';

const TOKEN_KEY = 'sd_jwt_token';
const USER_KEY = 'sd_current_user';

export function readStoredToken(): string | null {
  try {
    return typeof localStorage !== 'undefined' ? localStorage.getItem(TOKEN_KEY) : null;
  } catch {
    return null;
  }
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const token = readStoredToken();
  const auth = inject(AuthService);
  const router = inject(Router);
  const outReq = (token && req.url.startsWith('/api'))
    ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : req;

  return next(outReq).pipe(
    catchError((err: unknown) => {
      if (err instanceof HttpErrorResponse && err.status === 401 && !req.url.includes('/api/auth/login')) {
        auth.logout();
        router.navigate(['/login']);
      }
      return throwError(() => err);
    })
  );
};

@Injectable({ providedIn: 'root' })
export class AuthService {
  readonly currentUser = signal<UserSummary | null>(this.loadStoredUser());

  constructor(private readonly http: HttpClient) {}

  login(email: string, password: string) {
    return this.http.post<AuthResponse>('/api/auth/login', { email, password }).pipe(
      tap(res => this.persistSession(res))
    );
  }

  register(fullName: string, email: string, password: string) {
    return this.http.post<AuthResponse>('/api/auth/register', { fullName, email, password }).pipe(
      tap(res => this.persistSession(res))
    );
  }

  logout(): void {
    try {
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(USER_KEY);
    } catch {
      // ignore storage unavailable
    }
    this.currentUser.set(null);
  }

  isAuthenticated(): boolean {
    return this.currentUser() !== null && readStoredToken() !== null;
  }

  private persistSession(res: AuthResponse): void {
    try {
      localStorage.setItem(TOKEN_KEY, res.token);
      localStorage.setItem(USER_KEY, JSON.stringify(res.user));
    } catch {
      // ignore storage unavailable
    }
    this.currentUser.set(res.user);
  }

  private loadStoredUser(): UserSummary | null {
    try {
      if (typeof localStorage === 'undefined') {
        return null;
      }
      const raw = localStorage.getItem(USER_KEY);
      return raw ? (JSON.parse(raw) as UserSummary) : null;
    } catch {
      return null;
    }
  }
}
