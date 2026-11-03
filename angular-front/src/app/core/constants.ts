/** Toutes les requêtes passent par la Gateway (port 9999). */
export const API_URL = 'http://localhost:9999';

export const ACCOUNT_TYPES = [
  { value: 'CURRENT-ACCOUNT', label: 'Compte courant', color: '#4f46e5' },
  { value: 'SAVING-ACCOUNT', label: 'Compte épargne', color: '#06b6d4' }
];

export function accountTypeLabel(type: string): string {
  return ACCOUNT_TYPES.find(t => t.value === type)?.label ?? type;
}

export function initials(name: string | undefined): string {
  if (!name) return '?';
  return name.trim().split(/\s+/).slice(0, 2).map(p => p[0]?.toUpperCase() ?? '').join('');
}

const AVATAR_COLORS = ['#4f46e5', '#0ea5e9', '#10b981', '#f59e0b', '#ef4444', '#8b5cf6', '#ec4899'];
export function avatarColor(seed: number | string | undefined): string {
  const n = typeof seed === 'number' ? seed : [...String(seed ?? '')].reduce((a, c) => a + c.charCodeAt(0), 0);
  return AVATAR_COLORS[Math.abs(n) % AVATAR_COLORS.length];
}
