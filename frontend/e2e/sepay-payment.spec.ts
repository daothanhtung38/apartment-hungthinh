import { expect, test, type Page } from '@playwright/test'
import type { Invoice, InvoiceDetail } from '../src/lib/types'

async function paymentFixture(page: Page, mode: 'ready' | 'disabled' | 'cancelled' = 'ready') {
  const state = { paid: 0, qrAmounts: [] as number[], forbiddenCalls: [] as string[] }
  const invoice: Invoice = {
    id: 'sepay-invoice',
    invoiceNumber: 'HD601',
    ownerName: null,
    apartmentNumber: '601',
    month: 12,
    year: 2026,
    managementFee: 1000000,
    waterFee: 0,
    electricityFee: 0,
    parkingFee: 0,
    otherFee: 0,
    totalAmount: 1000000,
    dueDate: '2027-01-01',
    status: mode === 'cancelled' ? 'CANCELLED' : 'PENDING',
  }
  const detail = (): InvoiceDetail => ({
    invoice: { ...invoice, status: state.paid >= 1000000 ? 'PAID' : invoice.status },
    status: state.paid >= 1000000 ? 'PAID' : invoice.status,
    paidAmount: state.paid,
    outstandingAmount: mode === 'cancelled' ? 0 : 1000000 - state.paid,
    payments: state.paid
      ? [
          {
            id: 'sepay-receipt',
            paymentCode: 'SP101',
            invoiceNumber: 'HD601',
            apartmentNumber: '601',
            amount: state.paid,
            paymentDate: '2026-12-28T12:30:00',
            paymentMethod: 'BANK_TRANSFER',
            transactionId: 'SEPAY:101',
            notes: 'SePay tự động xác nhận',
          },
        ]
      : [],
  })
  await page.route('https://vietqr.app/**', (route) =>
    route.fulfill({
      contentType: 'image/svg+xml',
      body: '<svg xmlns="http://www.w3.org/2000/svg" width="320" height="320"><rect width="320" height="320" fill="white"/></svg>',
    }),
  )
  await page.route('**/api/**', async (route) => {
    const request = route.request(),
      path = new URL(request.url()).pathname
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
            id: 'test-resident',
            username: 'test_resident',
            role: 'RESIDENT',
            apartments: [{ id: 'test-apartment', apartmentNumber: '601', block: '2', floor: 6 }],
          },
        },
      })
    if (path === '/api/invoices/sepay-invoice')
      return route.fulfill({ json: { status: true, data: detail() } })
    if (path === '/api/invoices/HD601/sepay/qr' && request.method() === 'POST') {
      const payload = request.postDataJSON()
      expect(Object.keys(payload)).toEqual(['amount'])
      state.qrAmounts.push(payload.amount)
      if (mode === 'disabled')
        return route.fulfill({
          status: 400,
          json: {
            status: false,
            userMessage:
              'Thanh toán SePay chưa được cấu hình. Vui lòng liên hệ BQL để được hướng dẫn thanh toán.',
          },
        })
      return route.fulfill({
        json: {
          status: true,
          data: {
            provider: 'SEPAY',
            invoiceNumber: 'HD601',
            bankCode: 'Vietcombank',
            accountNumber: '123456789',
            accountName: 'TEST BUILDING',
            amount: payload.amount,
            transferContent: 'HT1234567890123456',
            qrImageUrl: 'https://vietqr.app/img?acc=123456789&bank=Vietcombank',
          },
        },
      })
    }
    if (request.method() === 'POST') state.forbiddenCalls.push(path)
    if (path === '/api/invoices')
      return route.fulfill({
        json: {
          status: true,
          data: { content: [invoice], totalElements: 1, totalPages: 1, number: 0, size: 12 },
        },
      })
    if (['/api/events', '/api/votes', '/api/feedbacks', '/api/notifications/me'].includes(path))
      return route.fulfill({ json: { status: true, data: [] } })
    if (path === '/api/apartments/test-apartment')
      return route.fulfill({
        json: {
          status: true,
          data: { id: 'test-apartment', apartmentNumber: '601', block: '2', floor: 6 },
        },
      })
    return route.fulfill({ status: 404, json: { status: false } })
  })
  await page.goto('/login')
  await page.getByLabel('Tên đăng nhập', { exact: true }).fill('test_resident')
  await page.getByLabel('Mật khẩu', { exact: true }).fill('TestPassword123!')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page).not.toHaveURL(/\/login$/)
  return state
}

