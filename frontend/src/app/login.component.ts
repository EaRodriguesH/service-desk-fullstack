import { Component, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from './auth.service';
import { canAccessStaffViews } from './models';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="container" style="max-width: 440px; margin-top: 3rem;">
      <div class="card">
        <h2 style="margin-top: 0;">{{ mode() === 'login' ? 'Sign in to Service Desk' : 'Create Customer Account' }}</h2>

        <form (ngSubmit)="submit()">
          @if (mode() === 'register') {
            <div style="margin-bottom: 0.75rem;">
              <label>Full Name</label>
              <input name="fullName" [(ngModel)]="fullName" required maxlength="120" />
            </div>
          }

          <div style="margin-bottom: 0.75rem;">
            <label>Email</label>
            <input type="email" name="email" [(ngModel)]="email" required />
          </div>

          <div style="margin-bottom: 1rem;">
            <label>Password</label>
            <input type="password" name="password" [(ngModel)]="password" required minlength="8" />
          </div>

          @if (error()) {
            <p class="error">{{ error() }}</p>
          }

          <button type="submit" [disabled]="loading()" style="width: 100%;">
            {{ loading() ? 'Please wait...' : (mode() === 'login' ? 'Sign in' : 'Register') }}
          </button>
        </form>

        <p class="muted" style="margin-top: 1rem; text-align: center;">
          @if (mode() === 'login') {
            New customer? <a href="javascript:void(0)" (click)="toggleMode()">Create account</a>
          } @else {
            Already registered? <a href="javascript:void(0)" (click)="toggleMode()">Sign in</a>
          }
        </p>
      </div>
    </div>
  `
})
export class LoginComponent {
  mode = signal<'login' | 'register'>('login');
  loading = signal(false);
  error = signal('');
  fullName = '';
  email = '';
  password = '';

  constructor(private readonly auth: AuthService, private readonly router: Router) {}

  toggleMode(): void {
    this.error.set('');
    this.mode.set(this.mode() === 'login' ? 'register' : 'login');
  }

  submit(): void {
    this.error.set('');
    this.loading.set(true);
    const req$ = this.mode() === 'login'
      ? this.auth.login(this.email, this.password)
      : this.auth.register(this.fullName, this.email, this.password);

    req$.subscribe({
      next: res => {
        this.loading.set(false);
        this.router.navigate([canAccessStaffViews(res.user.role) ? '/dashboard' : '/tickets']);
      },
      error: err => {
        this.loading.set(false);
        this.error.set(err?.error?.detail || 'Authentication failed');
      }
    });
  }
}
