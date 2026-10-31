import { describe, expect, it } from 'vitest';

import { roleLandingRoute } from './role-landing';

describe('roleLandingRoute', () => {
  it('sends admins to user management', () => {
    expect(roleLandingRoute('ADMIN')).toBe('/admin/users');
  });

  it('sends owners to their hostels', () => {
    expect(roleLandingRoute('OWNER')).toBe('/owner/hostels');
  });

  it('sends renters to the marketplace', () => {
    expect(roleLandingRoute('RENTER')).toBe('/');
  });
});
