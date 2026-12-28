import { test, expect } from '@playwright/test'
test('public forms validate without issuing invalid login requests', async ({ page }) => {
  let calls = 0
  await page.route('**/api/auth/login', async (route) => {
    calls++
    await route.fulfill({
      status: 200,
      json: {
        status: false,
        userMessage: 'Sai thông tin đăng nhập',
        internalMessage: 'Do not expose this internal detail',
      },
    })
  })
  await page.goto('/login')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page.getByText('Vui lòng nhập tên đăng nhập.')).toBeVisible()
  expect(calls).toBe(0)
  await page.getByLabel('Tên đăng nhập', { exact: true }).fill('test-resident')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('InvalidPassword')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('Sai thông tin đăng nhập')
  await expect(page.getByText('Do not expose this internal detail')).toHaveCount(0)
})
for (const status of [429, 503])
  test(`login displays a usable ${status} error without a redirect loop`, async ({ page }) => {
    let calls = 0
    await page.route('**/api/auth/login', async (route) => {
      calls++
      await route.fulfill({ status, json: { status: false }, headers: { 'Retry-After': '60' } })
    })
    await page.goto('/login')
    await page.getByLabel('Tên đăng nhập', { exact: true }).fill('test-resident')
    await page.getByLabel('Mật khẩu', { exact: true }).fill('SomePassword123!')
    await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
    await expect(page.getByRole('alert')).toContainText(
      status === 429 ? 'thao tác hơi nhanh' : 'Dịch vụ tạm gián đoạn',
    )
    expect(calls).toBe(1)
    await expect(page.getByRole('button', { name: 'Đăng nhập', exact: true })).toBeEnabled()
  })
test('mobile public pages fit at 390px and reset requires a BQL-issued code', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  for (const path of ['/login', '/register', '/reset-password']) {
    await page.goto(path)
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  }
  await expect(page.getByText('Sử dụng mã dùng một lần do BQL cấp riêng cho bạn.')).toBeVisible()
})