test('resident creates SePay QR and sees partial then full payment only after server confirmation', async ({
  page,
}) => {
  test.setTimeout(45000)
  const state = await paymentFixture(page)
  await page.goto('/invoices/sepay-invoice')
  await page.getByRole('link', { name: 'Thanh toán qua SePay', exact: true }).click()
  await expect(
    page.getByRole('heading', { name: 'Thanh toán hóa đơn qua SePay', exact: true }),
  ).toBeVisible()
  await expect(page.getByText('HT1234567890123456', { exact: true })).toBeVisible()
  await expect(page.getByText('Chờ SePay xác nhận', { exact: true })).toBeVisible()
  await expect(page.getByText('Thanh toán thành công', { exact: true })).toHaveCount(0)
  await page.getByLabel('Số tiền chuyển khoản (đ)', { exact: true }).fill('400000')
  await page.getByRole('button', { name: 'Cập nhật mã', exact: true }).click()
  await expect.poll(() => state.qrAmounts.at(-1)).toBe(400000)
  expect(state.paid).toBe(0)
  state.paid = 400000
  await expect(page.getByText('Đã ghi nhận thanh toán một phần', { exact: true })).toBeVisible({
    timeout: 10000,
  })
  await expect(page.getByLabel('Số tiền chuyển khoản (đ)', { exact: true })).toHaveValue('600000')
  await expect.poll(() => state.qrAmounts.at(-1)).toBe(600000)
  state.paid = 1000000
  await expect(page.getByText('Thanh toán thành công', { exact: true })).toBeVisible({
    timeout: 10000,
  })
  await expect(
    page.getByRole('img', { name: 'Mã SePay cho hóa đơn HD601', exact: true }),
  ).toHaveCount(0)
  await page.getByRole('link', { name: 'Xem chi tiết hóa đơn', exact: true }).click()
  await expect(page.getByRole('row').filter({ hasText: 'SP101' })).toContainText('SEPAY:101')
  await expect(page.getByRole('button', { name: 'Ghi nhận khoản thu', exact: true })).toHaveCount(0)
  expect(state.forbiddenCalls).toEqual([])
})

test('unconfigured SePay shows setup message without pretending payment is pending or successful', async ({
  page,
}) => {
  const state = await paymentFixture(page, 'disabled')
  await page.goto('/invoices/sepay-invoice/qr')
  await expect(page.getByText(/Thanh toán SePay chưa được cấu hình/)).toBeVisible()
  await expect(page.getByText('Chờ SePay xác nhận', { exact: true })).toHaveCount(0)
  await expect(page.getByText('Thanh toán thành công', { exact: true })).toHaveCount(0)
  expect(state.paid).toBe(0)
  expect(state.forbiddenCalls).toEqual([])
})

test('cancelled invoice never requests a SePay QR', async ({ page }) => {
  const state = await paymentFixture(page, 'cancelled')
  await page.goto('/invoices/sepay-invoice/qr')
  await expect(
    page.getByText('Hóa đơn đã bị hủy. Vui lòng không chuyển tiền cho hóa đơn này.', {
      exact: true,
    }),
  ).toBeVisible()
  expect(state.qrAmounts).toEqual([])
  await expect(page.getByText('Thanh toán thành công', { exact: true })).toHaveCount(0)
})
