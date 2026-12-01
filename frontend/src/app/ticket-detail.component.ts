import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from './auth.service';
import { TicketService } from './ticket.service';
import {
  TicketDetail,
  TicketStatus,
  UserSummary,
  canAccessStaffViews,
  slaBadgeClass
} from './models';

@Component({
  selector: 'app-ticket-detail',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <div class="container">
      <p><a routerLink="/tickets">← Back to Tickets</a></p>

      @if (error()) {
        <div class="card error">{{ error() }}</div>
      }

      @if (detail(); as d) {
        <div class="card">
          <div style="display:flex; justify-content:space-between; align-items:flex-start; gap:1rem;">
            <div>
              <div class="muted">{{ d.ticket.code }} · {{ d.ticket.category }} · {{ d.ticket.priority }}</div>
              <h2 style="margin:0.25rem 0;">{{ d.ticket.title }}</h2>
              <p>{{ d.description }}</p>
            </div>
            <div style="text-align:right;">
              <div><span class="badge badge-neutral">{{ d.ticket.status }}</span></div>
              <div style="margin-top:0.35rem;"><span [class]="slaBadge(d.ticket.slaStatus)">SLA: {{ d.ticket.slaStatus }}</span></div>
              <div class="muted" style="margin-top:0.25rem;">Due: {{ d.ticket.slaDueAt | date:'short' }}</div>
            </div>
          </div>

          <div class="grid grid-2" style="margin-top:1rem; padding-top:1rem; border-top:1px solid var(--border);">
            <div>
              <strong>Status Transition</strong>
              <div style="display:flex; gap:0.5rem; margin-top:0.5rem;">
                <select [(ngModel)]="nextStatus" style="width:auto;">
                  <option value="OPEN">OPEN</option>
                  <option value="IN_PROGRESS">IN_PROGRESS</option>
                  <option value="WAITING_CUSTOMER">WAITING_CUSTOMER</option>
                  <option value="RESOLVED">RESOLVED</option>
                  <option value="CLOSED">CLOSED</option>
                </select>
                <input [(ngModel)]="statusNote" placeholder="Optional note" />
                <button (click)="changeStatus()">Update</button>
              </div>
            </div>

            @if (isAdmin()) {
              <div>
                <strong>Assign Agent (Admin)</strong>
                <div style="display:flex; gap:0.5rem; margin-top:0.5rem;">
                  <select [(ngModel)]="selectedAssigneeId">
                    <option value="">Select agent...</option>
                    @for (a of agents(); track a.id) {
                      <option [value]="a.id">{{ a.fullName }} ({{ a.role }})</option>
                    }
                  </select>
                  <button class="secondary" (click)="assign()" [disabled]="!selectedAssigneeId">Assign</button>
                </div>
              </div>
            }
          </div>
        </div>

        <div class="grid grid-2">
          <div class="card">
            <h3 style="margin-top:0;">Conversation</h3>
            @for (c of d.comments; track c.id) {
              <div style="padding:0.65rem; border:1px solid var(--border); border-radius:6px; margin-bottom:0.5rem;"
                   [style.background]="c.internalNote ? '#fefce8' : '#ffffff'">
                <div class="muted">
                  <strong>{{ c.authorName }}</strong> ({{ c.authorRole }})
                  @if (c.internalNote) { <span class="badge badge-warn">Internal Note</span> }
                  · {{ c.createdAt | date:'short' }}
                </div>
                <p style="margin:0.35rem 0 0;">{{ c.body }}</p>
              </div>
            } @empty {
              <p class="muted">No replies yet.</p>
            }

            <form (ngSubmit)="postComment()" style="margin-top:1rem;">
              <textarea name="commentBody" [(ngModel)]="commentBody" rows="3" required placeholder="Write a reply..."></textarea>
              @if (isStaff()) {
                <label style="display:flex; align-items:center; gap:0.35rem; margin:0.5rem 0;">
                  <input type="checkbox" name="internalNote" [(ngModel)]="internalNote" style="width:auto; margin:0;" />
                  Internal note (hidden from customer)
                </label>
              }
              <button type="submit" style="margin-top:0.5rem;">Post Comment</button>
            </form>
          </div>

          <div class="card">
            <h3 style="margin-top:0;">Audit History</h3>
            <table>
              <thead>
                <tr><th>When</th><th>Actor</th><th>Action</th><th>Details</th></tr>
              </thead>
              <tbody>
                @for (a of d.auditLogs; track a.id) {
                  <tr>
                    <td class="muted">{{ a.occurredAt | date:'short' }}</td>
                    <td>{{ a.actorEmail }}</td>
                    <td><span class="badge badge-neutral">{{ a.action }}</span></td>
                    <td>{{ a.details }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </div>
      }
    </div>
  `
})
export class TicketDetailComponent implements OnInit {
  detail = signal<TicketDetail | null>(null);
  agents = signal<UserSummary[]>([]);
  error = signal('');

  nextStatus: TicketStatus = 'IN_PROGRESS';
  statusNote = '';
  selectedAssigneeId = '';
  commentBody = '';
  internalNote = false;

  private ticketId = '';

  constructor(
    private readonly route: ActivatedRoute,
    private readonly auth: AuthService,
    private readonly ticketService: TicketService
  ) {}

  ngOnInit(): void {
    this.ticketId = this.route.snapshot.paramMap.get('id') || '';
    this.load();
    if (this.isAdmin()) {
      this.ticketService.listAgents().subscribe({ next: list => this.agents.set(list) });
    }
  }

  isStaff(): boolean {
    return canAccessStaffViews(this.auth.currentUser()?.role);
  }

  isAdmin(): boolean {
    return this.auth.currentUser()?.role === 'ADMIN';
  }

  slaBadge = slaBadgeClass;

  load(): void {
    this.ticketService.getTicket(this.ticketId).subscribe({
      next: d => {
        this.detail.set(d);
        this.nextStatus = d.ticket.status;
        this.selectedAssigneeId = d.ticket.assigneeId || '';
      },
      error: err => this.error.set(err?.error?.detail || 'Failed to load ticket')
    });
  }

  changeStatus(): void {
    this.error.set('');
    this.ticketService.updateStatus(this.ticketId, this.nextStatus, this.statusNote).subscribe({
      next: d => {
        this.detail.set(d);
        this.statusNote = '';
      },
      error: err => this.error.set(err?.error?.detail || 'Status update failed')
    });
  }

  assign(): void {
    this.error.set('');
    this.ticketService.assignTicket(this.ticketId, this.selectedAssigneeId).subscribe({
      next: d => this.detail.set(d),
      error: err => this.error.set(err?.error?.detail || 'Assignment failed')
    });
  }

  postComment(): void {
    if (!this.commentBody.trim()) return;
    this.error.set('');
    this.ticketService.addComment(this.ticketId, this.commentBody, this.internalNote).subscribe({
      next: d => {
        this.detail.set(d);
        this.commentBody = '';
        this.internalNote = false;
      },
      error: err => this.error.set(err?.error?.detail || 'Comment failed')
    });
  }
}
