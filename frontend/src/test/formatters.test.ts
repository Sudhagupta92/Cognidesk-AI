import { describe, expect, it } from 'vitest';
import {
  formatDurationMinutes,
  formatFileSize,
  getPasswordViolations,
  getPriorityRank,
  getRoleHomePath,
} from '../lib/formatters';

describe('formatters', () => {
  it('maps roles to their dedicated dashboard paths', () => {
    expect(getRoleHomePath('CUSTOMER')).toBe('/customer');
    expect(getRoleHomePath('AGENT')).toBe('/agent');
    expect(getRoleHomePath('ADMIN')).toBe('/admin');
  });

  it('formats SLA minutes cleanly into minutes, hours, and days', () => {
    expect(formatDurationMinutes(30)).toBe('30 min');
    expect(formatDurationMinutes(120)).toBe('2 hrs');
    expect(formatDurationMinutes(480)).toBe('8 hrs');
    expect(formatDurationMinutes(1440)).toBe('1 day');
    expect(formatDurationMinutes(4320)).toBe('3 days');
  });

  it('orders priorities from URGENT to LOW', () => {
    expect(getPriorityRank('URGENT')).toBeLessThan(getPriorityRank('HIGH'));
    expect(getPriorityRank('HIGH')).toBeLessThan(getPriorityRank('MEDIUM'));
    expect(getPriorityRank('MEDIUM')).toBeLessThan(getPriorityRank('LOW'));
  });

  it('enforces backend PasswordPolicy rules', () => {
    expect(getPasswordViolations('short1')).toContain('Password must be at least 8 characters long.');
    expect(getPasswordViolations('onlyletters')).toContain('Password must contain at least one digit.');
    expect(getPasswordViolations('12345678')).toContain('Password must contain at least one letter.');
    expect(getPasswordViolations('Secret-pass-2026')).toEqual([]);
  });

  it('formats file sizes cleanly across B, KB, and MB', () => {
    expect(formatFileSize(0)).toBe('0 B');
    expect(formatFileSize(512)).toBe('512 B');
    expect(formatFileSize(2048)).toBe('2.0 KB');
    expect(formatFileSize(1572864)).toBe('1.50 MB');
  });
});
