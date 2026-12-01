import { describe, expect, it } from 'vitest';
import {
  TicketSummary,
  UserSummary,
  canAccessStaffViews,
  canClaimTicket,
  computePaginationState,
  formatSlaRemaining,
  slaBadgeClass
} from './models';

const baseTicket: TicketSummary = {
  id: 't-1',
  code: 'SD-10000001',
  title: 'VPN failure',
  category: 'NETWORK',
  priority: 'URGENT',
  status: 'OPEN',
  slaStatus: 'ON_TRACK',
  slaDueAt: '2026-12-01T14:00:00Z',
  requesterId: 'u-cust',
  requesterName: 'Alice',
  assigneeId: null,
  assigneeName: null,
  createdAt: '2026-12-01T12:00:00Z',
  updatedAt: '2026-12-01T12:00:00Z'
};

describe('Service Desk UI domain helpers', () => {
  it('maps SLA statuses to badge classes', () => {
    expect(slaBadgeClass('BREACHED')).toContain('badge-danger');
    expect(slaBadgeClass('AT_RISK')).toContain('badge-warn');
    expect(slaBadgeClass('ON_TRACK')).toContain('badge-ok');
    expect(slaBadgeClass('MET')).toContain('badge-ok');
  });

  it('controls staff view access by role', () => {
    expect(canAccessStaffViews('CUSTOMER')).toBe(false);
    expect(canAccessStaffViews('AGENT')).toBe(true);
    expect(canAccessStaffViews('ADMIN')).toBe(true);
    expect(canAccessStaffViews(null)).toBe(false);
  });

  it('enforces claim eligibility by role, assignee, and status', () => {
    const customer: UserSummary = { id: 'u-cust', fullName: 'Alice', email: 'a@t.local', role: 'CUSTOMER' };
    const agent1: UserSummary = { id: 'u-a1', fullName: 'Agent 1', email: 'a1@t.local', role: 'AGENT' };
    const agent2: UserSummary = { id: 'u-a2', fullName: 'Agent 2', email: 'a2@t.local', role: 'AGENT' };
    const admin: UserSummary = { id: 'u-adm', fullName: 'Admin', email: 'adm@t.local', role: 'ADMIN' };

    expect(canClaimTicket(baseTicket, customer)).toBe(false);
    expect(canClaimTicket(baseTicket, agent1)).toBe(true);

    const assignedToAgent1 = { ...baseTicket, assigneeId: 'u-a1', status: 'IN_PROGRESS' as const };
    expect(canClaimTicket(assignedToAgent1, agent2)).toBe(false);
    expect(canClaimTicket(assignedToAgent1, admin)).toBe(true);

    const closedTicket = { ...baseTicket, status: 'CLOSED' as const };
    expect(canClaimTicket(closedTicket, admin)).toBe(false);
  });

  it('formats SLA remaining and overdue durations accurately', () => {
    const due = '2026-12-01T14:00:00Z';
    expect(formatSlaRemaining(due, Date.parse('2026-12-01T12:30:00Z'))).toBe('1h 30m left');
    expect(formatSlaRemaining(due, Date.parse('2026-12-01T13:45:00Z'))).toBe('15m left');
    expect(formatSlaRemaining(due, Date.parse('2026-12-01T15:20:00Z'))).toBe('1h 20m overdue');
  });

  it('computes pagination ranges and navigation bounds across multiple pages', () => {
    const p0 = computePaginationState(0, 20, 2, 27);
    expect(p0.displayRange).toBe('1-20 of 27');
    expect(p0.hasPrev).toBe(false);
    expect(p0.hasNext).toBe(true);

    const p1 = computePaginationState(1, 20, 2, 27);
    expect(p1.displayRange).toBe('21-27 of 27');
    expect(p1.hasPrev).toBe(true);
    expect(p1.hasNext).toBe(false);

    const empty = computePaginationState(0, 20, 0, 0);
    expect(empty.displayRange).toBe('0 of 0');
    expect(empty.hasPrev).toBe(false);
    expect(empty.hasNext).toBe(false);
  });
});
