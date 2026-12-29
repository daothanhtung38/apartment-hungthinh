import { useState, type ReactNode } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api } from '../lib/api'
import { date, money, options, roleLabels } from '../lib/format'
import { useListParams } from '../lib/hooks'
import { useMe } from '../components/layout'
import {
  ReadModal,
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
  type Column,
} from '../components/ui'
import type { DeviceAlerts, Page, Role, Resident, FormValues } from '../lib/types'
type Row = { id: string; [key: string]: unknown }
type ResourceKey = 'apartments' | 'residents' | 'users' | 'devices'
interface Resource {
  title: string
  singular: string
  description: string
  path: string
  label: string
  paged: boolean
  sort: string
  write: Role[]
  columns: [string, string, 'text' | 'date' | 'money' | 'status' | 'role'][]
  fields: Field[]
  createOnly?: Field[]
  filter?: string[]
}
const required = (name: string, label: string, other: Partial<Field> = {}): Field => ({
  name,
  label,
  required: true,
  ...other,
})
const optional = (name: string, label: string, other: Partial<Field> = {}): Field => ({
  name,
  label,
  ...other,
})
const apartmentFields = [
  required('apartmentNumber', 'Số căn hộ', { maxLength: 20 }),
  required('floor', 'Tầng', { type: 'number', step: '1', min: 0 }),
  optional('block', 'Block', { maxLength: 10 }),
  optional('area', 'Diện tích (m²)', { type: 'number', min: 0 }),
]
const residentFields = [
  required('fullName', 'Họ và tên'),
  optional('dateOfBirth', 'Ngày sinh', { type: 'date' }),
  optional('email', 'Email', { type: 'email' }),
  required('phone', 'Số điện thoại'),
]
const deviceFields = [
  required('deviceName', 'Tên thiết bị', { maxLength: 200 }),
  optional('deviceType', 'Loại thiết bị', { maxLength: 50 }),
  optional('location', 'Vị trí', { maxLength: 200 }),
  optional('installationDate', 'Ngày lắp đặt', { type: 'date' }),
  optional('warrantyExpiry', 'Ngày hết bảo hành', { type: 'date' }),
  optional('maintenanceCycleDays', 'Chu kỳ bảo trì (ngày)', { type: 'number', min: 1, step: '1' }),
  optional('lastMaintenanceDate', 'Bảo trì gần nhất', { type: 'date' }),
  required('status', 'Trạng thái', {
    type: 'select',
    options: options(['ACTIVE', 'BROKEN', 'UNDER_MAINTENANCE', 'INACTIVE']),
  }),
]
export const resources: Record<ResourceKey, Resource> = {
  apartments: {
    title: 'Quản lý căn hộ',
    singular: 'căn hộ',
    description: 'Thông tin căn hộ, tình trạng sử dụng và thành viên cư trú.',
    path: '/apartments',
    label: 'apartmentNumber',
    paged: true,
    sort: 'apartmentNumber,asc',
    write: ['ADMIN', 'MANAGER'],
    columns: [
      ['apartmentNumber', 'Căn hộ', 'text'],
      ['block', 'Block', 'text'],
      ['floor', 'Tầng', 'text'],
      ['area', 'Diện tích (m²)', 'text'],
      ['status', 'Trạng thái', 'status'],
    ],
    fields: apartmentFields,
    createOnly: [
      required('username', 'Tên đăng nhập chủ hộ', {
        minLength: 4,
        maxLength: 50,
        helper: 'Tài khoản cư dân mới được tạo cùng căn hộ.',
      }),
      required('password', 'Mật khẩu ban đầu', { type: 'password', minLength: 8, maxLength: 72 }),
    ],
    filter: ['OCCUPIED', 'VACANT', 'UNDER_MAINTENANCE'],
  },
  residents: {
    title: 'Cư dân',
    singular: 'cư dân',
    description: 'Quản lý hồ sơ cư trú và liên kết tài khoản.',
    path: '/residents',
    label: 'fullName',
    paged: true,
    sort: 'fullName,asc',
    write: ['ADMIN', 'MANAGER'],
    columns: [
      ['fullName', 'Họ và tên', 'text'],
      ['apartmentNumber', 'Căn hộ', 'text'],
      ['phone', 'Số điện thoại', 'text'],
      ['email', 'Email', 'text'],
      ['relation', 'Quan hệ', 'status'],
    ],
    fields: residentFields,
    createOnly: [
      required('apartmentId', 'Căn hộ', {
        remote: { path: '/apartments', label: 'apartmentNumber' },
      }),
      required('relation', 'Quan hệ với chủ hộ', {
        type: 'select',
        options: options([
          'OWNER',
          'SPOUSE',
          'CHILD',
          'PARENT',
          'RELATIVE',
          'TENANT',
          'FORMER_OWNER',
        ]),
      }),
    ],
  },
  users: {
    title: 'Tài khoản',
    singular: 'tài khoản',
    description: 'Tài khoản đăng nhập, vai trò được cấp và khôi phục mật khẩu.',
    path: '/users',
    label: 'username',
    paged: true,
    sort: 'username,asc',
    write: ['ADMIN'],
    columns: [
      ['username', 'Tên đăng nhập', 'text'],
      ['role', 'Vai trò', 'role'],
      ['createTime', 'Ngày tạo', 'date'],
    ],
    fields: [
      required('username', 'Tên đăng nhập', { maxLength: 50 }),
      required('role', 'Vai trò', {
        type: 'select',
        options: options(['ADMIN', 'MANAGER', 'ACCOUNTANT', 'TECHNICIAN', 'RESIDENT']),
      }),
    ],
    createOnly: [
      required('password', 'Mật khẩu ban đầu', { type: 'password', minLength: 8, maxLength: 72 }),
    ],
    filter: ['ADMIN', 'MANAGER', 'ACCOUNTANT', 'TECHNICIAN', 'RESIDENT'],
  },
  devices: {
    title: 'Thiết bị',
    singular: 'thiết bị',
    description: 'Theo dõi vận hành, bảo hành và lịch bảo trì thiết bị.',
    path: '/devices',
    label: 'deviceName',
    paged: true,
    sort: 'deviceName,asc',
    write: ['ADMIN', 'MANAGER'],
    columns: [
      ['deviceName', 'Thiết bị', 'text'],
      ['deviceType', 'Loại', 'text'],
      ['location', 'Vị trí', 'text'],
      ['status', 'Trạng thái', 'status'],
      ['warrantyExpiry', 'Hết bảo hành', 'date'],
      ['nextMaintenanceDate', 'Bảo trì tiếp theo', 'date'],
    ],
    fields: deviceFields,
    filter: ['ACTIVE', 'UNDER_MAINTENANCE', 'BROKEN', 'INACTIVE'],
  },
}
function cell(value: unknown, type: string): ReactNode {
  if (value == null) return <span className="text-muted">Chưa cập nhật</span>
  if (type === 'date') return date(String(value))
  if (type === 'money') return money(Number(value))
  if (type === 'status') return <Badge value={String(value)} />
  if (type === 'role') return <Badge label={roleLabels[value as Role] || String(value)} />
  return String(value)
}
function valuesOf(row: Row, fields: Field[]) {
  return Object.fromEntries(
    fields.map((f) => [f.name, row[f.name] == null ? '' : row[f.name]]),
  ) as FormValues
}
export function ResourceList({ resource }: { resource: ResourceKey }) {
  const config = resources[resource],
    me = useMe(),
    state = useListParams(config.sort),
    [creating, setCreating] = useState(false),
    qc = useQueryClient()
  const status = state.search.get('status') || '',
    block = state.search.get('block') || '',
    floor = state.search.get('floor') || '',
    location = state.search.get('location') || '',
    deviceType = state.search.get('deviceType') || ''
  const params = {
    ...(resource === 'devices' ? { paged: true } : {}),
    ...(config.paged ? { q: state.q, page: state.page, size: state.size, sort: state.sort } : {}),
    ...(resource === 'users' ? { role: status || undefined } : { status: status || undefined }),
    ...(resource === 'apartments' ? { block: block || undefined, floor: floor || undefined } : {}),
    ...(resource === 'devices'
      ? { deviceType: deviceType || undefined, location: location || undefined }
      : {}),
  }
  const query = useQuery({
    queryKey: [resource, params],
    queryFn: ({ signal }) => api<Page<Row> | Row[]>(config.path, { params, signal }),
  })
  let array = Array.isArray(query.data) ? query.data : []
  if (state.q)
    array = array.filter((r) =>
      Object.values(r).some((v) =>
        String(v || '')
          .toLocaleLowerCase('vi')
          .includes(state.q.toLocaleLowerCase('vi')),
      ),
    )
  const [sortKey, direction] = state.sort.split(',')
  array = [...array].sort(
    (a, b) =>
      String(a[sortKey] ?? '').localeCompare(String(b[sortKey] ?? ''), 'vi', { numeric: true }) *
      (direction === 'desc' ? -1 : 1),
  )
  const paged = !Array.isArray(query.data) ? query.data : undefined,
    total = paged?.totalElements ?? array.length,
    pages = paged?.totalPages ?? Math.ceil(total / state.size),
    rows = paged?.content ?? array.slice(state.page * state.size, (state.page + 1) * state.size)
  const columns: Column<Row>[] = config.columns.map(([key, title, type], i) => ({
    key,
    title,
    sort:
      resource === 'residents'
        ? key === 'fullName'
          ? key
          : key === 'relation'
            ? 'relationship'
            : undefined
        : key,
    render: (r) =>
      i === 0 ? (
        <Link className="cell-title" to={`${config.path}/${r.id}`}>
          {String(r[key] || 'Chưa cập nhật')}
          {resource === 'devices' && (
            <div className="cell-subtitle">{String(r.deviceCode || '')}</div>
          )}
        </Link>
      ) : (
        cell(r[key], type)
      ),
  }))
  columns.push({
    key: 'actions',
    title: 'Thao tác',
    render: (r) => (
      <Link className="table-link" to={`${config.path}/${r.id}`}>
        Xem chi tiết →
      </Link>
    ),
  })
  return (
    <>
      <PageHeader
        title={
          resource === 'apartments' && me.role === 'RESIDENT' ? 'Căn hộ của tôi' : config.title
        }
        description={config.description}
      >
        {resource === 'devices' && (
          <LinkButton to="/devices/alerts" variant="secondary">
            <Icon name="alert" />
            Cảnh báo thiết bị
          </LinkButton>
        )}
        {config.write.includes(me.role) && (
          <Button onClick={() => setCreating(true)}>
            <Icon name="plus" tone="white" />
            Thêm {config.singular}
          </Button>
        )}
      </PageHeader>
      <div className="filters">
        <input
          type="search"
          aria-label="Tìm kiếm"
          placeholder={`Tìm ${config.singular}…`}
          value={state.q}
          onChange={(e) => state.set('q', e.target.value)}
        />
        {config.filter && (
          <select
            aria-label={resource === 'users' ? 'Vai trò' : 'Trạng thái'}
            value={status}
            onChange={(e) => state.set('status', e.target.value)}
          >
            <option value="">
              {resource === 'users' ? 'Tất cả vai trò' : 'Tất cả trạng thái'}
            </option>
            {options(config.filter).map((o) => (
              <option value={o.value} key={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        )}
        {resource === 'apartments' && (
          <>
            <input
              aria-label="Block"
              placeholder="Block"
              value={block}
              onChange={(e) => state.set('block', e.target.value)}
              className="max-w-36"
            />
            <input
              type="number"
              min={0}
              step={1}
              aria-label="Tầng"
              placeholder="Tầng"
              value={floor}
              onChange={(e) => state.set('floor', e.target.value)}
            />
          </>
        )}
        {resource === 'devices' && (
          <>
            <input
              aria-label="Loại thiết bị"
              placeholder="Loại thiết bị"
              value={deviceType}
              onChange={(e) => state.set('deviceType', e.target.value)}
              className="max-w-48"
            />
            <input
              aria-label="Vị trí"
              placeholder="Vị trí"
              value={location}
              onChange={(e) => state.set('location', e.target.value)}
              className="max-w-48"
            />
          </>
        )}
      </div>
      <Card className="card-flush">
        <QueryState query={query}>
          <DataTable
            columns={columns}
            rows={rows}
            caption={config.title}
            getKey={(r) => r.id}
            sort={state.sort}
            onSort={(sort) => state.set('sort', sort)}
          />
          <Pagination
            page={state.page}
            size={state.size}
            total={total}
            totalPages={pages}
            onChange={(p) => state.set('page', p)}
          />
        </QueryState>
      </Card>
      {creating && (
        <FormModal
          title={`Thêm ${config.singular}`}
          description={
            resource === 'devices'
              ? 'Mã thiết bị được tạo tự động từ tên và ID sau khi lưu. Ví dụ: Tủ lạnh → tl-02913071837.'
              : undefined
          }
          fields={[...config.fields, ...(config.createOnly || [])]}
          defaults={
            resource === 'devices'
              ? { status: 'ACTIVE' }
              : resource === 'users'
                ? { role: 'RESIDENT' }
                : {}
          }
          onClose={() => setCreating(false)}
          onSubmit={async (values) => {
            let path = config.path
            const data = { ...values }
            if (resource === 'residents') {
              path = `/apartments/${data.apartmentId}/residents`
              delete data.apartmentId
            }
            await api(path, { method: 'POST', data })
            await qc.invalidateQueries({ queryKey: [resource] })
            await qc.invalidateQueries({ queryKey: ['overview'] })
            toast.success(`Đã thêm ${config.singular}.`)
          }}
        />
      )}
    </>
  )
}
export function ResourceDetail({ resource }: { resource: ResourceKey }) {
  const { id } = useParams(),
    config = resources[resource],
    me = useMe(),
    navigate = useNavigate(),
    qc = useQueryClient(),
    [action, setAction] = useState(''),
    [reset, setReset] = useState<{ token: string; expiresAt: string } | null>(null),
    [copied, setCopied] = useState(false)
  const query = useQuery({
      queryKey: [resource, 'detail', id],
      queryFn: ({ signal }) => api<Row>(`${config.path}/${id}`, { signal }),
    }),
    row = query.data
  const members = useQuery({
    queryKey: ['apartment-members', id],
    enabled: resource === 'apartments',
    queryFn: ({ signal }) => api<Resident[]>(`/apartments/${id}/residents`, { signal }),
  })
  const refresh = async () => {
    await qc.invalidateQueries({ queryKey: [resource] })
    await qc.invalidateQueries({ queryKey: ['apartment-members'] })
    await qc.invalidateQueries({ queryKey: ['overview'] })
  }
  const canWrite = config.write.includes(me.role)
  return (
    <>
      <PageHeader
        title={row ? String(row[config.label]) : `Chi tiết ${config.singular}`}
        description={config.title}
        back={config.path}
      >
        {canWrite && (
          <>
            <Button variant="secondary" onClick={() => setAction('edit')}>
              Chỉnh sửa
            </Button>
            <Button variant="ghost" onClick={() => setAction('delete')}>
              Xóa
            </Button>
          </>
        )}
      </PageHeader>
      <QueryState query={query}>
        {row && (
          <div className="stack">
            <Card>
              <h2>Thông tin {config.singular}</h2>
              <DetailList
                items={[
                  ...config.columns.map(
                    ([key, label, type]) => [label, cell(row[key], type)] as [string, ReactNode],
                  ),
                  ...(resource === 'devices'
                    ? ([
                        ['Mã thiết bị', String(row.deviceCode)],
                        [
                          'Chu kỳ bảo trì',
                          row.maintenanceCycleDays
                            ? `${row.maintenanceCycleDays} ngày`
                            : 'Chưa cập nhật',
                        ],
                        ['Ngày lắp đặt', date(row.installationDate as string)],
                        ['Bảo trì gần nhất', date(row.lastMaintenanceDate as string)],
                      ] as [string, ReactNode][])
                    : []),
                ]}
              />
            </Card>
            {resource === 'apartments' && (
              <Card>
                <div className="section-title">
                  <h2>Thành viên cư trú</h2>
                  {canWrite && (
                    <Button variant="secondary" onClick={() => setAction('transfer')}>
                      Đổi chủ sở hữu
                    </Button>
                  )}
                </div>
                <QueryState query={members}>
                  <DataTable
                    columns={[
                      { key: 'name', title: 'Họ và tên', render: (r) => r.fullName },
                      { key: 'phone', title: 'Điện thoại', render: (r) => r.phone },
                      {
                        key: 'relation',
                        title: 'Quan hệ',
                        render: (r) => <Badge value={r.relation} />,
                      },
                    ]}
                    rows={members.data || []}
                    getKey={(r) => r.id}
                    caption="Thành viên căn hộ"
                  />
                </QueryState>
              </Card>
            )}
            {resource === 'residents' && canWrite && (
              <Card>
                <h2>Liên kết tài khoản</h2>
                <p className="text-muted mt-2 mb-5">
                  {row.userId
                    ? 'Hồ sơ đã liên kết với tài khoản cư dân.'
                    : 'Hồ sơ chưa được liên kết với tài khoản đăng nhập.'}
                </p>
                <div className="flex gap-3 flex-wrap">
                  <Button onClick={() => setAction('link')}>Liên kết / thay đổi tài khoản</Button>
                  {!!row.userId && (
                    <Button variant="secondary" onClick={() => setAction('unlink')}>
                      Bỏ liên kết
                    </Button>
                  )}
                </div>
              </Card>
            )}
            {resource === 'devices' && canWrite && (
              <Card>
                <h2>Lịch bảo trì thiết bị</h2>
                <p className="text-muted mt-2 mb-5">
                  Theo dõi công việc và chi phí thực hiện cho thiết bị này.
                </p>
                <LinkButton to={`/maintenance?deviceId=${id}`} variant="secondary">
                  Xem lịch bảo trì
                </LinkButton>
              </Card>
            )}
            {resource === 'users' && me.role === 'ADMIN' && (
              <Card>
                <h2>Khôi phục tài khoản</h2>
                <p className="text-muted mt-2 mb-5">
                  Cấp mã dùng một lần, hiệu lực 15 phút. Xác minh chủ tài khoản trước khi cấp.
                </p>
                <Button variant="secondary" onClick={() => setAction('reset')}>
                  Cấp mã khôi phục
                </Button>
              </Card>
            )}
          </div>
        )}
      </QueryState>
      {row && action === 'edit' && (
        <FormModal
          title={`Chỉnh sửa ${config.singular}`}
          fields={config.fields}
          defaults={valuesOf(row, config.fields)}
          onClose={() => setAction('')}
          onSubmit={async (data) => {
            await api(`${config.path}/${id}`, { method: 'PUT', data })
            await refresh()
            toast.success('Đã lưu thay đổi.')
          }}
        />
      )}
      {row && action === 'delete' && (
        <Confirm
          title={`Xóa ${config.singular}?`}
          description={`Bạn đang xóa ${String(row[config.label])}. Hệ thống sẽ từ chối nếu bản ghi đang được tham chiếu.`}
          danger
          onClose={() => setAction('')}
          onConfirm={async () => {
            await api(`${config.path}/${id}`, { method: 'DELETE' })
            await refresh()
            toast.success('Đã xóa bản ghi.')
            navigate(config.path)
          }}
        />
      )}
      {action === 'transfer' && (
        <FormModal
          title="Đổi chủ sở hữu căn hộ"
          description="Quyền chủ sở hữu cũ sẽ được thu hồi. Các quyền cư trú khác vẫn được xét theo hồ sơ cư dân."
          fields={[
            required('newOwnerId', 'Chủ sở hữu mới', {
              remote: { path: '/users', label: 'username', params: { role: 'RESIDENT' } },
              wide: true,
            }),
          ]}
          onClose={() => setAction('')}
          onSubmit={async (data) => {
            await api(`/apartments/${id}/owner`, { method: 'PATCH', data })
            await refresh()
            toast.success('Đã đổi chủ sở hữu.')
          }}
        />
      )}
      {action === 'link' && (
        <FormModal
          title="Liên kết tài khoản cư dân"
          fields={[
            required('userId', 'Tài khoản RESIDENT', {
              remote: { path: '/users', label: 'username', params: { role: 'RESIDENT' } },
              wide: true,
            }),
          ]}
          onClose={() => setAction('')}
          onSubmit={async (data) => {
            await api(`/residents/${id}/account`, { method: 'PUT', data })
            await refresh()
            toast.success('Đã liên kết tài khoản.')
          }}
        />
      )}
      {action === 'unlink' && (
        <Confirm
          title="Bỏ liên kết tài khoản?"
          description="Tài khoản này sẽ không còn nhận quyền truy cập căn hộ từ hồ sơ cư dân này."
          onClose={() => setAction('')}
          onConfirm={async () => {
            await api(`/residents/${id}/account`, { method: 'PUT', data: { userId: null } })
            await refresh()
          }}
        />
      )}
      {action === 'reset' && (
        <Confirm
          title="Cấp mã khôi phục một lần?"
          description="Hãy xác minh chủ tài khoản. Mã mới sẽ thay thế mã khôi phục cũ và chỉ hiển thị trong phiên này."
          onClose={() => setAction('')}
          onConfirm={async () => {
            const result = await api<{ token: string; expiresAt: string }>(
              `/auth/users/${id}/password-reset-token`,
              { method: 'POST' },
            )
            setReset(result)
            setCopied(false)
          }}
        />
      )}
      {reset && (
        <ReadModal title="Mã khôi phục đã sẵn sàng" onClose={() => setReset(null)}>
          <p className="text-muted mt-2">Hạn sử dụng: {date(reset.expiresAt, true)}</p>
          <pre className="p-5 bg-canvas rounded-xl whitespace-pre-wrap break-all my-5 select-all">
            {reset.token}
          </pre>
          <Notice tone="warning">
            Chuyển mã riêng cho chủ tài khoản. Mã không hiển thị lại sau khi đóng.
          </Notice>
          <div className="form-footer">
            <Button
              variant="secondary"
              onClick={async () => {
                try {
                  await navigator.clipboard.writeText(reset.token)
                  setCopied(true)
                } catch {
                  toast.error('Không sao chép được. Vui lòng chọn và sao chép mã thủ công.')
                }
              }}
            >
              {copied ? 'Đã sao chép' : 'Sao chép'}
            </Button>
            <Button onClick={() => setReset(null)}>Hoàn tất</Button>
          </div>
        </ReadModal>
      )}
    </>
  )
}
export function DeviceAlertsPage() {
  const [warrantyDays, setWarranty] = useState(30),
    [maintenanceDays, setMaintenance] = useState(7)
  const query = useQuery({
    queryKey: ['devices', 'alerts', warrantyDays, maintenanceDays],
    queryFn: ({ signal }) =>
      api<DeviceAlerts>('/devices/alerts', { signal, params: { warrantyDays, maintenanceDays } }),
  })
  return (
    <>
      <PageHeader
        title="Cảnh báo thiết bị"
        description="Theo dõi thiết bị đã hoặc sắp hết bảo hành, đến hạn bảo trì."
        back="/devices"
      />
      <div className="filters">
        <label>
          Bảo hành trong (ngày){' '}
          <input
            type="number"
            min={0}
            max={365}
            value={warrantyDays}
            onChange={(e) => setWarranty(Math.max(0, Math.min(365, Number(e.target.value))))}
          />
        </label>
        <label>
          Bảo trì trong (ngày){' '}
          <input
            type="number"
            min={0}
            max={365}
            value={maintenanceDays}
            onChange={(e) => setMaintenance(Math.max(0, Math.min(365, Number(e.target.value))))}
          />
        </label>
      </div>
      <QueryState query={query}>
        <div className="stack">
          {(['warrantyAlerts', 'maintenanceAlerts'] as const).map((key, i) => (
            <Card key={key}>
              <h2 className="mb-4">
                {i === 0 ? 'Bảo hành sắp kết thúc' : 'Đến hạn bảo trì'} ·{' '}
                {query.data?.[key].length || 0}
              </h2>
              <DataTable
                rows={query.data?.[key] || []}
                caption={i === 0 ? 'Cảnh báo bảo hành' : 'Cảnh báo bảo trì'}
                getKey={(d) => d.id}
                columns={[
                  {
                    key: 'device',
                    title: 'Thiết bị',
                    render: (d) => (
                      <Link to={`/devices/${d.id}`} className="table-link">
                        {d.deviceName}
                      </Link>
                    ),
                  },
                  { key: 'location', title: 'Vị trí', render: (d) => d.location },
                  {
                    key: 'date',
                    title: i === 0 ? 'Ngày hết bảo hành' : 'Ngày bảo trì',
                    render: (d) => date(i === 0 ? d.warrantyExpiry : d.nextMaintenanceDate),
                  },
                  {
                    key: 'days',
                    title: 'Thời gian còn lại',
                    render: (d) => {
                      const days = i === 0 ? d.daysUntilWarrantyExpiry : d.daysUntilMaintenance
                      return days == null ? (
                        'Chưa xác định'
                      ) : days < 0 ? (
                        <span className="text-danger">Quá {Math.abs(days)} ngày</span>
                      ) : (
                        `${days} ngày`
                      )
                    },
                  },
                ]}
              />
            </Card>
          ))}
        </div>
      </QueryState>
    </>
  )
}
