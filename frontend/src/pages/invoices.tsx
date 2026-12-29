import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api } from '../lib/api'
import { accountants } from '../lib/permissions'
import { exportInvoice } from './operations'
import { date, money, options } from '../lib/format'
import { useListParams } from '../lib/hooks'
import { useApartment, useMe } from '../components/layout'
import {
  Badge,
  Button,
  Card,
  Confirm,
  DataTable,
  DetailList,
  FormModal,
  Icon,
  LinkButton,
  Notice,
  PageHeader,
  Pagination,
  QueryState,
  type Field,
} from '../components/ui'
import type { Invoice, InvoiceDetail, Page, SePayQr } from '../lib/types'
const fees: Field[] = [
  ['managementFee', 'Phí quản lý'],
  ['waterFee', 'Tiền nước'],
  ['electricityFee', 'Tiền điện'],
  ['parkingFee', 'Phí gửi xe'],
  ['otherFee', 'Phí khác'],
].map(([name, label]) => ({
  name,
  label: `${label} (đ)`,
  type: 'number',
  min: 0,
  step: '0.01',
  required: true,
}))
const feeDefaults = Object.fromEntries(fees.map((f) => [f.name, 0]))
export function InvoicesPage() {
  const me = useMe(),
    apartment = useApartment(),
    state = useListParams('year,desc'),
    [creating, setCreating] = useState<'single' | 'bulk' | null>(null),
    qc = useQueryClient()
  const params = {
    q: state.q,
    page: state.page,
    size: state.size,
    sort: state.sort,
    status: state.search.get('status') || undefined,
    month: state.search.get('month') || undefined,
    year: state.search.get('year') || undefined,
    apartmentId: me.role === 'RESIDENT' ? apartment?.id : undefined,
  }
  const query = useQuery({
    queryKey: ['invoices', params],
    queryFn: ({ signal }) => api<Page<Invoice>>('/invoices', { params, signal }),
    enabled: me.role !== 'RESIDENT' || !!apartment,
  })
  return (
    <>
      <PageHeader
        title={me.role === 'RESIDENT' ? 'Hóa đơn của tôi' : 'Hóa đơn & thu phí'}
        description={
          me.role === 'RESIDENT'
            ? 'Các khoản phí và lịch sử thanh toán của căn hộ được liên kết.'
            : 'Theo dõi kỳ thu, chi tiết khoản phí và xác nhận thanh toán nhiều đợt.'
        }
      >
        {accountants.includes(me.role) && (
          <>
            <Button variant="secondary" onClick={() => setCreating('bulk')}>
              Tạo hàng loạt
            </Button>
            <Button onClick={() => setCreating('single')}>
              <Icon name="plus" tone="white" />
              Tạo hóa đơn
            </Button>
          </>
        )}
      </PageHeader>
      {me.role === 'RESIDENT' && !apartment ? (
        <Notice title="Chưa liên kết căn hộ">
          Liên hệ BQL để xác minh và liên kết tài khoản trước khi xem hóa đơn.
        </Notice>
      ) : (
        <>
          <div className="filters">
            <input
              type="search"
              aria-label="Tìm hóa đơn"
              placeholder="Tìm mã hóa đơn, căn hộ…"
              value={state.q}
              onChange={(e) => state.set('q', e.target.value)}
            />
            <select
              aria-label="Trạng thái hóa đơn"
              value={params.status || ''}
              onChange={(e) => state.set('status', e.target.value)}
            >
              <option value="">Tất cả trạng thái</option>
              {options(['PENDING', 'PAID', 'OVERDUE', 'CANCELLED']).map((o) => (
                <option value={o.value} key={o.value}>
                  {o.value === 'PENDING' ? 'Chờ thanh toán' : o.label}
                </option>
              ))}
            </select>
            <select
              aria-label="Tháng"
              value={params.month || ''}
              onChange={(e) => state.set('month', e.target.value)}
            >
              <option value="">Tất cả tháng</option>
              {Array.from({ length: 12 }, (_, i) => (
                <option key={i + 1} value={i + 1}>
                  Tháng {i + 1}
                </option>
              ))}
            </select>
            <input
              aria-label="Năm"
              type="number"
              placeholder="Năm"
              min={1900}
              max={9999}
              value={params.year || ''}
              onChange={(e) => state.set('year', e.target.value)}
            />
          </div>
          <Card className="card-flush">
            <QueryState query={query}>
              <DataTable
                rows={query.data?.content || []}
                caption="Danh sách hóa đơn"
                getKey={(r) => r.id}
                sort={state.sort}
                onSort={(s) => state.set('sort', s)}
                columns={[
                  {
                    key: 'code',
                    title: 'Mã hóa đơn / Kỳ thu',
                    sort: 'invoiceNumber',
                    render: (r) => (
                      <Link to={`/invoices/${r.id}`} className="cell-title">
                        {r.invoiceNumber}
                        <div className="cell-subtitle">
                          Phí dịch vụ tháng {r.month}/{r.year}
                        </div>
                      </Link>
                    ),
                  },
                  {
                    key: 'apartment',
                    title: 'Căn hộ',
                    render: (r) => r.apartmentNumber,
                  },
                  {
                    key: 'amount',
                    title: 'Tổng phí',
                    sort: 'totalAmount',
                    render: (r) => money(r.totalAmount),
                  },
                  {
                    key: 'due',
                    title: 'Hạn thanh toán',
                    sort: 'dueDate',
                    render: (r) => date(r.dueDate),
                  },
                  {
                    key: 'status',
                    title: 'Trạng thái',
                    render: (r) => (
                      <Badge
                        value={r.status}
                        label={r.status === 'PENDING' ? 'Chờ thanh toán' : undefined}
                      />
                    ),
                  },
                  {
                    key: 'detail',
                    title: 'Thao tác',
                    render: (r) => (
                      <Link className="table-link" to={`/invoices/${r.id}`}>
                        Xem chi tiết →
                      </Link>
                    ),
                  },
                ]}
              />
              <Pagination
                page={state.page}
                size={state.size}
                total={query.data?.totalElements || 0}
                totalPages={query.data?.totalPages || 0}
                onChange={(p) => state.set('page', p)}
              />
            </QueryState>
          </Card>
        </>
      )}
      {creating && (
        <FormModal
          title={creating === 'single' ? 'Tạo hóa đơn' : 'Tạo hóa đơn hàng loạt'}
          description={
            creating === 'bulk'
              ? 'Phát hành hóa đơn cho tất cả căn hộ trong kỳ với các khoản phí dưới đây. Kiểm tra kỹ trước khi tạo.'
              : 'Một căn hộ chỉ có một hóa đơn trong cùng kỳ tháng/năm.'
          }
          submitLabel={creating === 'bulk' ? 'Phát hành hàng loạt' : 'Tạo hóa đơn'}
          onClose={() => setCreating(null)}
          defaults={{
            ...feeDefaults,
            month: new Date().getMonth() + 1,
            year: new Date().getFullYear(),
          }}
          fields={[
            ...(creating === 'single'
              ? [
                  {
                    name: 'apartmentNumber',
                    label: 'Số căn hộ',
                    required: true,
                    placeholder: 'Ví dụ A-1208',
                  } as Field,
                ]
              : []),
            {
              name: 'month',
              label: 'Tháng',
              type: 'number',
              required: true,
              min: 1,
              max: 12,
              step: '1',
            },
            {
              name: 'year',
              label: 'Năm',
              type: 'number',
              required: true,
              min: 1900,
              max: 9999,
              step: '1',
            },
            ...fees,
            { name: 'dueDate', label: 'Hạn thanh toán', type: 'date' },
          ]}
          onSubmit={async (data) => {
            await api(`/admin-accountant/invoices${creating === 'bulk' ? '/bulk' : ''}`, {
              method: 'POST',
              data,
            })
            await qc.invalidateQueries({ queryKey: ['invoices'] })
            await qc.invalidateQueries({ queryKey: ['financial'] })
            toast.success('Đã tạo hóa đơn.')
          }}
        />
      )}
    </>
  )
}
export function InvoiceDetailPage({ qr = false }: { qr?: boolean }) {
  const { id } = useParams(),
    me = useMe(),
    navigate = useNavigate(),
    qc = useQueryClient(),
    [action, setAction] = useState('')
  const query = useQuery<InvoiceDetail>({
      queryKey: ['invoices', 'detail', id],
      enabled: !qr,
      staleTime: 0,
      refetchOnWindowFocus: true,
      refetchInterval: (query) =>
        query.state.data && ['PAID', 'CANCELLED'].includes(query.state.data.status) ? false : 5000,
      queryFn: ({ signal }) => api<InvoiceDetail>(`/invoices/${id}`, { signal }),
    }),
    data = query.data,
    invoice = data?.invoice,
    write = accountants.includes(me.role)
  const refresh = async () => {
    await qc.invalidateQueries({ queryKey: ['invoices'] })
    await qc.invalidateQueries({ queryKey: ['financial'] })
    await qc.invalidateQueries({ queryKey: ['overview'] })
  }
  if (qr) return <InvoiceQr id={id!} />
  return (
    <>
      <PageHeader
        title={invoice ? `Hóa đơn tháng ${invoice.month}/${invoice.year}` : 'Chi tiết hóa đơn'}
        description={
          invoice
            ? `${invoice.invoiceNumber} · ${invoice.apartmentNumber} · Hạn ${date(invoice.dueDate)}`
            : ''
        }
        back="/invoices"
      >
        {invoice && (
          <Button
            variant="secondary"
            onClick={() =>
              void exportInvoice(invoice.id).catch(() => toast.error('Không thể xuất hóa đơn.'))
            }
          >
            Xuất Excel
          </Button>
        )}
        {write && data && data.paidAmount === 0 && !['PAID', 'CANCELLED'].includes(data.status) && (
          <>
            <Button variant="secondary" onClick={() => setAction('edit')}>
              Chỉnh sửa
            </Button>
            <Button variant="ghost" onClick={() => setAction('cancel')}>
              Hủy hóa đơn
            </Button>
          </>
        )}
      </PageHeader>
      <QueryState query={query}>
        {data && invoice && (
          <div className="stack">
            <div className="flex gap-3 items-center">
              <Badge
                value={data.status}
                label={data.status === 'PENDING' ? 'Chờ thanh toán' : undefined}
              />
              {data.paidAmount > 0 && data.outstandingAmount > 0 && (
                <p className="text-muted">Đã thanh toán một phần</p>
              )}
            </div>
            <div className="detail-grid">
              <Card>
                <h2>Chi tiết các khoản phí</h2>
                <p className="text-muted mt-2">Căn hộ {invoice.apartmentNumber}</p>
                <DetailList
                  items={fees.map((f) => [
                    f.label.replace(' (đ)', ''),
                    money(invoice[f.name as keyof Invoice] as number),
                  ])}
                />
                <div className="border-t border-line mt-6 pt-5 flex justify-between items-center">
                  <strong>Tổng phí</strong>
                  <strong className="text-2xl">{money(invoice.totalAmount)}</strong>
                </div>
              </Card>
              <Card>
                <h2>Tổng quan thanh toán</h2>
                <DetailList
                  items={[
                    ['Đã ghi nhận thu', money(data.paidAmount)],
                    ['Còn phải trả', money(data.outstandingAmount)],
                  ]}
                />
                <div className="border-t border-line mt-6 pt-5">
                  <p className="money-highlight">{money(data.outstandingAmount)}</p>
                  <p className="text-muted text-sm mt-2 mb-6">Số dư cần thanh toán</p>
                  {data.outstandingAmount > 0 && data.status !== 'CANCELLED' && (
                    <div className="stack">
                      {write && (
                        <Button onClick={() => setAction('payment')}>
                          <Icon name="plus" tone="white" />
                          Ghi nhận khoản thu
                        </Button>
                      )}
                      <LinkButton
                        to={`/invoices/${id}/qr`}
                        variant={write ? 'secondary' : 'primary'}
                      >
                        Thanh toán qua SePay
                      </LinkButton>
                    </div>
                  )}
                </div>
              </Card>
            </div>
            <Card>
              <h2 className="mb-5">Lịch sử ghi nhận thu</h2>
              <DataTable
                rows={data.payments}
                getKey={(r) => r.id}
                caption="Lịch sử thanh toán"
                columns={[
                  {
                    key: 'date',
                    title: 'Ngày thanh toán',
                    render: (r) => date(r.paymentDate, true),
                  },
                  { key: 'code', title: 'Mã khoản thu', render: (r) => r.paymentCode },
                  {
                    key: 'method',
                    title: 'Phương thức',
                    render: (r) => options([r.paymentMethod])[0].label,
                  },
                  { key: 'tx', title: 'Mã giao dịch', render: (r) => r.transactionId || '—' },
                  {
                    key: 'amount',
                    title: 'Số tiền',
                    render: (r) => <strong>{money(r.amount)}</strong>,
                  },
                ]}
              />
            </Card>
            {data.paidAmount > 0 && (
              <Notice>Hóa đơn đã có khoản thu nên không thể sửa các khoản phí hoặc hủy.</Notice>
            )}
          </div>
        )}
      </QueryState>
      {invoice && action === 'edit' && (
        <FormModal
          title="Chỉnh sửa hóa đơn"
          fields={[...fees, { name: 'dueDate', label: 'Hạn thanh toán', type: 'date' }]}
          defaults={{
            ...Object.fromEntries(
              fees.map((f) => [f.name, invoice[f.name as keyof Invoice] as number]),
            ),
            dueDate: invoice.dueDate || '',
          }}
          onClose={() => setAction('')}
          onSubmit={async (values) => {
            await api(`/admin-accountant/invoices/${id}`, { method: 'PUT', data: values })
            await refresh()
            toast.success('Đã cập nhật hóa đơn.')
          }}
        />
      )}
      {invoice && action === 'cancel' && (
        <Confirm
          title="Hủy hóa đơn?"
          description={`Hóa đơn ${invoice.invoiceNumber} sẽ chuyển sang trạng thái Đã hủy. Chỉ áp dụng khi chưa có khoản thu.`}
          danger
          onClose={() => setAction('')}
          onConfirm={async () => {
            await api(`/invoices/${id}/cancel`, { method: 'PATCH' })
            await refresh()
            toast.success('Đã hủy hóa đơn.')
          }}
        />
      )}
      {invoice && data && action === 'payment' && (
        <FormModal
          title="Ghi nhận khoản thu"
          description="Chỉ xác nhận số tiền thực tế đã nhận. Các lần thanh toán được cộng dồn vào hóa đơn."
          submitLabel="Xác nhận đã nhận tiền"
          defaults={{ amount: data.outstandingAmount, paymentMethod: 'BANK_TRANSFER' }}
          onClose={() => setAction('')}
          fields={[
            {
              name: 'amount',
              label: 'Số tiền thực nhận (đ)',
              type: 'number',
              required: true,
              min: 0.01,
              max: data.outstandingAmount,
              step: '0.01',
            },
            {
              name: 'paymentMethod',
              label: 'Phương thức thanh toán',
              type: 'select',
              required: true,
              options: options(['CASH', 'BANK_TRANSFER', 'QR_CODE', 'E_WALLET']),
            },
            {
              name: 'transactionId',
              label: 'Mã giao dịch',
              helper: 'Bắt buộc khi thu qua ngân hàng, mã QR hoặc ví điện tử.',
              maxLength: 100,
              validate: (value, values) =>
                values.paymentMethod === 'CASH' ||
                !!String(value || '').trim() ||
                'Vui lòng nhập mã giao dịch ngân hàng hoặc ví.',
            },
            { name: 'notes', label: 'Ghi chú', type: 'textarea', wide: true },
          ]}
          onSubmit={async (values) => {
            await api(`/invoices/${encodeURIComponent(invoice.invoiceNumber)}/payments`, {
              method: 'POST',
              data: values,
            })
            await refresh()
            toast.success('Đã ghi nhận khoản thu.')
            navigate(`/invoices/${id}`)
          }}
        />
      )}
    </>
  )
}
function InvoiceQr({ id }: { id: string }) {
  const qc = useQueryClient()
  const previousPaid = useRef<number | undefined>(undefined)
  const query = useQuery<InvoiceDetail>({
    queryKey: ['invoices', 'detail', id],
    staleTime: 0,
    refetchOnWindowFocus: true,
    refetchInterval: (query) =>
      query.state.data && ['PAID', 'CANCELLED'].includes(query.state.data.status) ? false : 5000,
    queryFn: ({ signal }) => api<InvoiceDetail>(`/invoices/${id}`, { signal }),
  })
  const paidAmount = query.data?.paidAmount
  useEffect(() => {
    if (paidAmount === undefined) return
    if (previousPaid.current !== undefined && previousPaid.current !== paidAmount) {
      void qc.invalidateQueries({
        queryKey: ['invoices'],
        predicate: (query) => !['detail', 'sepay-qr'].includes(String(query.queryKey[1])),
      })
      void qc.invalidateQueries({ queryKey: ['financial'] })
      void qc.invalidateQueries({ queryKey: ['overview'] })
    }
    previousPaid.current = paidAmount
  }, [paidAmount, qc])
  return (
    <div className="payment-page">
      <PageHeader
        title="Thanh toán hóa đơn qua SePay"
        description="Quét QR bằng ứng dụng ngân hàng. Hóa đơn tự cập nhật khi SePay xác nhận tiền vào."
        back={`/invoices/${id}`}
      >
        <Button variant="secondary" pending={query.isFetching} onClick={() => void query.refetch()}>
          Kiểm tra thanh toán
        </Button>
      </PageHeader>
      <QueryState query={query}>
        {query.data && (
          <>
            <div
              aria-live="polite"
              className={
                query.data.paidAmount > 0 || ['PAID', 'CANCELLED'].includes(query.data.status)
                  ? 'mb-6'
                  : undefined
              }
            >
              {query.data.status === 'CANCELLED' ? (
                <Notice tone="warning">
                  Hóa đơn đã bị hủy. Vui lòng không chuyển tiền cho hóa đơn này.
                </Notice>
              ) : query.data.status === 'PAID' || query.data.outstandingAmount <= 0 ? (
                <Notice tone="success" title="Thanh toán thành công">
                  Hóa đơn đã được ghi nhận đủ {money(query.data.paidAmount)}. Bạn có thể xem khoản
                  thu trong chi tiết hóa đơn.
                </Notice>
              ) : query.data.paidAmount > 0 ? (
                <Notice tone="success" title="Đã ghi nhận thanh toán một phần">
                  Đã thu {money(query.data.paidAmount)} · Còn phải trả{' '}
                  {money(query.data.outstandingAmount)}.
                </Notice>
              ) : null}
            </div>
            <QrContent
              key={`${id}:${query.data.paidAmount}:${query.data.status}`}
              detail={query.data}
            />
          </>
        )}
      </QueryState>
    </div>
  )
}
function QrContent({ detail }: { detail: InvoiceDetail }) {
  const [amount, setAmount] = useState(String(detail.outstandingAmount)),
    [requested, setRequested] = useState(detail.outstandingAmount),
    [error, setError] = useState('')
  const possible = detail.outstandingAmount > 0 && detail.status !== 'CANCELLED'
  const query = useQuery({
    queryKey: ['invoices', 'sepay-qr', detail.invoice.invoiceNumber, requested],
    enabled: possible,
    queryFn: ({ signal }) =>
      api<SePayQr>(`/invoices/${encodeURIComponent(detail.invoice.invoiceNumber)}/sepay/qr`, {
        method: 'POST',
        signal,
        data: { amount: requested },
      }),
  })
  if (!possible)
    return <LinkButton to={`/invoices/${detail.invoice.id}`}>Xem chi tiết hóa đơn</LinkButton>
  return (
    <div className="payment-layout">
      <Card className="payment-qr-card">
        <div className="payment-card-heading">
          <div>
            <h2>Quét mã để thanh toán</h2>
            <p>Dùng ứng dụng ngân hàng của bạn</p>
          </div>
          <span className="payment-provider">SePay</span>
        </div>
        <QueryState query={query}>
          {query.data && (
            <div className="payment-code-area">
              <div className="payment-code-frame">
                {isSafeImage(query.data.qrImageUrl) ? (
                  <img
                    src={query.data.qrImageUrl}
                    alt={`Mã SePay cho hóa đơn ${detail.invoice.invoiceNumber}`}
                    width={272}
                    height={272}
                  />
                ) : (
                  <p role="alert">Không hiển thị được mã QR.</p>
                )}
              </div>
              <p className="payment-amount-label">Số tiền thanh toán</p>
              <p className="payment-amount">{money(query.data.amount)}</p>
              <span className="payment-automatic">
                <Icon name="shield" tone="primary" size={16} />
                Tự động ghi nhận khi tiền vào
              </span>
            </div>
          )}
        </QueryState>
        <form
          className="payment-amount-form"
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            const value = Number(amount)
            if (!Number.isSafeInteger(value) || value <= 0 || value > detail.outstandingAmount) {
              setError('Số tiền phải là VND nguyên dương và không vượt dư nợ.')
              return
            }
            setError('')
            if (value === requested) void query.refetch()
            setRequested(value)
          }}
        >
          <label htmlFor="qr-amount">Số tiền chuyển khoản (đ)</label>
          <div className="payment-amount-controls">
            <div className="payment-amount-input">
              <input
                id="qr-amount"
                type="number"
                inputMode="numeric"
                step="1"
                min="1"
                max={detail.outstandingAmount}
                value={amount}
                aria-describedby={error ? 'qr-amount-error' : 'qr-amount-help'}
                aria-invalid={!!error}
                onChange={(e) => setAmount(e.target.value)}
              />
              <span aria-hidden="true">VND</span>
            </div>
            <Button variant="secondary" pending={query.isFetching}>
              Cập nhật mã
            </Button>
          </div>
          <p id="qr-amount-help" className="payment-help">
            Bạn có thể thanh toán một phần dư nợ.
          </p>
          {error && (
            <p id="qr-amount-error" className="form-error" role="alert">
              {error}
            </p>
          )}
        </form>
      </Card>
      <div className="payment-information">
        <Card className="payment-details-card">
          <h2>Thông tin thanh toán</h2>
          <div className="payment-invoice-summary">
            <span className="payment-invoice-icon">
              <Icon name="receipt" tone="primary" />
            </span>
            <div>
              <p>
                Hóa đơn tháng {detail.invoice.month}/{detail.invoice.year}
              </p>
              <strong>Căn hộ {detail.invoice.apartmentNumber}</strong>
              <span className="payment-invoice-number">{detail.invoice.invoiceNumber}</span>
            </div>
          </div>
          <div className="payment-balance">
            <span>Còn phải trả</span>
            <strong>{money(detail.outstandingAmount)}</strong>
          </div>
          {query.data && (
            <dl className="payment-bank-list">
              <div className="payment-bank-row">
                <dt>Ngân hàng thụ hưởng</dt>
                <dd>
                  <span>{query.data.bankCode}</span>
                </dd>
              </div>
              <PaymentCopyField label="Số tài khoản" value={query.data.accountNumber} />
              <div className="payment-bank-row">
                <dt>Chủ tài khoản</dt>
                <dd>
                  <span>{query.data.accountName}</span>
                </dd>
              </div>
              <PaymentCopyField
                label="Nội dung chuyển khoản"
                value={query.data.transferContent}
                emphasis
              />
            </dl>
          )}
        </Card>
        {query.data && (
          <div className="payment-status" role="status">
            <span className="payment-status-icon">
              <Icon name="clock" tone="primary" />
            </span>
            <div>
              <h3>Chờ SePay xác nhận</h3>
              <p>
                Trạng thái tự cập nhật mỗi 5 giây sau khi bạn chuyển tiền. Không cần gửi ảnh xác
                nhận.
              </p>
            </div>
          </div>
        )}
        <p className="payment-support">
          Đã chuyển tiền nhưng chưa được ghi nhận? Liên hệ BQL và cung cấp mã giao dịch ngân hàng để
          được hỗ trợ.
        </p>
      </div>
    </div>
  )
}
function PaymentCopyField({
  label,
  value,
  emphasis = false,
}: {
  label: string
  value: string
  emphasis?: boolean
}) {
  return (
    <div className={`payment-bank-row${emphasis ? ' payment-transfer-note' : ''}`}>
      <dt>{label}</dt>
      <dd>
        <span className="payment-copy-value">{value}</span>
        <button
          type="button"
          className="payment-copy-button"
          aria-label={`Sao chép ${label.toLocaleLowerCase('vi')}`}
          title={`Sao chép ${label.toLocaleLowerCase('vi')}`}
          onClick={async () => {
            try {
              await navigator.clipboard.writeText(value)
              toast.success(`Đã sao chép ${label.toLocaleLowerCase('vi')}.`)
            } catch {
              toast.error('Không thể sao chép tự động. Bạn hãy chọn và sao chép nội dung.')
            }
          }}
        >
          <Icon name="copy" tone="primary" size={18} />
        </button>
      </dd>
      {emphasis && (
        <dd className="payment-transfer-help">Giữ nguyên nội dung này khi chuyển khoản.</dd>
      )}
    </div>
  )
}
function isSafeImage(value: string) {
  try {
    return ['https:', 'http:'].includes(new URL(value).protocol)
  } catch {
    return false
  }
}
