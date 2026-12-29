import { expect, test } from '@playwright/test'

test('admin edits notification scope and deletes it only after confirmation', async ({ page }) => {
  let notification: Record<string, unknown> | null = {
    id: 'notice-test',
    title: 'Thông báo ban đầu',
    content: 'Nội dung ban đầu',
    targetType: 'BLOCK',
    targetValue: 'A',
    targetBlock: null,
    targetTypeDisplay: 'Theo block',
    priority: 'NORMAL',
    priorityDisplay: 'Bình thường',
    senderUsername: 'test_admin',
    sendTime: '2026-12-28T11:00:00',
  }
  let updatePayload: Record<string, unknown> | undefined
  let deleteAttempts = 0
  await page.route('**/api/**', async (route) => {
    const request = route.request(),
      path = new URL(request.url()).pathname
    if (path === '/api/auth/login' || path === '/api/auth/refresh-token')
      return route.fulfill({
        json: {
          status: true,
          data: {
            accessToken: 'test-token',
            refreshToken: 'test-refresh',
            tokenType: 'Bearer',
            expiresIn: 900,
          },
        },
      })
    if (path === '/api/auth/me')
      return route.fulfill({
        json: {
          status: true,
          data: { id: 'test-admin', username: 'test_admin', role: 'ADMIN', apartments: [] },
        },
      })
    if (path === '/api/notifications/targets')
      return route.fulfill({
        json: {
          status: true,
          data: [
            { apartmentId: 'apt-a', apartmentNumber: '602', block: 'A', floor: 6 },
            { apartmentId: 'apt-2', apartmentNumber: '601', block: '2', floor: 6 },
          ],
        },
      })
    if (path === '/api/notifications' && request.method() === 'GET')
      return route.fulfill({ json: { status: true, data: notification ? [notification] : [] } })
    if (path === '/api/notifications/notice-test') {
      if (request.method() === 'PUT') {
        updatePayload = request.postDataJSON()
        notification = { ...notification, ...updatePayload, priorityDisplay: 'Quan trọng' }
        return route.fulfill({ json: { status: true, data: notification } })
      }
      if (request.method() === 'DELETE') {
        deleteAttempts++
        if (deleteAttempts === 1)
          return route.fulfill({
            status: 500,
            json: { status: false, userMessage: 'Không thể xóa lúc này' },
          })
        notification = null
        return route.fulfill({ json: { status: true, data: null } })
      }
      return route.fulfill({
        status: notification ? 200 : 400,
        json: { status: !!notification, data: notification },
      })
    }
    return route.fulfill({ status: 404, json: { status: false } })
  })
  await page.goto('/login')
  await page.getByLabel('Tên đăng nhập', { exact: true }).fill('test_admin')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('TestPassword123!')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await page.getByRole('link', { name: 'Thông báo', exact: true }).click()
  await page.getByRole('link', { name: 'Chỉnh sửa', exact: true }).click()
  await expect(page.getByLabel('Tiêu đề *', { exact: true })).toHaveValue('Thông báo ban đầu')
  await page.getByLabel('Tiêu đề *', { exact: true }).fill('Thông báo đã chỉnh sửa')
  await page.getByLabel('Nội dung *', { exact: true }).fill('Nội dung mới dành cho block 2')
  await page.getByLabel('Mức độ ưu tiên', { exact: true }).selectOption('HIGH')
  await page.getByLabel('Block *', { exact: true }).selectOption('2')
  await page.getByRole('button', { name: 'Lưu thay đổi', exact: true }).click()
  await expect(page).toHaveURL(/\/notifications\/notice-test$/)
  expect(updatePayload).toMatchObject({
    title: 'Thông báo đã chỉnh sửa',
    content: 'Nội dung mới dành cho block 2',
    targetType: 'BLOCK',
    targetValue: '2',
    targetBlock: null,
    priority: 'HIGH',
  })
  await expect(page.getByText('Block 2', { exact: true })).toBeVisible()
  await page.getByRole('button', { name: 'Xóa', exact: true }).click()
  const dialog = page.getByRole('alertdialog')
  await expect(dialog).toContainText('các cư dân đã nhận')
  expect(deleteAttempts).toBe(0)
  await dialog.getByRole('button', { name: 'Xóa thông báo', exact: true }).click()
  await expect(dialog.getByRole('alert')).toContainText('Không thể xóa lúc này')
  expect(notification).not.toBeNull()
  await dialog.getByRole('button', { name: 'Xóa thông báo', exact: true }).click()
  await expect(page).toHaveURL(/\/notifications$/)
  await expect(page.getByRole('heading', { name: 'Chưa có thông báo', exact: true })).toBeVisible()
  expect(notification).toBeNull()
  await expect(page.getByText(/Căn hộ đang liên kết:/)).toHaveCount(0)
})
