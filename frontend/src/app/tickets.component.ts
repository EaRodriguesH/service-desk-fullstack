import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from './auth.service';
import { TicketService } from './ticket.service';
import {
  TicketPriority,
  TicketStatus,
  TicketSummary,
  canAccessStaffViews,
  canClaimTicket,
  computePaginationState,
  formatSlaRemaining,
  slaBadgeClass
} from './models';

@Component({
  selector: 'app-tickets',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <div class="container">
      <div class="card">
        <h3 style="margin-top:0;">Open New Ticket</h3>
        <form (ngSubmit)="createTicket()" class="grid grid-2">
          <div>
            <label>Title</label>
            <input name="title" [(ngModel)]="newTitle" required maxlength="160" />
          </div>
          <div>
            <label>Category</label>
            <input name="category" [(ngModel)]="newCategory" required maxlength="40" placeholder="NETWORK, ACCESS, BILLING..." />
          </div>
          <div>
            <label>Priority</label>
            <select name="priority" [(ngModel)]="newPriority">
              <option value="URGENT">URGENT (2h SLA)</option>
              <option value="HIGH">HIGH (8h SLA)</option>
              <option value="MEDIUM">MEDIUM (24h SLA)</option>
              <option value="LOW">LOW (72h SLA)</option>
            </select>
          </div>
          <div>
            <label>Description</label>
            <textarea name="description" [(ngModel)]="newDescription" required rows="2" maxlength="2000"></textarea>
          </div>
          <div>
            <button type="submit" [disabled]="creating()">{{ creating() ? 'Opening...' : 'Create Ticket' }}</button>
          </div>
        </form>
      </div>

      <div class="card">
        <div style="display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:0.75rem; margin-bottom:1rem;">
          <h3 style="margin:0;">{{ isStaff() ? 'Tickets & Queue' : 'My Tickets' }}</h3>
          <div style="display:flex; gap:0.5rem; align-items:center;">
            <select [(ngModel)]="filterStatus" (change)="onFilterChange()" style="width:auto;">
              <option value="">All Status</option>
              <option value="OPEN">OPEN</option>
              <option value="IN_PROGRESS">IN_PROGRESS</option>
              <option value="WAITING_CUSTOMER">WAITING_CUSTOMER</option>
              <option value="RESOLVED">RESOLVED</option>
              <option value="CLOSED">CLOSED</option>
            </select>
            <select [(ngModel)]="filterPriority" (change)="onFilterChange()" style="width:auto;">
              <option value="">All Priority</option>
              <option value="URGENT">URGENT</option>
              <option value="HIGH">HIGH</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="LOW">LOW</option>
            </select>
            @if (isStaff()) {
              <label style="display:flex; align-items:center; gap:0.35rem; white-space:nowrap;">
                <input type="checkbox" [(ngModel)]="unassignedOnly" (change)="onFilterChange()" style="width:auto; margin:0;" />
                Unassigned only
              </label>
            }
          </div>
        </div>

        @if (error()) {
          <p class="error">{{ error() }}</p>
        }

        <table>
          <thead>
            <tr>
              <th>Code</th>
              <th>Title</th>
              <th>Priority</th>
              <th>Status</th>
              <th>SLA</th>
              <th>Assignee</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            @for (t of tickets(); track t.id) {
              <tr>
                <td><a [routerLink]="['/tickets', t.id]">{{ t.code }}</a></td>
                <td>{{ t.title }}</td>
                <td>{{ t.priority }}</td>
                <td><span class="badge badge-neutral">{{ t.status }}</span></td>
                <td>
                  <span [class]="slaBadge(t.slaStatus)">{{ t.slaStatus }}</span>
                  <div class="muted">{{ remaining(t.slaDueAt) }}</div>
                </td>
                <td>{{ t.assigneeName || 'Unassigned' }}</td>
                <td>
                  @if (canClaim(t)) {
                    <button class="secondary" (click)="claim(t.id)">Claim</button>
                  }
                </td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="muted">No tickets found.</td></tr>
            }
          </tbody>
        </table>

        <div style="display:flex; justify-content:space-between; align-items:center; margin-top:1rem;">
          <span class="muted">
            Showing {{ pagination().displayRange }} (Page {{ pagination().totalPages === 0 ? 0 : pagination().page + 1 }} of {{ pagination().totalPages }})
          </span>
          <div style="display:flex; gap:0.5rem;">
            <button class="secondary" (click)="prevPage()" [disabled]="!pagination().hasPrev">Previous</button>
            <button class="secondary" (click)="nextPage()" [disabled]="!pagination().hasNext">Next</button>
          </div>
        </div>
      </div>
    </div>
  `
})
export class TicketsComponent implements OnInit {
  tickets = signal<TicketSummary[]>([]);
  creating = signal(false);
  error = signal('');
  page = signal(0);
  totalPages = signal(0);
  totalElements = signal(0);
  readonly pageSize = 20;

  newTitle = '';
  newDescription = '';
  newCategory = 'GENERAL';
  newPriority: TicketPriority = 'MEDIUM';

  filterStatus: TicketStatus | '' = '';
  filterPriority: TicketPriority | '' = '';
  unassignedOnly = false;

  constructor(
    private readonly auth: AuthService,
    private readonly ticketService: TicketService
  ) {}

  ngOnInit(): void {
    this.load();
  }

  isStaff(): boolean {
    return canAccessStaffViews(this.auth.currentUser()?.role);
  }

  slaBadge = slaBadgeClass;
  remaining = (iso: string) => formatSlaRemaining(iso);
  canClaim = (t: TicketSummary) => canClaimTicket(t, this.auth.currentUser());
  pagination = () => computePaginationState(this.page(), this.pageSize, this.totalPages(), this.totalElements());

  onFilterChange(): void {
    this.page.set(0);
    this.load();
  }

  prevPage(): void {
    if (this.page() > 0) {
      this.page.update(p => p - 1);
      this.load();
    }
  }

  nextPage(): void {
    if (this.page() + 1 < this.totalPages()) {
      this.page.update(p => p + 1);
      this.load();
    }
  }

  load(): void {
    this.error.set('');
    this.ticketService.listTickets({
      status: this.filterStatus,
      priority: this.filterPriority,
      unassignedOnly: this.unassignedOnly,
      page: this.page(),
      size: this.pageSize
    }).subscribe({
      next: res => {
        this.tickets.set(res.content);
        this.totalPages.set(res.totalPages);
        this.totalElements.set(res.totalElements);
      },
      error: err => this.error.set(err?.error?.detail || 'Failed to load tickets')
    });
  }

  createTicket(): void {
    this.creating.set(true);
    this.error.set('');
    this.ticketService.createTicket({
      title: this.newTitle,
      description: this.newDescription,
      category: this.newCategory,
      priority: this.newPriority
    }).subscribe({
      next: () => {
        this.creating.set(false);
        this.newTitle = '';
        this.newDescription = '';
        this.load();
      },
      error: err => {
        this.creating.set(false);
        this.error.set(err?.error?.detail || 'Failed to create ticket');
      }
    });
  }

  claim(id: string): void {
    this.ticketService.claimTicket(id).subscribe({
      next: () => this.load(),
      error: err => this.error.set(err?.error?.detail || 'Failed to claim ticket')
    });
  }
}
