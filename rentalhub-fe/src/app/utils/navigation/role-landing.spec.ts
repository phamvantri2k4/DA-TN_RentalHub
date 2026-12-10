import { describe, expect, it } from 'vitest';

import { roleLandingRoute } from './role-landing';

describe('roleLandingRoute', () => {
  it('sends admins to the dashboard overview', () => {
    expect(roleLandingRoute('ADMIN')).toBe('/dashboard');
  });

  it('sends owners to the dashboard overview', () => {
    expect(roleLandingRoute('OWNER')).toBe('/dashboard');
  });

  it('sends renters to the marketplace', () => {
    expect(roleLandingRoute('RENTER')).toBe('/');
  });
});
