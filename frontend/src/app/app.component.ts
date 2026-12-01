import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './auth.service';
import { canAccessStaffViews } from './models';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="topbar">
      <div style="display:flex; align-items:center; gap:1.5rem;">
        <strong>Service Desk</strong>
        @if (auth.currentUser(); as u) {
          <nav>
            @if (isStaff(u.role)) {
              <a routerLink="/dashboard" routerLinkActive="active">Dashboard</a>
            }
            <a routerLink="/tickets" routerLinkActive="active">Tickets</a>
          </nav>
        }
      </div>
      @if (auth.currentUser(); as u) {
        <div style="display:flex; align-items:center; gap:0.75rem;">
          <span class="muted" style="color:#cbd5e1;">{{ u.fullName }} ({{ u.role }})</span>
          <button class="secondary" (click)="logout()">Logout</button>
        </div>
      }
    </header>
    <router-outlet />
  `
})
export class AppComponent {
  constructor(public readonly auth: AuthService, private readonly router: Router) {}

  isStaff = canAccessStaffViews;

  logout(): void {
    this.auth.logout();
    this.router.navigate(['/login']);
  }
}
