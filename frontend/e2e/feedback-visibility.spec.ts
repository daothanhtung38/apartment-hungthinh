import { expect, test, type Page } from '@playwright/test'
import type { Feedback } from '../src/lib/types'

function submittedFeedback(id = 'test-feedback'): Feedback {
  return {
    id,
    title: 'Rò nước phòng bếp',
    content: 'Nhờ BQL kiểm tra đường ống nước giúp tôi.',
    apartmentNumber: '601',
    block: '2',
    residentId: 'test-resident',
    residentUsername: 'test_resident',
    category: 'MAINTENANCE',
    categoryDisplay: 'Bảo trì',
    status: 'PENDING',
    statusDisplay: 'Chờ xử lý',
    response: null,
    assignedToId: null,
    assignedToUsername: null,
    createTime: '2026-12-28T11:00:00',
    lastModifiedTime: '2026-12-28T11:00:00',
  }
}

async function fixture(page: Page, role: 'RESIDENT' | 'ADMIN', failFirstSubmit = false) {
  const records: Feedback[] = []
  const submissions: Record<string, unknown>[] = []
  await page.route('**/api/**', async (route) => {
    const request = route.request(),
      url = new URL(request.url()),
      path = url.pathname
    if (path === '/api/auth/login' || path === '/api/auth/refresh-token')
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
          data: {
            id: role === 'RESIDENT' ? 'test-resident' : 'test-admin',
            username: role === 'RESIDENT' ? 'test_resident' : 'test_admin',
            role,
            apartments:
              role === 'RESIDENT'
                ? [{ id: 'test-apartment', apartmentNumber: '601', block: '2', floor: 6 }]
                : [],
          },
        },
      })
    if (path === '/api/feedbacks' && request.method() === 'POST') {
      submissions.push(request.postDataJSON())
      if (failFirstSubmit && submissions.length === 1)
        return route.fulfill({
          status: 500,
          json: { status: false, userMessage: 'Chưa gửi được phản ánh, vui lòng thử lại.' },
        })
      records.push(submittedFeedback())
      return route.fulfill({ json: { status: true, data: records[0].id } })
    }
    if (path === '/api/feedbacks')
      return route.fulfill({
        json: {
          status: true,
          data: records.filter((item) => {
            return (
              (!url.searchParams.get('status') || item.status === url.searchParams.get('status')) &&
              (!url.searchParams.get('category') ||
                item.category === url.searchParams.get('category')) &&
              (!url.searchParams.get('fromDate') ||
                item.createTime >= url.searchParams.get('fromDate')!)
            )
          }),
        },
      })
    if (path === '/api/feedbacks/test-feedback')
      return route.fulfill({ json: { status: true, data: records[0] } })
    if (['/api/notifications/me', '/api/events', '/api/votes'].includes(path))
      return route.fulfill({ json: { status: true, data: [] } })
    return route.fulfill({ status: 404, json: { status: false } })
  })
  await page.goto('/login')
  await page
    .getByLabel('Tên đăng nhập', { exact: true })
    .fill(role === 'RESIDENT' ? 'test_resident' : 'test_admin')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('TestPassword123!')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page).not.toHaveURL(/\/login$/)
  return { records, submissions }
}

test('resident sees their submission despite old filters and receives progress updates', async ({
  page,
}) => {
  test.setTimeout(45000)
  const { records, submissions } = await fixture(page, 'RESIDENT', true)
  await page.goto(
    '/feedback?create=1&status=CLOSED&category=COMPLAINT&fromDate=2030-01-01&q=khong-trung&page=4',
  )
  const dialog = page.getByRole('dialog')
  await expect(dialog).toBeVisible()
  await dialog.getByRole('combobox', { name: 'Danh mục', exact: true }).selectOption('MAINTENANCE')
  await dialog.getByRole('textbox', { name: 'Tiêu đề', exact: true }).fill('Rò nước phòng bếp')
  await dialog
    .getByRole('textbox', { name: 'Nội dung chi tiết', exact: true })
    .fill('Nhờ BQL kiểm tra đường ống nước giúp tôi.')
  await dialog.getByRole('button', { name: 'Gửi phản ánh', exact: true }).click()
  await expect(dialog.getByRole('alert')).toContainText('Chưa gửi được phản ánh')
  expect(records).toHaveLength(0)
  await expect(dialog.getByRole('textbox', { name: 'Tiêu đề', exact: true })).toHaveValue(
    'Rò nước phòng bếp',
  )
  await dialog.getByRole('button', { name: 'Gửi phản ánh', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  await expect(page).toHaveURL(/\/feedback$/)
  await expect(page.getByRole('row').filter({ hasText: 'Rò nước phòng bếp' })).toContainText(
    'Chưa phân công',
  )
  expect(submissions[1]).toEqual({
    apartmentNumber: '601',
    category: 'MAINTENANCE',
    title: 'Rò nước phòng bếp',
    content: 'Nhờ BQL kiểm tra đường ống nước giúp tôi.',
  })
  await page.getByRole('link', { name: /^Rò nước phòng bếp/ }).click()
  await expect(page.getByRole('heading', { name: 'Rò nước phòng bếp', exact: true })).toBeVisible()
  records[0] = {
    ...records[0],
    status: 'RESOLVED',
    statusDisplay: 'Đã xử lý',
    response: 'Đường ống đã được sửa.',
    assignedToId: 'test-tech',
    assignedToUsername: 'ky_thuat',
  }
  await expect(page.getByText('Đường ống đã được sửa.', { exact: true })).toBeVisible({
    timeout: 20000,
  })
  await expect(
    page.getByRole('button', { name: 'Xác nhận đóng phản ánh', exact: true }),
  ).toBeVisible()
})

test('admin receives new resident submissions automatically and can refresh the list', async ({
  page,
}) => {
  test.setTimeout(45000)
  const { records } = await fixture(page, 'ADMIN')
  await page.goto('/feedback')
  await expect(page.getByRole('heading', { name: 'Phản ánh cư dân', exact: true })).toBeVisible()
  await expect(page.getByRole('link', { name: /^Rò nước phòng bếp/ })).toHaveCount(0)
  records.push(submittedFeedback())
  await expect(page.getByRole('link', { name: /^Rò nước phòng bếp/ })).toBeVisible({
    timeout: 20000,
  })
  records.push({ ...submittedFeedback('another-feedback'), title: 'Phản ánh sau khi làm mới' })
  await page.getByRole('button', { name: 'Làm mới', exact: true }).click()
  await expect(page.getByRole('link', { name: /^Phản ánh sau khi làm mới/ })).toBeVisible()
})
