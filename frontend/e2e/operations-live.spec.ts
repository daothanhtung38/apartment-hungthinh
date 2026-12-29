import { test, expect, type APIRequestContext, type Page } from '@playwright/test'
import { mkdir } from 'node:fs/promises'

test.skip(!process.env.RUN_OPERATIONS_E2E, 'Opt in against the isolated Compose demo only.')
const password = process.env.DEMO_PASSWORD || ''
let admin = '',
  resident = '',
  other = '',
  feedbackId = '',
  apartmentId = ''
async function call(request: APIRequestContext, path: string, token: string, data?: unknown) {
  const response = await request.fetch(`/api${path}`, {
    method: data === undefined ? 'GET' : 'POST',
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  const body = await response.json()
  expect(response.ok(), `${path}: ${body.userMessage}`).toBeTruthy()
  expect(body.status, path).toBeTruthy()
  return body.data
}
async function login(page: Page, username: string, pass = password) {
  await page.goto('/login')
  await page.getByLabel('Tên đăng nhập', { exact: true }).fill(username)
  await page.getByLabel('Mật khẩu', { exact: true }).fill(pass)
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page).not.toHaveURL(/\/login$/)
  await expect(page.getByRole('main')).toBeVisible()
}
test.beforeAll(async ({ request }) => {
  admin = (
    await call(request, '/auth/login', '', {
      username: 'demo_admin',
      password: process.env.DEMO_ADMIN_PASSWORD,
    })
  ).accessToken
  resident = (await call(request, '/auth/login', '', { username: 'demo_resident', password }))
    .accessToken
  other = (await call(request, '/auth/login', '', { username: 'demo_other', password })).accessToken
  const me = await call(request, '/auth/me', resident)
  apartmentId = me.apartments[0].id
  feedbackId = (await call(request, '/feedbacks?paged=true', resident)).content[0].id
})
test('admin opens operations and creates an amenity through the UI', async ({ page }) => {
  await login(page, 'demo_admin', process.env.DEMO_ADMIN_PASSWORD)
  for (const [path, title] of [
    ['booking', 'Đặt tiện ích'],
    ['billing', 'Chỉ số & tính phí'],
    ['directory', 'Tòa nhà & block'],
    ['sepay', 'Đối soát SePay'],
    ['audit', 'Lịch sử thao tác'],
  ]) {
    await page.goto(`/operations/${path}`)
    await expect(page.getByRole('heading', { name: title, exact: true })).toBeVisible()
    await expect(page.getByText('Máy chủ gặp lỗi', { exact: false })).toHaveCount(0)
  }
  await page.goto('/operations/booking')
  await page.getByRole('button', { name: 'Thêm tiện ích', exact: true }).click()
  const dialog = page.getByRole('dialog'),
    name = `Sân cộng đồng ${Date.now()}`
  await dialog.getByLabel('Tên tiện ích', { exact: false }).fill(name)
  await dialog.getByRole('button', { name: 'Lưu thay đổi' }).click()
  await expect(dialog).toBeHidden()
  await expect(page.getByRole('cell', { name, exact: true })).toBeVisible()
  await mkdir('../docs/images', { recursive: true })
  await page.screenshot({ path: '../docs/images/demo-operations.png', fullPage: true })
})
test('resident holds, confirms and cancels; billing generates one invoice and exports Excel', async ({
  page,
  request,
}) => {
  await login(page, 'demo_resident')
  await page.goto('/operations/booking')
  await page.getByRole('button', { name: 'Đặt tiện ích', exact: true }).click()
  const dialog = page.getByRole('dialog')
  await dialog
    .getByLabel('Tiện ích', { exact: false })
    .selectOption({ label: 'Phòng sinh hoạt cộng đồng' })
  const date = new Date()
  date.setDate(date.getDate() + 2)
  const day = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
  await dialog.getByLabel('Bắt đầu', { exact: false }).fill(`${day}T10:00`)
  await dialog.getByLabel('Kết thúc', { exact: false }).fill(`${day}T11:00`)
  await dialog.getByRole('button', { name: 'Lưu thay đổi' }).click()
  await expect(dialog).toBeHidden()
  await page.getByRole('button', { name: 'Xác nhận', exact: true }).first().click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Xác nhận', exact: true }).click()
  await expect(page.getByRole('cell', { name: 'Đã xác nhận', exact: true }).first()).toBeVisible()
  await page.getByRole('button', { name: 'Hủy', exact: true }).first().click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Xác nhận', exact: true }).click()
  await expect(page.getByRole('cell', { name: 'Đã hủy', exact: true }).first()).toBeVisible()
  const now = new Date(),
    period = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-01`
  const invoice = await call(request, '/operations/generate-invoice', admin, {
    apartmentId,
    period,
  })
  expect(await call(request, '/operations/generate-invoice', admin, { apartmentId, period })).toBe(
    invoice,
  )
  const exported = await request.get(`/api/invoices/${invoice}/export.xlsx`, {
    headers: { Authorization: `Bearer ${resident}` },
  })
  expect(exported.status()).toBe(200)
  expect((await exported.body()).subarray(0, 2).toString()).toBe('PK')
  const forbidden = await request.get(`/api/invoices/${invoice}/export.xlsx`, {
    headers: { Authorization: `Bearer ${other}` },
  })
  expect(forbidden.status()).toBe(403)
})
test('feedback retains comments and private S3 photos; outsiders cannot download', async ({
  page,
  request,
}) => {
  await login(page, 'demo_resident')
  await page.goto(`/feedback/${feedbackId}`)
  const comment = `Ảnh đèn hành lang ${Date.now()}`
  await page.getByLabel('Nội dung trao đổi').fill(comment)
  await page.getByRole('button', { name: 'Gửi trao đổi', exact: true }).click()
  await expect(page.getByText(comment, { exact: true })).toBeVisible()
  const image = Buffer.from(
    'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a6s8AAAAASUVORK5CYII=',
    'base64',
  )
  const upload = page.waitForResponse(
    (r) => r.url().endsWith('/attachments') && r.request().method() === 'POST',
  )
  await page
    .getByLabel('Thêm ảnh PNG/JPEG', { exact: false })
    .setInputFiles({ name: 'fixture.png', mimeType: 'image/png', buffer: image })
  const response = await upload
  expect(response.status()).toBe(200)
  const attachment = (await response.json()).data
  const download = await request.get(`/api/feedback-attachments/${attachment}`, {
    headers: { Authorization: `Bearer ${resident}` },
  })
  expect(download.status()).toBe(200)
  expect(await download.body()).toEqual(image)
  const forbidden = await request.get(`/api/feedback-attachments/${attachment}`, {
    headers: { Authorization: `Bearer ${other}` },
  })
  expect(forbidden.status()).toBe(403)
  await page.reload()
  await expect(page.getByText(comment, { exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: /Tải ảnh/ }).first()).toBeVisible()
})

test('SSE delivers a notification change only to its resident recipient', async ({
  request,
  baseURL,
}) => {
  const first = new AbortController(),
    second = new AbortController()
  const timeout = setTimeout(() => {
    first.abort()
    second.abort()
  }, 15000)
  const frame = async (reader: ReadableStreamDefaultReader<Uint8Array>) => {
    let text = ''
    while (!text.replace(/\r/g, '').includes('\n\n')) {
      const value = await reader.read()
      if (value.done) throw Error('SSE ended')
      text += new TextDecoder().decode(value.value)
    }
    return text
  }
  try {
    const a = await fetch(`${baseURL}/api/live`, {
      headers: { Authorization: `Bearer ${resident}` },
      signal: first.signal,
    })
    const b = await fetch(`${baseURL}/api/live`, {
      headers: { Authorization: `Bearer ${other}` },
      signal: second.signal,
    })
    expect(a.status).toBe(200)
    expect(b.status).toBe(200)
    const ar = a.body!.getReader(),
      br = b.body!.getReader()
    expect(await frame(ar)).toContain('event:ready')
    expect(await frame(br)).toContain('event:ready')
    const mine = frame(ar)
    void mine.catch(() => {})
    const outsider = frame(br).then(
      () => true,
      () => false,
    )
    await call(request, '/notifications', admin, {
      title: 'Private realtime fixture',
      content: 'Visible only to DEMO-601',
      targetType: 'APARTMENT',
      targetValue: apartmentId,
      priority: 'NORMAL',
    })
    const hint = await mine
    expect(hint).toContain('event:changed')
    expect(hint).not.toContain('DEMO-601')
    expect(
      await Promise.race([
        outsider,
        new Promise((resolve) => setTimeout(() => resolve(false), 800)),
      ]),
    ).toBe(false)
  } finally {
    clearTimeout(timeout)
    first.abort()
    second.abort()
  }
})

test('operations remain usable on desktop and mobile', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 1000 })
  await login(page, 'demo_admin', process.env.DEMO_ADMIN_PASSWORD)
  await page.goto('/operations/billing')
  await expect(page.getByRole('cell', { name: 'DEMO-601', exact: true }).first()).toBeVisible()
  await page.locator('.app-nav a.active').scrollIntoViewIfNeeded()
  await page.screenshot({ path: '../docs/images/demo-operations.png', fullPage: true })
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/operations/booking')
  await expect(page.getByRole('heading', { name: 'Đặt tiện ích', exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(
    true,
  )
  await page.screenshot({ path: '../docs/images/demo-mobile.png', fullPage: true })
})
