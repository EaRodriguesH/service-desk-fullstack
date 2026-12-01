export type Role = 'CUSTOMER' | 'AGENT' | 'ADMIN';
export type TicketPriority = 'URGENT' | 'HIGH' | 'MEDIUM' | 'LOW';
export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'WAITING_CUSTOMER' | 'RESOLVED' | 'CLOSED';
export type SlaStatus = 'ON_TRACK' | 'AT_RISK' | 'BREACHED' | 'MET';

export interface UserSummary {
  id: string;
  fullName: string;
  email: string;
  role: Role;
}

export interface AuthResponse {
  token: string;
  user: UserSummary;
}

export interface TicketSummary {
  id: string;
  code: string;
  title: string;
  category: string;
  priority: TicketPriority;
  status: TicketStatus;
  slaStatus: SlaStatus;
  slaDueAt: string;
  requesterId: string;
  requesterName: string;
  assigneeId: string | null;
  assigneeName: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TicketComment {
  id: string;
  authorId: string;
  authorName: string;
  authorRole: Role;
  body: string;
  internalNote: boolean;
  createdAt: string;
}

export interface TicketAuditLog {
  id: string;
  actorEmail: string;
  actorRole: string;
  action: string;
  details: string;
  occurredAt: string;
}

export interface TicketDetail {
  ticket: TicketSummary;
  description: string;
  resolvedAt: string | null;
  comments: TicketComment[];
  auditLogs: TicketAuditLog[];
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface AgentWorkload {
  agentId: string;
  agentName: string;
  activeTickets: number;
  breachedTickets: number;
}

export interface DashboardSummary {
  totalTickets: number;
  openCount: number;
  inProgressCount: number;
  waitingCustomerCount: number;
  resolvedCount: number;
  closedCount: number;
  unassignedCount: number;
  slaBreachedCount: number;
  slaAtRiskCount: number;
  slaCompliancePercent: number;
  workloadByAgent: AgentWorkload[];
}

export function slaBadgeClass(status: SlaStatus): string {
  switch (status) {
    case 'BREACHED':
      return 'badge badge-danger';
    case 'AT_RISK':
      return 'badge badge-warn';
    case 'MET':
    case 'ON_TRACK':
      return 'badge badge-ok';
  }
}

export function canAccessStaffViews(role: Role | null | undefined): boolean {
  return role === 'AGENT' || role === 'ADMIN';
}

export function canClaimTicket(ticket: TicketSummary, user: UserSummary | null): boolean {
  if (!user || user.role === 'CUSTOMER') {
    return false;
  }
  if (ticket.status === 'CLOSED') {
    return false;
  }
  if (ticket.assigneeId === null) {
    return true;
  }
  return user.role === 'ADMIN' || ticket.assigneeId === user.id;
}

export function formatSlaRemaining(slaDueAtIso: string, nowMs: number = Date.now()): string {
  const diffMin = Math.round((Date.parse(slaDueAtIso) - nowMs) / 60000);
  if (Number.isNaN(diffMin)) {
    return 'n/a';
  }
  if (diffMin < 0) {
    const overdue = Math.abs(diffMin);
    return overdue >= 60 ? `${Math.floor(overdue / 60)}h ${overdue % 60}m overdue` : `${overdue}m overdue`;
  }
  if (diffMin >= 60) {
    return `${Math.floor(diffMin / 60)}h ${diffMin % 60}m left`;
  }
  return `${diffMin}m left`;
}
