import '@angular/compiler';
import { describe, expect, it, vi } from 'vitest';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { AuthResponse } from './models';

describe('AuthService', () => {
  it('sets currentUser on login and clears it on logout', () => {
    const sample: AuthResponse = {
      token: 'jwt-token-sample',
      user: { id: 'u-1', fullName: 'Ana Support', email: 'ana@sd.local', role: 'AGENT' }
    };
    const httpStub = {
      post: vi.fn().mockReturnValue(of(sample))
    };

    const service = new AuthService(httpStub as never);
    expect(service.currentUser()).toBeNull();

    service.login('ana@sd.local', 'StrongPass123!').subscribe(res => {
      expect(res.token).toBe('jwt-token-sample');
    });
    expect(service.currentUser()?.email).toBe('ana@sd.local');
    expect(service.currentUser()?.role).toBe('AGENT');

    service.logout();
    expect(service.currentUser()).toBeNull();
  });

  it('registers customer account via /api/auth/register', () => {
    const sample: AuthResponse = {
      token: 'jwt-cust',
      user: { id: 'u-2', fullName: 'Bob Client', email: 'bob@sd.local', role: 'CUSTOMER' }
    };
    const httpStub = {
      post: vi.fn().mockReturnValue(of(sample))
    };

    const service = new AuthService(httpStub as never);
    service.register('Bob Client', 'bob@sd.local', 'StrongPass123!').subscribe();
    expect(httpStub.post).toHaveBeenCalledWith('/api/auth/register', {
      fullName: 'Bob Client',
      email: 'bob@sd.local',
      password: 'StrongPass123!'
    });
    expect(service.currentUser()?.role).toBe('CUSTOMER');
  });
});
