import type { Role } from './types'
export const managers: Role[] = ['ADMIN', 'MANAGER']
export const accountants: Role[] = ['ADMIN', 'ACCOUNTANT']
export const modules: Record<string, Role[]> = {
  overview: ['ADMIN', 'MANAGER', 'ACCOUNTANT', 'TECHNICIAN', 'RESIDENT'],
  apartments: ['ADMIN', 'MANAGER', 'RESIDENT'],
  residents: managers,
  invoices: ['ADMIN', 'MANAGER', 'ACCOUNTANT', 'RESIDENT'],
  financial: accountants,
  devices: ['ADMIN', 'MANAGER', 'TECHNICIAN'],
  maintenance: ['ADMIN', 'MANAGER', 'TECHNICIAN'],
  feedback: ['ADMIN', 'MANAGER', 'ACCOUNTANT', 'TECHNICIAN', 'RESIDENT'],
  notifications: ['ADMIN', 'MANAGER', 'RESIDENT'],
  events: ['ADMIN', 'MANAGER', 'ACCOUNTANT', 'TECHNICIAN', 'RESIDENT'],
  votes: ['ADMIN', 'MANAGER', 'RESIDENT'],
  users: managers,
  profile: ['ADMIN', 'MANAGER', 'ACCOUNTANT', 'TECHNICIAN', 'RESIDENT'],
}
export const canAccess = (role: Role, module: string) => modules[module]?.includes(role) ?? false
