export type Role = 'ADMIN' | 'MANAGER' | 'ACCOUNTANT' | 'TECHNICIAN' | 'RESIDENT'
export interface ApartmentRef {
  id: string
  apartmentNumber: string
  block: string | null
  floor: number | null
}
export interface Me {
  id: string
  username: string
  role: Role
  apartments: ApartmentRef[]
}
export interface Tokens {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
}
export interface ApiResult<T> {
  status: boolean
  userMessage?: string
  internalMessage?: string
  traceID?: string
  data?: T
}
export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}
export interface Entity {
  id: string
}
export interface Apartment extends Entity {
  apartmentNumber: string
  block: string | null
  floor: number
  area: number | null
  status: string
}
export interface Resident extends Entity {
  apartmentId: string
  apartmentNumber: string
  userId: string | null
  fullName: string
  dateOfBirth: string | null
  email: string | null
  phone: string
  relation: string
  createTime: string
  lastModifiedTime: string
}
export interface User extends Entity {
  username: string
  role: Role
  createTime: string
  lastModifiedTime: string
}
export interface Invoice extends Entity {
  invoiceNumber: string
  apartmentNumber: string
  ownerName: string | null
  month: number
  year: number
  managementFee: number
  waterFee: number
  electricityFee: number
  parkingFee: number
  otherFee: number
  totalAmount: number
  dueDate: string | null
  status: string
}
export interface Payment extends Entity {
  paymentCode: string
  invoiceNumber: string
  apartmentNumber: string
  amount: number
  paymentDate: string
  paymentMethod: string
  transactionId: string | null
  notes: string | null
}
export interface InvoiceDetail {
  invoice: Invoice
  status: string
  paidAmount: number
  outstandingAmount: number
  payments: Payment[]
}
export interface VietQr {
  invoiceNumber: string
  bankBin: string
  accountNumber: string
  accountName: string
  amount: number
  transferContent: string
  qrImageUrl: string
}
export interface SePayQr extends Omit<VietQr, 'bankBin'> {
  provider: 'SEPAY'
  bankCode: string
}
export interface Device extends Entity {
  deviceCode: string
  deviceName: string
  location: string | null
  deviceType: string | null
  installationDate: string | null
  warrantyExpiry: string | null
  maintenanceCycleDays: number | null
  lastMaintenanceDate: string | null
  status: string
  statusDisplay: string
  nextMaintenanceDate: string | null
  daysUntilWarrantyExpiry: number | null
  daysUntilMaintenance: number | null
  warrantyState: string
  maintenanceState: string
}
export interface DeviceAlerts {
  asOfDate: string
  warrantyDays: number
  maintenanceDays: number
  warrantyAlerts: Device[]
  maintenanceAlerts: Device[]
}
export interface Maintenance extends Entity {
  deviceId: string
  deviceCode: string
  deviceName: string
  location: string
  technicianId: string | null
  technicianUsername: string | null
  description: string
  scheduledDate: string
  completedDate: string | null
  maintenanceType: string | null
  status: string
  statusDisplay: string
  cost: number | null
  notes: string | null
}
export interface Staff extends Entity {
  username: string
  role?: Role
}
export interface Feedback extends Entity {
  title: string
  content: string
  residentId: string
  residentUsername: string
  apartmentNumber: string
  block: string | null
  category: string
  categoryDisplay: string
  status: string
  statusDisplay: string
  response: string | null
  assignedToId: string | null
  assignedToUsername: string | null
  createTime: string
  lastModifiedTime: string
}
export interface Notification extends Entity {
  title: string
  content: string
  senderId: string
  senderUsername: string
  targetType: string
  targetTypeDisplay: string
  targetValue: string | null
  targetBlock: string | null
  sendTime: string
  priority: string
  priorityDisplay: string
}
export interface NotificationTarget {
  apartmentId: string
  apartmentNumber: string
  block: string
  floor: number
}
export interface Event extends Entity {
  title: string
  description: string | null
  startTime: string
  endTime: string | null
  location: string | null
  eventType: string | null
  isPublic: boolean
  createdById: string
  createdByUsername: string
  createTime: string
  lastModifiedTime: string
}
export interface VoteOption extends Entity {
  optionText: string
  displayOrder: number
  voteValue: string | null
}
export interface Vote extends Entity {
  title: string
  description: string | null
  startDate: string
  endDate: string
  voteType: 'SINGLE_CHOICE' | 'MULTIPLE_CHOICE' | 'YES_NO'
  voteTypeDisplay: string
  status: string
  statusDisplay: string
  votingOpen: boolean
  createdById: string
  createdByUsername: string
  options: VoteOption[]
}
export interface VoteParticipation {
  hasVoted: boolean
  apartmentId: string | null
  apartmentNumber: string | null
  selectedOptionIds: string[]
  voteValue: string | null
  votedAt: string | null
}
export interface VoteResults {
  id: string
  title: string
  voteType: string
  status: string
  totalBallots: number
  totalSelections: number
  options: (VoteOption & { voteCount: number; percentage: number })[]
}
export interface ApartmentFinancial {
  apartmentNumber: string
  block: string
  floor: number
  ownerName: string | null
  totalAmount: number
  paidAmount: number
  outstandingAmount: number
  status: string
  overdueInvoicesCount: number
}
export interface Financial {
  month: number
  year: number
  block: string | null
  totalRevenue: number
  managementFee: number
  waterFee: number
  electricityFee: number
  parkingFee: number
  otherFee: number
  totalExpense: number | null
  maintenanceExpense: number | null
  netProfit: number | null
  totalOutstanding: number
  outstandingInvoicesCount: number
  totalInvoices: number
  paidInvoices: number
  overdueInvoices: number
  apartmentDetails: ApartmentFinancial[]
}
export interface FinancialMonth {
  month: number
  monthName: string
  revenue: number
  expense: number | null
  profit: number | null
  outstanding: number
  totalInvoices: number
  paidInvoices: number
  overdueInvoices: number
}
export interface YearlyFinancial {
  year: number
  block: string | null
  totalYearRevenue: number
  totalYearExpense: number | null
  totalYearProfit: number | null
  totalYearOutstanding: number
  totalYearInvoices: number
  totalYearPaidInvoices: number
  totalYearOverdueInvoices: number
  yearCollectionRate: number
  monthlyDetails: FinancialMonth[]
  bestMonth: string
  worstMonth: string
  averageMonthlyRevenue: number
  averageMonthlyExpense: number | null
}
export interface Outstanding {
  totalOutstanding: number
  totalOverdueInvoices: number
  outstandingDetails: {
    apartmentNumber: string
    block: string
    ownerName: string | null
    invoiceNumber: string
    month: number
    year: number
    totalAmount: number
    outstandingAmount: number
    dueDate: string | null
    overdueDays: number
    status: string
  }[]
}
export type Params = Record<string, string | number | boolean | null | undefined>
export type FormValues = Record<string, string | number | boolean | null | string[]>
