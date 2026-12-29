import { expect, test } from '@playwright/test'

test('admin creates a device without entering a code and sees the code returned by the API', async ({
  page,
}) => {
  const devices: Record<string, unknown>[] = []
  let createPayload: Record<string, unknown> | undefined
  await page.route('**/api/**', async (route) => {
    const request = route.request(),
      path = new URL(request.url()).pathname
    if (path === '/api/auth/login')
      return route.fulfill({
        json: {
          status: true,
          data: {
            accessToken: 'test-access',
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
    if (path === '/api/devices' && request.method() === 'GET')
      return route.fulfill({ json: { status: true, data: devices } })
    if (path === '/api/devices' && request.method() === 'POST') {
      createPayload = request.postDataJSON()
      devices.push({
        ...createPayload,
        id: 'test-device',
        deviceCode: 'tl-02913071837',
        status: 'ACTIVE',
        warrantyExpiry: null,
        nextMaintenanceDate: null,
      })
      return route.fulfill({ json: { status: true, data: 'test-device' } })
    }
    return route.fulfill({ status: 404, json: { status: false } })
  })
  await page.goto('/devices')
  await page.getByLabel('Tên đăng nhập', { exact: true }).fill('test_admin')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('TestPassword123!')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await page.getByRole('link', { name: 'Thiết bị', exact: true }).click()
  await page.getByRole('button', { name: 'Thêm thiết bị', exact: true }).click()
  const form = page.getByRole('dialog')
  await expect(form.getByRole('textbox', { name: 'Mã thiết bị', exact: true })).toHaveCount(0)
  await expect(form).toContainText('Mã thiết bị được tạo tự động')
  await form.getByRole('textbox', { name: 'Tên thiết bị', exact: true }).fill('Tủ lạnh')
  await form.getByRole('button', { name: 'Lưu thay đổi', exact: true }).click()
  await expect(form).toBeHidden()
  expect(createPayload).toMatchObject({ deviceName: 'Tủ lạnh', status: 'ACTIVE' })
  expect(createPayload).not.toHaveProperty('deviceCode')
  await expect(page.getByText('tl-02913071837', { exact: true })).toBeVisible()
})
