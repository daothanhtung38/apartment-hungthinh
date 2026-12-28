import { clsx, type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'
import { format, isValid, parseISO } from 'date-fns'
import { vi } from 'date-fns/locale'
export const cn = (...values: ClassValue[]) => twMerge(clsx(values))
export const money = (value: number | string | null | undefined) =>
  value == null
    ? 'Chưa xác định'
    : new Intl.NumberFormat('vi-VN', {
        style: 'currency',
        currency: 'VND',
        maximumFractionDigits: 2,
      }).format(Number(value))
export const number = (value: number | null | undefined) =>
  new Intl.NumberFormat('vi-VN').format(value || 0)
export function date(value: string | null | undefined, time = false) {
  if (!value) return 'Chưa cập nhật'
  const d = parseISO(value)
  return isValid(d)
    ? format(d, time ? 'dd/MM/yyyy · HH:mm' : 'dd/MM/yyyy', { locale: vi })
    : 'Chưa cập nhật'
}
export const today = () => format(new Date(), 'yyyy-MM-dd')
export const localDateTime = (value?: string | null) => value?.slice(0, 16) || ''
export const roleLabels = {
  ADMIN: 'Quản trị viên',
  MANAGER: 'Quản lý',
  ACCOUNTANT: 'Kế toán',
  TECHNICIAN: 'Kỹ thuật viên',
  RESIDENT: 'Cư dân',
}
export const labels: Record<string, string> = {
  ACTIVE: 'Hoạt động',
  INACTIVE: 'Không hoạt động',
  BROKEN: 'Hỏng',
  UNDER_MAINTENANCE: 'Đang bảo trì',
  OCCUPIED: 'Đang ở',
  VACANT: 'Còn trống',
  PENDING: 'Chờ xử lý',
  PAID: 'Đã thanh toán',
  OVERDUE: 'Quá hạn',
  CANCELLED: 'Đã hủy',
  SCHEDULED: 'Đã lên lịch',
  IN_PROGRESS: 'Đang thực hiện',
  COMPLETED: 'Hoàn thành',
  RESOLVED: 'Đã xử lý',
  CLOSED: 'Đã đóng',
  DRAFT: 'Bản nháp',
  NORMAL: 'Thông thường',
  HIGH: 'Quan trọng',
  URGENT: 'Khẩn cấp',
  ALL: 'Toàn tòa nhà',
  BLOCK: 'Theo block',
  FLOOR: 'Theo tầng',
  APARTMENT: 'Theo căn hộ',
  MAINTENANCE: 'Bảo trì',
  COMPLAINT: 'Khiếu nại',
  SUGGESTION: 'Đề xuất',
  EMERGENCY: 'Khẩn cấp',
  OTHER: 'Khác',
  SINGLE_CHOICE: 'Một lựa chọn',
  MULTIPLE_CHOICE: 'Nhiều lựa chọn',
  YES_NO: 'Có / Không',
  CASH: 'Tiền mặt',
  BANK_TRANSFER: 'Chuyển khoản',
  QR_CODE: 'Quét mã QR',
  E_WALLET: 'Ví điện tử',
  OWNER: 'Chủ hộ',
  SPOUSE: 'Vợ / Chồng',
  CHILD: 'Con',
  PARENT: 'Cha / Mẹ',
  RELATIVE: 'Người thân',
  TENANT: 'Người thuê',
  FORMER_OWNER: 'Chủ hộ cũ',
}
export const options = (keys: string[]) =>
  keys.map((value) => ({
    value,
    label: labels[value] || roleLabels[value as keyof typeof roleLabels] || value,
  }))
