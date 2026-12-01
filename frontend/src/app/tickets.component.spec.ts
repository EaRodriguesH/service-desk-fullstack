import '@angular/compiler';
import { describe, expect, it, vi } from 'vitest';
import { of } from 'rxjs';
import { signal } from '@angular/core';
import { TicketsComponent } from './tickets.component';
import { PageResponse, TicketSummary, UserSummary } from './models';

function makePage(page: number, totalElements: number): PageResponse<TicketSummary> {
  const size = 20;
  const totalPages = Math.ceil(totalElements / size);
  const count = page === 0 ? Math.min(size, totalElements) : Math.max(0, totalElements - size * page);
  const content: TicketSummary[] = Array.from({ length: count }, (_, i) => ({
    id: `t-${page}-${i}`,
    code: `SD-${page}${i}`,
    title: `Ticket ${page}-${i}`,
    category: 'OPS',
    priority: 'MEDIUM',
    status: 'OPEN',
    slaStatus: 'ON_TRACK',
    slaDueAt: '2026-12-02T12:00:00Z',
    requesterId: 'u-1',
    requesterName: 'Alice',
    assigneeId: null,
    assigneeName: null,
    createdAt: '2026-12-01T12:00:00Z',
    updatedAt: '2026-12-01T12:00:00Z'
  }));
  return { content, totalElements, totalPages, number: page, size };
}

describe('TicketsComponent pagination', () => {
  it('navigates across pages and resets to page 0 when filters change', () => {
    const authStub = {
      currentUser: signal<UserSummary | null>({
        id: 'u-1', fullName: 'Alice', email: 'alice@test.local', role: 'CUSTOMER'
      })
    };
    const listTickets = vi.fn((opts: { page?: number }) => of(makePage(opts.page ?? 0, 27)));
    const ticketServiceStub = { listTickets };

    const cmp = new TicketsComponent(authStub as never, ticketServiceStub as never);
    cmp.ngOnInit();

    expect(cmp.tickets()).toHaveLength(20);
    expect(cmp.pagination().displayRange).toBe('1-20 of 27');
    expect(cmp.pagination().hasNext).toBe(true);

    cmp.nextPage();
    expect(cmp.page()).toBe(1);
    expect(cmp.tickets()).toHaveLength(7);
    expect(cmp.pagination().displayRange).toBe('21-27 of 27');
    expect(cmp.pagination().hasPrev).toBe(true);
    expect(cmp.pagination().hasNext).toBe(false);

    cmp.filterPriority = 'URGENT';
    cmp.onFilterChange();
    expect(cmp.page()).toBe(0);
    expect(listTickets).toHaveBeenLastCalledWith(expect.objectContaining({ page: 0, size: 20, priority: 'URGENT' }));
  });
});
