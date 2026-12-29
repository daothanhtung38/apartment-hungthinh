import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api, http, unpack } from '../lib/api'
import { useMe } from '../components/layout'
import { date, money, today } from '../lib/format'
import { useListParams } from '../lib/hooks'
import type { Page, FormValues, ApiResult } from '../lib/types'
import {
  Button,
  Card,
  Confirm,
  DataTable,
  FormModal,
  PageHeader,
  Pagination,
  QueryState,
  Notice,
  type Field,
  type Column,
} from '../components/ui'

type Row = { id: string; [key: string]: unknown }
const apartment: Field = {
  name: 'apartmentId',
  label: 'Căn hộ',
  required: true,
  remote: { path: '/operations/targets/apartments', label: 'apartmentNumber' },
}
const period: Field = {
  name: 'period',
  label: 'Ngày đầu kỳ',
  type: 'date',
  required: true,
  helper: 'Chọn ngày 01 của tháng cần tính phí.',
}
const utilityOptions = [
  { value: 'WATER', label: 'Nước (m³)' },
  { value: 'ELECTRICITY', label: 'Điện (kWh)' },
]
const value = (row: Row, key: string) => String(row[key] ?? '—')
const text = (key: string, title: string): Column<Row> => ({
  key,
  title,
  render: (row) =>
    (
      ({
        HELD: 'Đang giữ chỗ',
        CONFIRMED: 'Đã xác nhận',
        CANCELLED: 'Đã hủy',
        EXPIRED: 'Hết hạn',
        WATER: 'Nước',
        ELECTRICITY: 'Điện',
        MANAGEMENT: 'Quản lý',
        PARKING: 'Gửi xe',
      }) as Record<string, string>
    )[value(row, key)] || value(row, key),
})
async function download(path: string, filename: string) {
  const response = await http.get(path, { responseType: 'blob' })
  const url = URL.createObjectURL(response.data)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  anchor.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
export function OperationsPage({
  section,
}: {
  section: 'booking' | 'billing' | 'directory' | 'sepay' | 'audit'
}) {
  const me = useMe(),
    state = useListParams(),
    qc = useQueryClient()
  const [form, setForm] = useState<{
    title: string
    path: string
    fields: Field[]
    defaults?: FormValues
  } | null>(null)
  const [action, setAction] = useState<{ id: string; suffix: string } | null>(null)
  const manage = ['ADMIN', 'MANAGER'].includes(me.role),
    accounting = ['ADMIN', 'ACCOUNTANT'].includes(me.role)
  const paths = {
    booking: '/operations/bookings',
    billing: '/operations/readings',
    directory: '/operations/blocks',
    sepay: '/operations/sepay',
    audit: '/operations/audit',
  }
  const titles = {
    booking: 'Đặt tiện ích',
    billing: 'Chỉ số & tính phí',
    directory: 'Tòa nhà & block',
    sepay: 'Đối soát SePay',
    audit: 'Lịch sử thao tác',
  }
  const query = useQuery({
    queryKey: ['operations', section, state.page, state.search.toString()],
    queryFn: ({ signal }) =>
      api<Page<Row> | Row[]>(paths[section], {
        signal,
        params: {
          page: state.page,
          size: state.size,
          status: state.search.get('status') || undefined,
          actor: state.search.get('actor') || undefined,
          action: state.search.get('action') || undefined,
          invoiceNumber: state.search.get('invoiceNumber') || undefined,
          fromDate: state.search.get('fromDate') || undefined,
          toDate: state.search.get('toDate') || undefined,
        },
      }),
    refetchInterval: section === 'booking' ? 15000 : false,
  })
  const amenities = useQuery({
    queryKey: ['operations', 'amenities'],
    enabled: section === 'booking',
    queryFn: () => api<Row[]>('/operations/amenities'),
  })
  const tariffs = useQuery({
    queryKey: ['operations', 'tariffs'],
    enabled: section === 'billing',
    queryFn: () => api<Row[]>('/operations/tariffs'),
  })
  const buildings = useQuery({
    queryKey: ['operations', 'buildings'],
    enabled: section === 'directory',
    queryFn: () => api<Row[]>('/operations/buildings'),
  })
  const expenses = useQuery({
    queryKey: ['operations', 'block-expenses'],
    enabled: section === 'directory' && accounting,
    queryFn: () =>
      api<{ blockId: string | null; cost: number | null }[]>('/operations/block-expenses', {
        params: { year: new Date().getFullYear(), month: new Date().getMonth() + 1 },
      }),
  })
  const data = query.data,
    rows = Array.isArray(data) ? data : data?.content || [],
    total = Array.isArray(data) ? data.length : data?.totalElements || 0
  const refresh = async () => {
    await qc.invalidateQueries({ queryKey: ['operations'] })
    await qc.invalidateQueries({ queryKey: ['invoices'] })
    await qc.invalidateQueries({ queryKey: ['financial'] })
  }
  const columns: Column<Row>[] =
    section === 'booking'
      ? [
          text('amenityName', 'Tiện ích'),
          text('apartmentNumber', 'Căn hộ'),
          ...(manage ? [text('bookedBy', 'Người đặt')] : []),
          { key: 'startsAt', title: 'Bắt đầu', render: (r) => date(value(r, 'startsAt'), true) },
          { key: 'endsAt', title: 'Kết thúc', render: (r) => date(value(r, 'endsAt'), true) },
          text('status', 'Trạng thái'),
          {
            key: 'actions',
            title: 'Xử lý',
            render: (r) => (
              <div className="flex flex-wrap gap-2">
                {r.status === 'HELD' && me.role === 'RESIDENT' && (
                  <Button onClick={() => setAction({ id: r.id, suffix: 'confirm' })}>
                    Xác nhận
                  </Button>
                )}
                {['HELD', 'CONFIRMED'].includes(value(r, 'status')) && (
                  <Button
                    variant="secondary"
                    onClick={() => setAction({ id: r.id, suffix: 'cancel' })}
                  >
                    Hủy
                  </Button>
                )}
              </div>
            ),
          },
        ]
      : section === 'billing'
        ? [
            text('apartmentNumber', 'Căn hộ'),
            text('period', 'Kỳ'),
            text('utilityType', 'Loại'),
            text('previousValue', 'Chỉ số cũ'),
            text('currentValue', 'Chỉ số mới'),
          ]
        : section === 'directory'
          ? [
              text('code', 'Mã block'),
              text('name', 'Tên block'),
              {
                key: 'buildingId',
                title: 'Tòa nhà',
                render: (r) =>
                  value(buildings.data?.find((b) => b.id === r.buildingId) || { id: '' }, 'name'),
              },
            ]
          : section === 'audit'
            ? [
                {
                  key: 'createTime',
                  title: 'Thời gian',
                  render: (r) => date(value(r, 'createTime'), true),
                },
                text('actor', 'Người thao tác'),
                text('action', 'Thao tác'),
                text('target', 'Đối tượng'),
                {
                  key: 'changes',
                  title: 'Thay đổi',
                  render: (r) => (
                    <details>
                      <summary>Xem dữ liệu</summary>
                      <pre className="text-xs whitespace-pre-wrap break-all max-h-64 overflow-auto">
                        {JSON.stringify(
                          {
                            before: r.beforeValue ? JSON.parse(String(r.beforeValue)) : null,
                            after: r.afterValue ? JSON.parse(String(r.afterValue)) : null,
                            requestId: r.requestId,
                          },
                          null,
                          2,
                        )}
                      </pre>
                    </details>
                  ),
                },
              ]
            : [
                text('transactionId', 'Giao dịch'),
                text('invoiceNumber', 'Hóa đơn'),
                { key: 'amount', title: 'Số tiền', render: (r) => money(Number(r.amount)) },
                text('status', 'Trạng thái'),
                {
                  key: 'reason',
                  title: 'Đối soát',
                  render: (r) => (
                    <div>
                      <p>{value(r, 'reason')}</p>
                      <details className="my-3">
                        <summary>Chi tiết ngân hàng</summary>
                        <p>
                          {value(r, 'bankGateway')} · {value(r, 'accountNumber')}
                        </p>
                        <p>{value(r, 'content')}</p>
                        <p>Tham chiếu: {value(r, 'referenceCode')}</p>
                      </details>
                      {r.status === 'REVIEW' && (
                        <Button
                          variant="secondary"
                          onClick={() =>
                            setForm({
                              title: `Xử lý giao dịch ${r.transactionId}`,
                              path: `/operations/sepay/${r.id}/resolve`,
                              defaults: { action: 'IGNORE', invoiceId: String(r.invoiceId || '') },
                              fields: [
                                {
                                  name: 'action',
                                  label: 'Cách xử lý',
                                  type: 'select',
                                  required: true,
                                  options: [
                                    { value: 'IGNORE', label: 'Bỏ qua sau khi đối chiếu' },
                                    { value: 'APPLY', label: 'Ghi thu toàn bộ vào hóa đơn' },
                                  ],
                                },
                                {
                                  name: 'invoiceId',
                                  label: 'Hóa đơn nhận khoản thu',
                                  remote: {
                                    path: '/operations/targets/invoices',
                                    label: 'invoiceNumber',
                                  },
                                },
                                {
                                  name: 'reason',
                                  label: 'Lý do và kết quả kiểm tra ngân hàng',
                                  type: 'textarea',
                                  required: true,
                                  minLength: 5,
                                  maxLength: 300,
                                  wide: true,
                                },
                              ],
                            })
                          }
                        >
                          Xử lý REVIEW
                        </Button>
                      )}
                    </div>
                  ),
                },
              ]
  return (
    <>
      <PageHeader
        title={titles[section]}
        description="Quản lý nghiệp vụ, theo dõi trạng thái và lịch sử xử lý."
      >
        <Button variant="secondary" pending={query.isFetching} onClick={() => void query.refetch()}>
          Làm mới
        </Button>
        {section === 'booking' && manage && (
          <Button
            onClick={() =>
              setForm({
                title: 'Thêm tiện ích',
                path: '/operations/amenities',
                fields: [
                  { name: 'name', label: 'Tên tiện ích', required: true, maxLength: 100 },
                  { name: 'description', label: 'Mô tả', type: 'textarea', maxLength: 300 },
                ],
              })
            }
          >
            Thêm tiện ích
          </Button>
        )}
        {section === 'booking' && me.role === 'RESIDENT' && (
          <Button
            disabled={!me.apartments.length}
            onClick={() =>
              setForm({
                title: 'Giữ chỗ tiện ích trong 5 phút',
                path: '/operations/bookings',
                defaults: { apartmentId: me.apartments[0]?.id, requestKey: crypto.randomUUID() },
                fields: [
                  {
                    name: 'amenityId',
                    label: 'Tiện ích',
                    required: true,
                    type: 'select',
                    options: amenities.data
                      ?.filter((a) => a.active)
                      .map((a) => ({ value: a.id, label: value(a, 'name') })),
                  },
                  {
                    name: 'apartmentId',
                    label: 'Căn hộ',
                    required: true,
                    type: 'select',
                    options: me.apartments.map((a) => ({ value: a.id, label: a.apartmentNumber })),
                  },
                  {
                    name: 'startsAt',
                    label: 'Bắt đầu',
                    type: 'datetime-local',
                    required: true,
                    helper: 'Khung 30 phút, đặt trước tối đa 90 ngày.',
                  },
                  {
                    name: 'endsAt',
                    label: 'Kết thúc',
                    type: 'datetime-local',
                    required: true,
                    helper: 'Tối đa 4 giờ.',
                  },
                ],
              })
            }
          >
            Đặt tiện ích
          </Button>
        )}
        {section === 'directory' && manage && (
          <>
            <Button
              onClick={() =>
                setForm({
                  title: 'Thêm tòa nhà',
                  path: '/operations/buildings',
                  fields: [
                    { name: 'name', label: 'Tên tòa nhà', required: true, maxLength: 100 },
                    { name: 'address', label: 'Địa chỉ', maxLength: 300 },
                  ],
                })
              }
            >
              Thêm tòa nhà
            </Button>
            <Button
              variant="secondary"
              onClick={() =>
                setForm({
                  title: 'Thêm block',
                  path: '/operations/blocks',
                  fields: [
                    {
                      name: 'buildingId',
                      label: 'Tòa nhà',
                      required: true,
                      remote: { path: '/operations/buildings', label: 'name' },
                    },
                    { name: 'code', label: 'Mã block duy nhất', required: true, maxLength: 10 },
                    { name: 'name', label: 'Tên block', required: true, maxLength: 100 },
                  ],
                })
              }
            >
              Thêm block
            </Button>
            <Button
              variant="secondary"
              onClick={() =>
                setForm({
                  title: 'Gán căn hộ hoặc thiết bị vào block',
                  path: '/operations/blocks/assignment',
                  fields: [
                    {
                      name: 'blockId',
                      label: 'Block',
                      required: true,
                      remote: { path: '/operations/blocks', label: 'name' },
                    },
                    { ...apartment, required: false },
                    {
                      name: 'deviceId',
                      label: 'Thiết bị (chọn thay cho căn hộ)',
                      remote: { path: '/devices', label: 'deviceName' },
                    },
                  ],
                })
              }
            >
              Gán block
            </Button>
            <Button
              variant="secondary"
              onClick={() =>
                setForm({
                  title: 'Phân bổ bảo trì cũ',
                  path: '/operations/maintenance-allocation',
                  fields: [
                    {
                      name: 'maintenanceId',
                      label: 'Bảo trì đã hoàn thành',
                      required: true,
                      remote: {
                        path: '/maintenances',
                        label: 'description',
                        params: { status: 'COMPLETED' },
                      },
                    },
                    {
                      name: 'blockId',
                      label: 'Block chịu chi phí',
                      required: true,
                      remote: { path: '/operations/blocks', label: 'name' },
                    },
                    {
                      name: 'reason',
                      label: 'Lý do phân bổ',
                      required: true,
                      minLength: 5,
                      maxLength: 300,
                    },
                  ],
                })
              }
            >
              Phân bổ bảo trì cũ
            </Button>
          </>
        )}
        {section === 'billing' && accounting && (
          <>
            <Button
              onClick={() =>
                setForm({
                  title: 'Thêm phiên bản đơn giá',
                  path: '/operations/tariffs',
                  defaults: { effectiveFrom: today().slice(0, 7) + '-01' },
                  fields: [
                    {
                      name: 'utilityType',
                      label: 'Loại phí',
                      type: 'select',
                      required: true,
                      options: [
                        ...utilityOptions,
                        { value: 'MANAGEMENT', label: 'Quản lý / căn hộ / tháng' },
                        { value: 'PARKING', label: 'Gửi xe / căn hộ / tháng' },
                      ],
                    },
                    {
                      name: 'effectiveFrom',
                      label: 'Có hiệu lực từ',
                      type: 'date',
                      required: true,
                    },
                    {
                      name: 'unitPrice',
                      label: 'Đơn giá (đ)',
                      type: 'number',
                      required: true,
                      min: 0,
                      max: 9999999999,
                    },
                  ],
                })
              }
            >
              Đơn giá mới
            </Button>
            <Button
              variant="secondary"
              onClick={() =>
                setForm({
                  title: 'Nhập chỉ số điện/nước',
                  path: '/operations/readings',
                  defaults: { period: today().slice(0, 7) + '-01' },
                  fields: [
                    apartment,
                    period,
                    {
                      name: 'utilityType',
                      label: 'Loại chỉ số',
                      type: 'select',
                      required: true,
                      options: utilityOptions,
                    },
                    {
                      name: 'previousValue',
                      label: 'Chỉ số cũ',
                      type: 'number',
                      min: 0,
                      required: true,
                    },
                    {
                      name: 'currentValue',
                      label: 'Chỉ số mới',
                      type: 'number',
                      min: 0,
                      required: true,
                    },
                  ],
                })
              }
            >
              Nhập chỉ số
            </Button>
            <Button
              variant="secondary"
              onClick={() =>
                setForm({
                  title: 'Sinh hóa đơn theo chỉ số',
                  path: '/operations/generate-invoice',
                  defaults: { period: today().slice(0, 7) + '-01' },
                  fields: [apartment, period],
                })
              }
            >
              Sinh hóa đơn
            </Button>
          </>
        )}
      </PageHeader>
      {section === 'booking' && (
        <Notice>
          Khung giờ được giữ trong 5 phút. Bấm Xác nhận để hoàn tất đặt chỗ; mỗi khung kéo dài 30
          phút, tối đa 4 giờ.
        </Notice>
      )}
      {section === 'sepay' && (
        <>
          <Notice tone="warning">
            Kiểm tra tiền nhận và khoản thu hiện có trước khi xử lý. Giao dịch sai tài khoản hoặc
            chuyển dư không được tự ghi thu.
          </Notice>
          <div className="filters my-5">
            <select
              aria-label="Trạng thái đối soát"
              value={state.search.get('status') || ''}
              onChange={(e) => state.set('status', e.target.value)}
            >
              <option value="">Tất cả trạng thái</option>
              {['REVIEW', 'APPLIED', 'RECONCILED', 'REJECTED', 'IGNORED'].map((s) => (
                <option key={s}>{s}</option>
              ))}
            </select>
            <input
              aria-label="Mã hóa đơn"
              placeholder="Mã hóa đơn"
              value={state.search.get('invoiceNumber') || ''}
              onChange={(e) => state.set('invoiceNumber', e.target.value)}
            />
            <input
              type="date"
              aria-label="Từ ngày"
              value={state.search.get('fromDate') || ''}
              onChange={(e) => state.set('fromDate', e.target.value)}
            />
            <input
              type="date"
              aria-label="Đến ngày"
              value={state.search.get('toDate') || ''}
              onChange={(e) => state.set('toDate', e.target.value)}
            />
          </div>
        </>
      )}
      {section === 'audit' && (
        <div className="filters">
          <input
            aria-label="Người thao tác"
            placeholder="Tên người thao tác"
            value={state.search.get('actor') || ''}
            onChange={(e) => state.set('actor', e.target.value)}
          />
          <input
            aria-label="Tên thao tác"
            placeholder="Ví dụ InvoiceService.cancelInvoice"
            value={state.search.get('action') || ''}
            onChange={(e) => state.set('action', e.target.value)}
          />
        </div>
      )}
      <Card className="card-flush my-6">
        <QueryState query={query}>
          <DataTable rows={rows} columns={columns} getKey={(r) => r.id} caption={titles[section]} />
          {!Array.isArray(data) && (
            <Pagination
              page={state.page}
              size={state.size}
              total={total}
              totalPages={Math.ceil(total / state.size)}
              onChange={(page) => state.set('page', page)}
            />
          )}
        </QueryState>
      </Card>
      {section === 'booking' && (
        <Card>
          <h2>Tiện ích trong khu dân cư</h2>
          <QueryState query={amenities}>
            <DataTable
              rows={amenities.data || []}
              caption="Danh sách tiện ích"
              columns={[
                text('name', 'Tiện ích'),
                text('description', 'Mô tả'),
                {
                  key: 'active',
                  title: 'Trạng thái',
                  render: (r) => (
                    <div>
                      {r.active ? 'Đang mở' : 'Tạm đóng'}
                      {manage && (
                        <Button
                          variant="secondary"
                          className="ml-3"
                          onClick={async () => {
                            try {
                              await api(`/operations/amenities/${r.id}?active=${!r.active}`, {
                                method: 'PATCH',
                              })
                              await refresh()
                            } catch {
                              toast.error('Không thể cập nhật tiện ích.')
                            }
                          }}
                        >
                          {r.active ? 'Tạm đóng' : 'Mở lại'}
                        </Button>
                      )}
                    </div>
                  ),
                },
              ]}
              getKey={(r) => r.id}
            />
          </QueryState>
        </Card>
      )}
      {section === 'billing' && (
        <Card>
          <h2>Lịch sử đơn giá</h2>
          <QueryState query={tariffs}>
            <DataTable
              rows={tariffs.data || []}
              caption="Lịch sử đơn giá"
              columns={[
                text('utilityType', 'Loại'),
                text('effectiveFrom', 'Có hiệu lực'),
                { key: 'unitPrice', title: 'Đơn giá', render: (r) => money(Number(r.unitPrice)) },
              ]}
              getKey={(r) => r.id}
            />
          </QueryState>
        </Card>
      )}
      {section === 'directory' && (
        <>
          <Card>
            <h2>Tòa nhà</h2>
            <QueryState query={buildings}>
              <DataTable
                rows={buildings.data || []}
                caption="Danh sách tòa nhà"
                columns={[text('name', 'Tên'), text('address', 'Địa chỉ')]}
                getKey={(r) => r.id}
              />
            </QueryState>
          </Card>
          {accounting && (
            <Card className="mt-6">
              <h2>Chi phí bảo trì theo block trong tháng</h2>
              <QueryState query={expenses}>
                {expenses.data?.map((e) => (
                  <p className="py-3" key={e.blockId || 'unallocated'}>
                    {e.blockId
                      ? (rows.find((r) => r.id === e.blockId)?.name as string) || e.blockId
                      : 'Chưa phân bổ'}
                    : {money(e.cost)}
                  </p>
                ))}
              </QueryState>
            </Card>
          )}
        </>
      )}
      {form && (
        <FormModal
          title={form.title}
          fields={form.fields}
          defaults={form.defaults}
          onClose={() => setForm(null)}
          onSubmit={async (data) => {
            await api(form.path, { method: 'POST', data: { ...form.defaults, ...data } })
            await refresh()
            toast.success('Đã lưu thành công.')
          }}
        />
      )}
      {action && (
        <Confirm
          title={action.suffix === 'confirm' ? 'Xác nhận đặt tiện ích?' : 'Hủy đặt tiện ích?'}
          description="Hệ thống kiểm tra trạng thái giữ chỗ hiện tại trước khi xử lý."
          onClose={() => setAction(null)}
          onConfirm={async () => {
            await api(`/operations/bookings/${action.id}/${action.suffix}`, { method: 'POST' })
            await refresh()
            toast.success('Đã cập nhật đặt chỗ.')
          }}
        />
      )}
    </>
  )
}

type Thread = {
  priority: string
  dueAt: string
  overdue: boolean
  comments: { id: string; author: string; content: string; createTime: string }[]
  attachments: { id: string; fileName: string; size: number }[]
}
export function FeedbackThread({ id, closed }: { id: string; closed: boolean }) {
  const me = useMe(),
    qc = useQueryClient(),
    [content, setContent] = useState(''),
    [pending, setPending] = useState(false)
  const query = useQuery({
    queryKey: ['feedback', 'thread', id],
    queryFn: () => api<Thread>(`/feedbacks/${id}/thread`),
  })
  const refresh = () => qc.invalidateQueries({ queryKey: ['feedback', 'thread', id] })
  return (
    <Card>
      <h2>Trao đổi & ảnh đính kèm</h2>
      <QueryState query={query}>
        {query.data && (
          <>
            <p className="prose-note my-4">
              Ưu tiên: {query.data.priority} · Hạn xử lý: {date(query.data.dueAt, true)}
              {query.data.overdue && <strong className="text-danger"> · Quá hạn SLA</strong>}
            </p>
            {!closed && ['ADMIN', 'MANAGER'].includes(me.role) && (
              <select
                aria-label="Mức ưu tiên phản ánh"
                className="mb-5"
                value={query.data.priority}
                onChange={async (e) => {
                  try {
                    await api(`/feedbacks/${id}/priority`, {
                      method: 'PATCH',
                      data: { priority: e.target.value },
                    })
                    await refresh()
                  } catch {
                    toast.error('Không thể cập nhật ưu tiên.')
                  }
                }}
              >
                <option value="NORMAL">Bình thường · 72 giờ</option>
                <option value="HIGH">Cao · 24 giờ</option>
                <option value="URGENT">Khẩn cấp · 4 giờ</option>
              </select>
            )}
            {!closed && (
              <form
                className="space-y-3 mb-6"
                onSubmit={async (e) => {
                  e.preventDefault()
                  if (!content.trim()) return
                  setPending(true)
                  try {
                    await api(`/feedbacks/${id}/comments`, { method: 'POST', data: { content } })
                    setContent('')
                    await refresh()
                  } catch {
                    toast.error('Không thể gửi trao đổi.')
                  } finally {
                    setPending(false)
                  }
                }}
              >
                <label htmlFor="feedback-comment">Nội dung trao đổi</label>
                <textarea
                  id="feedback-comment"
                  value={content}
                  maxLength={5000}
                  onChange={(e) => setContent(e.target.value)}
                  required
                />
                <Button pending={pending}>Gửi trao đổi</Button>
              </form>
            )}
            <div className="stack">
              {query.data.comments.map((c) => (
                <article className="rounded-xl border border-line p-4" key={c.id}>
                  <p className="text-sm font-semibold">
                    {c.author}{' '}
                    <span className="text-muted font-normal">· {date(c.createTime, true)}</span>
                  </p>
                  <p className="content-text">{c.content}</p>
                </article>
              ))}
              {!query.data.comments.length && (
                <p className="text-muted">Chưa có trao đổi bổ sung.</p>
              )}
            </div>
            <div className="mt-6 space-y-3">
              {query.data.attachments.map((a) => (
                <Button
                  variant="secondary"
                  key={a.id}
                  onClick={() =>
                    void download(`/feedback-attachments/${a.id}`, a.fileName).catch(() =>
                      toast.error('Không thể tải ảnh.'),
                    )
                  }
                >
                  Tải ảnh · {Math.ceil(a.size / 1024)} KB
                </Button>
              ))}
              {!closed && (
                <div>
                  <label htmlFor="feedback-photo">Thêm ảnh PNG/JPEG (tối đa 5 MB, 10 ảnh)</label>
                  <input
                    id="feedback-photo"
                    type="file"
                    accept="image/png,image/jpeg"
                    disabled={pending}
                    onChange={async (e) => {
                      const input = e.currentTarget,
                        file = input.files?.[0]
                      if (!file) return
                      setPending(true)
                      try {
                        const data = new FormData()
                        data.append('file', file)
                        const response = await http.post<ApiResult<string>>(
                          `/feedbacks/${id}/attachments`,
                          data,
                          { headers: { 'Content-Type': 'multipart/form-data' } },
                        )
                        unpack(response.data)
                        await refresh()
                        toast.success('Đã tải ảnh.')
                      } catch {
                        toast.error(
                          'Không thể tải ảnh. Kiểm tra PNG/JPEG dưới 5 MB và cấu hình kho ảnh.',
                        )
                      } finally {
                        setPending(false)
                        input.value = ''
                      }
                    }}
                  />
                </div>
              )}
            </div>
          </>
        )}
      </QueryState>
    </Card>
  )
}
export async function exportInvoice(id: string) {
  await download(`/invoices/${id}/export.xlsx`, `hoa-don-${id}.xlsx`)
}
