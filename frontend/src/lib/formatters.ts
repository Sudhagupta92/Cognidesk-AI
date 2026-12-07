import type { Priority, Role, TicketStatus } from '../types/api';

export function getRoleHomePath(role: Role): string {
  switch (role) {
    case 'ADMIN':
      return '/admin';
    case 'AGENT':
      return '/agent';
    case 'CUSTOMER':
    default:
      return '/customer';
  }
}

export function getRoleLabel(role: Role): string {
  switch (role) {
    case 'ADMIN':
      return 'Admin';
    case 'AGENT':
      return 'Support Agent';
    case 'CUSTOMER':
      return 'Customer';
  }
}

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) {
    return 'Never';
  }
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return iso;
  }
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date);
}

export function formatDurationMinutes(minutes: number): string {
  if (minutes < 60) {
    return `${minutes} min`;
  }
  if (minutes < 1440) {
    const hours = Math.floor(minutes / 60);
    const rem = minutes % 60;
    return rem === 0 ? `${hours} hr${hours > 1 ? 's' : ''}` : `${hours}h ${rem}m`;
  }
  const days = Math.floor(minutes / 1440);
  const remHours = Math.floor((minutes % 1440) / 60);
  return remHours === 0 ? `${days} day${days > 1 ? 's' : ''}` : `${days}d ${remHours}h`;
}

export function getTicketStatusLabel(status: TicketStatus): string {
  switch (status) {
    case 'OPEN':
      return 'Open';
    case 'IN_PROGRESS':
      return 'In Progress';
    case 'WAITING_FOR_CUSTOMER':
      return 'Waiting for Customer';
    case 'RESOLVED':
      return 'Resolved';
    case 'CLOSED':
      return 'Closed';
  }
}

export function getAllowedNextStatuses(current: TicketStatus): TicketStatus[] {
  switch (current) {
    case 'OPEN':
      return ['IN_PROGRESS', 'WAITING_FOR_CUSTOMER', 'RESOLVED', 'CLOSED'];
    case 'IN_PROGRESS':
      return ['WAITING_FOR_CUSTOMER', 'RESOLVED', 'CLOSED'];
    case 'WAITING_FOR_CUSTOMER':
      return ['IN_PROGRESS', 'RESOLVED', 'CLOSED'];
    case 'RESOLVED':
      return ['CLOSED', 'IN_PROGRESS', 'OPEN'];
    case 'CLOSED':
      return [];
  }
}

export function getPriorityRank(priority: Priority): number {
  switch (priority) {
    case 'URGENT':
      return 0;
    case 'HIGH':
      return 1;
    case 'MEDIUM':
      return 2;
    case 'LOW':
      return 3;
  }
}

/**
 * Mirrors backend PasswordPolicy.java:
 * - 8 to 72 Unicode code points
 * - At most 72 UTF-8 bytes (BCrypt limit)
 * - At least one letter and one digit
 */
export function getPasswordViolations(password: string): string[] {
  const violations: string[] = [];
  const codePoints = Array.from(password);
  const byteLength = new TextEncoder().encode(password).length;

  if (codePoints.length < 8) {
    violations.push('Password must be at least 8 characters long.');
  } else if (codePoints.length > 72) {
    violations.push('Password must be at most 72 characters long.');
  } else if (byteLength > 72) {
    violations.push('Password must be at most 72 bytes in UTF-8.');
  }

  if (!/\p{L}/u.test(password)) {
    violations.push('Password must contain at least one letter.');
  }
  if (!/\p{Nd}/u.test(password)) {
    violations.push('Password must contain at least one digit.');
  }

  return violations;
}

export function formatFileSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) {
    return '0 B';
  }
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`;
  }
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}
