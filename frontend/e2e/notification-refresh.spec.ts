import { expect, test } from '@playwright/test'

test('resident inbox receives a new notification without signing in again', async ({ page }) => {
  test.setTimeout(45000)
  const delivered: Record<string, unknown>[] = []
  const wrongEndpoints: string[] = []
  await page.route('**/api/**', async (route) => {
    const path = new URL(route.request().url()).pathname
    if (path === '/api/auth/login')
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
          data: {
            id: 'test-resident',
            username: 'test_resident',
            role: 'RESIDENT',
            apartments: [{ id: 'test-apt', apartmentNumber: '601', block: '2', floor: 6 }],
          },
        },
      })
    if (path === '/api/notifications/me')
      return route.fulfill({ json: { status: true, data: delivered } })
    if (path === '/api/notifications') wrongEndpoints.push(path)
    if (['/api/feedbacks', '/api/events', '/api/votes'].includes(path))
      return route.fulfill({ json: { status: true, data: [] } })
    return route.fulfill({ status: 404, json: { status: false } })
  })
  await page.goto('/login')
  await page.getByLabel('Tên đăng nhập', { exact: true }).fill('test_resident')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('TestPassword123!')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await page.getByRole('link', { name: 'Thông báo', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Chưa có thông báo', exact: true })).toBeVisible()
  await expect(page.getByText(/Căn hộ đang liên kết:/)).toHaveCount(0)
  delivered.push({
    id: 'notice-1',
    title: 'Lịch bảo trì mới',
    content: 'Thông báo gửi tới cư dân.',
    targetType: 'FLOOR',
    targetTypeDisplay: 'Theo tầng',
    targetValue: '6',
    targetBlock: 'A',
    priority: 'NORMAL',
    sendTime: '2026-12-28T11:00:00',
  })
  await expect(page.getByRole('heading', { name: 'Lịch bảo trì mới', exact: true })).toBeVisible({
    timeout: 20000,
  })
  await expect(page.getByText('Block A · Tầng 6', { exact: true })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Chỉnh sửa', exact: true })).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'Xóa', exact: true })).toHaveCount(0)
  delivered.push({ ...delivered[0], id: 'notice-2', title: 'Thông báo sau khi làm mới' })
  await page.getByRole('button', { name: 'Làm mới', exact: true }).click()
  await expect(
    page.getByRole('heading', { name: 'Thông báo sau khi làm mới', exact: true }),
  ).toBeVisible()
  expect(wrongEndpoints).toEqual([])
})
