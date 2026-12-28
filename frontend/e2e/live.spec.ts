import { test, expect, type APIRequestContext, type Page } from '@playwright/test'
const apiBase = process.env.E2E_LIVE_API
test.skip(
  !apiBase,
  'Set E2E_LIVE_API to an isolated backend with frontend_admin bootstrap credentials.',
)
const password = 'FrontendVerify2026!'
const runId = Date.now().toString(36).slice(-6)
const residentName = `resident_${runId}`
const apartmentNumber = `V${runId}`
let adminToken = '',
  apartmentId = '',
  invoiceId = '',
  invoiceNumber = '',
  deviceId = '',
  voteId = '',
  maintenanceId = ''
const users: Record<string, string> = {}
async function call(
  request: APIRequestContext,
  path: string,
  data?: unknown,
  token = adminToken,
  method = data === undefined ? 'GET' : 'POST',
) {
  const response = await request.fetch(`${apiBase}${path}`, {
    method,
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  const body = await response.json()
  expect(response.ok(), `${method} ${path}: ${JSON.stringify(body)}`).toBeTruthy()
  expect(body.status, `${method} ${path}: ${JSON.stringify(body)}`).toBe(true)
  return body.data
}
async function login(page: Page, username = 'frontend_admin') {
  await page.goto('/login')
  await page.getByLabel('Tên đăng nhập', { exact: true }).fill(username)
  await page.getByLabel('Mật khẩu', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page.getByRole('main')).toBeVisible()
  await expect(page.getByRole('heading', { level: 1 })).not.toHaveText('Chào mừng trở lại')
}
test.beforeAll(async ({ request }) => {
  adminToken = (await call(request, '/auth/login', { username: 'frontend_admin', password }, ''))
    .accessToken
  for (const role of ['MANAGER', 'ACCOUNTANT', 'TECHNICIAN'])
    users[role] = await call(request, '/users', {
      username: `${role.toLowerCase()}_${runId}`,
      password,
      role,
    })
  apartmentId = await call(request, '/apartments', {
    apartmentNumber,
    floor: 12,
    block: 'A',
    area: 78.5,
    username: residentName,
    password,
  })
  const now = new Date(),
    month = now.getMonth() + 1,
    year = now.getFullYear(),
    today = now.toLocaleDateString('en-CA')
  await call(request, '/admin-accountant/invoices', {
    apartmentNumber,
    month,
    year,
    managementFee: 1200000,
    waterFee: 180000,
    electricityFee: 620000,
    parkingFee: 150000,
    otherFee: 0,
    dueDate: `${year}-${String(month).padStart(2, '0')}-28`,
  })
  const invoice = (await call(request, `/invoices?apartmentId=${apartmentId}`, undefined))
    .content[0]
  invoiceId = invoice.id
  invoiceNumber = invoice.invoiceNumber
  deviceId = await call(request, '/devices', {
    deviceCode: `TM-${runId}`,
    deviceName: 'Thang máy A01',
    deviceType: 'Thang máy',
    location: 'Sảnh A · Tầng 1',
    status: 'ACTIVE',
    installationDate: '2025-01-01',
    warrantyExpiry: today,
    maintenanceCycleDays: 30,
    lastMaintenanceDate: '2025-01-01',
  })
  // Create endpoints for newer modules return response DTOs rather than UUIDs.
  if (typeof deviceId !== 'string') deviceId = (deviceId as { id: string }).id
  const technicians = await call(request, '/maintenances/technicians')
  const maintenance = await call(request, '/maintenances', {
    deviceId,
    description: 'Kiểm tra an toàn thang máy định kỳ',
    scheduledDate: today,
    technicianId: technicians.find(
      (t: { username: string }) => t.username === `technician_${runId}`,
    ).id,
    maintenanceType: 'Định kỳ',
    notes: 'Kiểm tra bảng điều khiển và cửa tầng.',
  })
  maintenanceId = typeof maintenance === 'string' ? maintenance : maintenance.id
  await call(request, '/notifications', {
    title: 'Chào mừng cư dân Hưng Thịnh',
    content:
      'BQL kính chúc cư dân một ngày tốt lành. Vui lòng cập nhật thông tin liên hệ để nhận thông báo.',
    targetType: 'ALL',
    priority: 'NORMAL',
  })
  await call(request, '/events', {
    title: 'Họp cư dân định kỳ',
    description: 'Cùng trao đổi về chất lượng dịch vụ và kế hoạch hoạt động cộng đồng.',
    startTime: today + 'T18:30:00',
    endTime: today + 'T20:00:00',
    location: 'Phòng sinh hoạt cộng đồng · Tầng 2',
    eventType: 'Họp cư dân',
    isPublic: true,
  })
  const vote = await call(request, '/votes', {
    title: 'Lựa chọn hoạt động cuối tuần',
    description: 'Mời cư dân đóng góp ý kiến để BQL tổ chức hoạt động phù hợp.',
    startDate: '2020-01-01T00:00:00',
    endDate: '2030-12-31T23:59:00',
    voteType: 'SINGLE_CHOICE',
    options: ['Ngày hội thể thao', 'Chợ phiên xanh'],
  })
  voteId = typeof vote === 'string' ? vote : vote.id
  await call(request, `/votes/${voteId}/status`, { status: 'ACTIVE' }, adminToken, 'PATCH')
  const residentToken = (
    await call(request, '/auth/login', { username: residentName, password }, '')
  ).accessToken
  await call(
    request,
    '/feedbacks',
    {
      apartmentNumber,
      title: 'Đèn hành lang cần được kiểm tra',
      content: 'Đèn hành lang tầng 12 nhấp nháy vào buổi tối, mong BQL kiểm tra giúp.',
      category: 'MAINTENANCE',
    },
    residentToken,
  )
})
test('ADMIN opens every module using real API responses', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await login(page)
  for (const path of [
    '/',
    '/apartments',
    `/apartments/${apartmentId}`,
    '/residents',
    '/users',
    '/invoices',
    `/invoices/${invoiceId}`,
    '/financial',
    '/devices',
    `/devices/${deviceId}`,
    '/devices/alerts',
    '/maintenance',
    `/maintenance/${maintenanceId}`,
    '/feedback',
    '/notifications',
    '/notifications/new',
    '/events',
    '/votes',
    `/votes/${voteId}`,
    '/profile',
  ]) {
    await page.goto(path)
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
    await expect(page.getByText('Đang tải dữ liệu…', { exact: true })).toHaveCount(0)
    await expect(page.getByText('Không thể tải dữ liệu', { exact: true })).toHaveCount(0)
    await expect(page.getByText('Không thể hiển thị trang', { exact: true })).toHaveCount(0)
  }
  expect(errors).toEqual([])
})
test('ACCOUNTANT records partial and final payments through the UI', async ({ page, request }) => {
  await login(page, `accountant_${runId}`)
  await page.goto(`/invoices/${invoiceId}`)
  for (const amount of [500000, 1650000]) {
    await page.getByRole('button', { name: 'Ghi nhận khoản thu' }).click()
    const dialog = page.getByRole('dialog')
    await dialog.getByLabel('Số tiền thực nhận (đ)').fill('0')
    await dialog.getByRole('button', { name: 'Xác nhận đã nhận tiền' }).click()
    await expect(dialog.getByText('Giá trị tối thiểu 0.01.')).toBeVisible()
    await dialog.getByLabel('Số tiền thực nhận (đ)').fill(String(amount))
    await dialog.getByLabel('Mã giao dịch', { exact: true }).fill(`TX-${runId}-${amount}`)
    await dialog.getByRole('button', { name: 'Xác nhận đã nhận tiền' }).click()
    await expect(dialog).toBeHidden()
  }
  const detail = await call(request, `/invoices/${invoiceId}`)
  expect(detail.status).toBe('PAID')
  expect(detail.paidAmount).toBe(2150000)
  expect(detail.outstandingAmount).toBe(0)
  expect(detail.payments).toHaveLength(2)
  expect(detail.payments[0].paymentCode).toBeTruthy()
  expect(detail.payments[0].invoiceNumber).toBe(invoiceNumber)
})
test('RESIDENT mobile has scoped invoices, sends feedback and confirms selected ballot', async ({
  page,
  request,
}) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await login(page, residentName)
  await expect(page.getByText(apartmentNumber, { exact: true }).first()).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await page.goto('/feedback?create=1')
  const form = page.getByRole('dialog')
  await expect(form).toBeVisible()
  await form.getByLabel('Danh mục').selectOption('SUGGESTION')
  await form.getByLabel('Tiêu đề').fill('Đề xuất thêm cây xanh')
  await form
    .getByLabel('Nội dung chi tiết')
    .fill('Đề xuất bổ sung cây xanh tại sảnh A để tạo không gian thoáng mát.')
  await form.getByRole('button', { name: 'Gửi phản ánh', exact: true }).click()
  await expect(form).toBeHidden()
  const resultsCalls: string[] = []
  page.on('request', (req) => {
    if (req.url().includes('/results')) resultsCalls.push(req.url())
  })
  await page.goto(`/votes/${voteId}`)
  await page.getByRole('radio', { name: 'Chợ phiên xanh' }).check()
  await page.getByRole('button', { name: 'Tiếp tục' }).click()
  const confirm = page.getByRole('alertdialog')
  await expect(confirm).toContainText('Chợ phiên xanh')
  await confirm.getByRole('button', { name: 'Xác nhận bỏ phiếu' }).click()
  await expect(page.getByText('Phiếu của bạn đã được ghi nhận', { exact: true })).toBeVisible()
  expect(resultsCalls).toEqual([])
  const results = await call(request, `/votes/${voteId}/results`)
  expect(results.totalBallots).toBe(1)
  expect(
    results.options.find((o: { optionText: string }) => o.optionText === 'Chợ phiên xanh')
      .voteCount,
  ).toBe(1)
  await page.goto('/financial')
  await expect(page.getByText('Bạn không có quyền truy cập', { exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
})
test('TECHNICIAN starts and completes assigned maintenance with cost', async ({
  page,
  request,
}) => {
  const period = { month: new Date().getMonth() + 1, year: new Date().getFullYear() }
  const before = await call(request, '/admin-accountant/financial/monthly', period)
  await login(page, `technician_${runId}`)
  await page.goto(`/maintenance/${maintenanceId}`)
  await page.getByRole('button', { name: /Bắt đầu/ }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Xác nhận', exact: true }).click()
  await page.getByRole('button', { name: /Hoàn thành/ }).click()
  const dialog = page.getByRole('dialog')
  await dialog.getByLabel(/Chi phí/).fill('350000')
  await dialog.getByRole('button', { name: 'Lưu thay đổi' }).click()
  await expect(dialog).toBeHidden()
  const detail = await call(request, `/maintenances/${maintenanceId}`)
  expect(detail.status).toBe('COMPLETED')
  expect(detail.cost).toBe(350000)
  const after = await call(request, '/admin-accountant/financial/monthly', period)
  expect(after.maintenanceExpense - before.maintenanceExpense).toBe(350000)
})
test('ADMIN creates, filters, edits and deletes a device through the UI', async ({ page }) => {
  await login(page)
  await page.goto('/devices')
  await page.getByRole('button', { name: /Thêm thiết bị/ }).click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('textbox', { name: 'Tên thiết bị', exact: true }).fill(`Bơm thử ${runId}`)
  await dialog.getByRole('textbox', { name: 'Mã thiết bị', exact: true }).fill(`PUMP-${runId}`)
  await dialog.getByRole('combobox', { name: 'Trạng thái', exact: true }).selectOption('ACTIVE')
  await dialog.getByRole('button', { name: /Lưu|Tạo|Thêm/ }).click()
  await expect(dialog).toBeHidden()
  await page.getByRole('link', { name: new RegExp(`Bơm thử ${runId}`) }).click()
  await page.getByRole('button', { name: 'Chỉnh sửa', exact: true }).click()
  await dialog
    .getByRole('textbox', { name: 'Tên thiết bị', exact: true })
    .fill(`Bơm cập nhật ${runId}`)
  await dialog.getByRole('button', { name: 'Lưu thay đổi' }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText(`Bơm cập nhật ${runId}`)
  await page.getByRole('button', { name: 'Xóa', exact: true }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Xác nhận', exact: true }).click()
  await expect(page).toHaveURL(/\/devices$/)
  await expect(page.getByRole('link', { name: `Bơm cập nhật ${runId}`, exact: true })).toHaveCount(
    0,
  )
})
test('MANAGER has operational pages but no financial report or user-write actions', async ({
  page,
}) => {
  await login(page, `manager_${runId}`)
  await page.goto('/users')
  await expect(page.getByRole('heading', { name: 'Tài khoản', exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: /Thêm tài khoản/ })).toHaveCount(0)
  await page.goto('/financial')
  await expect(page.getByText('Bạn không có quyền truy cập', { exact: true })).toBeVisible()
})
