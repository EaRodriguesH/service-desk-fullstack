import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TicketService } from './ticket.service';
import { DashboardSummary } from './models';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink],
  template: `
    <div class="container">
      <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:1rem;">
        <h2 style="margin:0;">Operations Dashboard</h2>
        <button class="secondary" (click)="load()">Refresh</button>
      </div>

      @if (error()) {
        <div class="card error">{{ error() }}</div>
      }

      @if (summary(); as s) {
        <div class="grid grid-4">
          <div class="card">
            <div class="muted">Total Tickets</div>
            <h2 style="margin:0.25rem 0 0;">{{ s.totalTickets }}</h2>
          </div>
          <div class="card">
            <div class="muted">Unassigned Queue</div>
            <h2 style="margin:0.25rem 0 0;">{{ s.unassignedCount }}</h2>
          </div>
          <div class="card">
            <div class="muted">SLA Breached</div>
            <h2 style="margin:0.25rem 0 0; color:var(--danger);">{{ s.slaBreachedCount }}</h2>
          </div>
          <div class="card">
            <div class="muted">SLA Compliance</div>
            <h2 style="margin:0.25rem 0 0; color:var(--ok);">{{ s.slaCompliancePercent }}%</h2>
          </div>
        </div>

        <div class="grid grid-2">
          <div class="card">
            <h3 style="margin-top:0;">By Status</h3>
            <table>
              <tbody>
                <tr><td>Open</td><td><strong>{{ s.openCount }}</strong></td></tr>
                <tr><td>In Progress</td><td><strong>{{ s.inProgressCount }}</strong></td></tr>
                <tr><td>Waiting Customer</td><td><strong>{{ s.waitingCustomerCount }}</strong></td></tr>
                <tr><td>Resolved</td><td><strong>{{ s.resolvedCount }}</strong></td></tr>
                <tr><td>Closed</td><td><strong>{{ s.closedCount }}</strong></td></tr>
                <tr><td>SLA At Risk</td><td><span class="badge badge-warn">{{ s.slaAtRiskCount }}</span></td></tr>
              </tbody>
            </table>
          </div>

          <div class="card">
            <h3 style="margin-top:0;">Agent Workload</h3>
            @if (s.workloadByAgent.length === 0) {
              <p class="muted">No active assigned tickets.</p>
            } @else {
              <table>
                <thead>
                  <tr><th>Agent</th><th>Active</th><th>Breached</th></tr>
                </thead>
                <tbody>
                  @for (a of s.workloadByAgent; track a.agentId) {
                    <tr>
                      <td>{{ a.agentName }}</td>
                      <td>{{ a.activeTickets }}</td>
                      <td>{{ a.breachedTickets }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            }
            <p style="margin-top:1rem;"><a routerLink="/tickets">Go to Ticket Queue →</a></p>
          </div>
        </div>
      }
    </div>
  `
})
export class DashboardComponent implements OnInit {
  summary = signal<DashboardSummary | null>(null);
  error = signal('');

  constructor(private readonly tickets: TicketService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.error.set('');
    this.tickets.getDashboardSummary().subscribe({
      next: data => this.summary.set(data),
      error: err => this.error.set(err?.error?.detail || 'Failed to load dashboard')
    });
  }
}
