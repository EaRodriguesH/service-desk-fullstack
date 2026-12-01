import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import {
  DashboardSummary,
  PageResponse,
  TicketDetail,
  TicketPriority,
  TicketStatus,
  TicketSummary,
  UserSummary
} from './models';

@Injectable({ providedIn: 'root' })
export class TicketService {
  constructor(private readonly http: HttpClient) {}

  listTickets(filters: {
    status?: TicketStatus | '';
    priority?: TicketPriority | '';
    unassignedOnly?: boolean;
    page?: number;
    size?: number;
  }) {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 20))
      .set('unassignedOnly', String(Boolean(filters.unassignedOnly)));
    if (filters.status) params = params.set('status', filters.status);
    if (filters.priority) params = params.set('priority', filters.priority);
    return this.http.get<PageResponse<TicketSummary>>('/api/tickets', { params });
  }

  listQueue(unassignedOnly = true) {
    return this.http.get<TicketSummary[]>('/api/tickets/queue', {
      params: new HttpParams().set('unassignedOnly', String(unassignedOnly))
    });
  }

  getTicket(id: string) {
    return this.http.get<TicketDetail>(`/api/tickets/${id}`);
  }

  createTicket(payload: { title: string; description: string; category: string; priority: TicketPriority }) {
    return this.http.post<TicketDetail>('/api/tickets', payload);
  }

  claimTicket(id: string) {
    return this.http.post<TicketDetail>(`/api/tickets/${id}/claim`, {});
  }

  assignTicket(id: string, assigneeId: string) {
    return this.http.patch<TicketDetail>(`/api/tickets/${id}/assign`, { assigneeId });
  }

  updateStatus(id: string, status: TicketStatus, note: string) {
    return this.http.patch<TicketDetail>(`/api/tickets/${id}/status`, { status, note });
  }

  addComment(id: string, body: string, internalNote: boolean) {
    return this.http.post<TicketDetail>(`/api/tickets/${id}/comments`, { body, internalNote });
  }

  getDashboardSummary() {
    return this.http.get<DashboardSummary>('/api/dashboard/summary');
  }

  listAgents() {
    return this.http.get<UserSummary[]>('/api/users/agents');
  }
}
