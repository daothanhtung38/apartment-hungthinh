import type { Notification } from './types'

export function notificationScope(
  notification: Pick<
    Notification,
    'targetType' | 'targetValue' | 'targetBlock' | 'targetTypeDisplay'
  >,
) {
  if (notification.targetType === 'FLOOR') {
    const floor = `Tầng ${notification.targetValue ?? '—'}`
    return notification.targetBlock
      ? `Block ${notification.targetBlock} · ${floor}`
      : `${floor} · Tất cả block`
  }
  if (notification.targetType === 'BLOCK') return `Block ${notification.targetValue ?? '—'}`
  return (
    notification.targetTypeDisplay ||
    (notification.targetType === 'ALL' ? 'Toàn khu' : 'Theo căn hộ')
  )
}
