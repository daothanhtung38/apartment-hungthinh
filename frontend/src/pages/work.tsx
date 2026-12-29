import { useLive } from '../lib/live'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { api } from '../lib/api'
import { date, money, options, today } from '../lib/format'
import { managers } from '../lib/permissions'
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
  Notice,
  PageHeader,
  Pagination,
  QueryState,
  type Column,
  type Field,
} from '../components/ui'
import type { Feedback, Maintenance, Page } from '../lib/types'
import { FeedbackThread } from './operations'
const maintenanceFields: Field[] = [
  {
    name: 'description',
    label: 'Nội dung bảo trì',
    type: 'textarea',
    required: true,
    maxLength: 5000,
    wide: true,
  },
  { name: 'scheduledDate', label: 'Ngày dự kiến', type: 'date', required: true },
  {
    name: 'technicianId',
    label: 'Kỹ thuật viên',
    remote: { path: '/maintenances/technicians', label: 'username' },
  },
  { name: 'maintenanceType', label: 'Loại bảo trì', maxLength: 50 },
  { name: 'notes', label: 'Ghi chú', type: 'textarea', maxLength: 500, wide: true },
]
const feedbackFields: Field[] = [
  { name: 'apartmentNumber', label: 'Căn hộ', required: true, type: 'select' },
  {
    name: 'category',
    label: 'Danh mục',
    required: true,
    type: 'select',
    options: options(['MAINTENANCE', 'COMPLAINT', 'SUGGESTION', 'EMERGENCY', 'OTHER']),
  },
  { name: 'title', label: 'Tiêu đề', required: true, maxLength: 200, wide: true },
  {
    name: 'content',
    label: 'Nội dung chi tiết',
    required: true,
    type: 'textarea',
    maxLength: 5000,
    wide: true,
  },
]
export function WorkList({ kind }: { kind: 'maintenance' | 'feedback' }) {
  const me = useMe(),
    navigate = useNavigate(),
    apartment = useApartment(),
    management = managers.includes(me.role),
    maintenance = kind === 'maintenance',
    path = maintenance ? '/maintenances' : '/feedbacks',
    state = useListParams(),
    [creating, setCreating] = useState(state.search.get('create') === '1'),
    qc = useQueryClient()
  const params = {
    ...(!maintenance
      ? { paged: true, page: state.page, size: state.size, q: state.q, sort: state.sort }
      : {}),
    status: state.search.get('status') || undefined,
    fromDate: state.search.get('fromDate') || undefined,
    toDate: state.search.get('toDate') || undefined,
    ...(maintenance
      ? { deviceId: state.search.get('deviceId') || undefined }
      : { category: state.search.get('category') || undefined }),
  }
  const query = useQuery({
      queryKey: [kind, params],
      staleTime: maintenance ? undefined : 0,
      refetchOnWindowFocus: !maintenance,
      refetchInterval: () => (maintenance ? false : useLive.getState().connected ? 60000 : 15000),
      queryFn: ({ signal }) =>
        api<(Feedback | Maintenance)[] | Page<Feedback>>(path, { signal, params }),
    }),
    all = (Array.isArray(query.data) ? query.data : query.data?.content || []).filter(
      (r) =>
        !state.q ||
        JSON.stringify(r).toLocaleLowerCase('vi').includes(state.q.toLocaleLowerCase('vi')),
    ),
    rows = Array.isArray(query.data)
      ? all.slice(state.page * state.size, (state.page + 1) * state.size)
      : all,
    total = Array.isArray(query.data) ? all.length : query.data?.totalElements || 0
  const columns: Column<Feedback | Maintenance>[] = maintenance
    ? [
        {
          key: 'description',
          title: 'Công việc',
          render: (r) => (
            <Link className="cell-title" to={`/maintenance/${r.id}`}>
              {(r as Maintenance).description}
              <div className="cell-subtitle">{date((r as Maintenance).scheduledDate)}</div>
            </Link>
          ),
        },
        {
          key: 'device',
          title: 'Thiết bị / Vị trí',
          render: (r) => (
            <>
              {(r as Maintenance).deviceName}
              <div className="cell-subtitle">{(r as Maintenance).location}</div>
            </>
          ),
        },
        {
          key: 'staff',
          title: 'Kỹ thuật viên',
          render: (r) => (r as Maintenance).technicianUsername || 'Chưa phân công',
        },
        { key: 'cost', title: 'Chi phí', render: (r) => money((r as Maintenance).cost) },
      ]
    : [
        {
          key: 'title',
          title: 'Nội dung phản ánh',
          render: (r) => (
            <Link className="cell-title" to={`/feedback/${r.id}`}>
              {(r as Feedback).title}
              <div className="cell-subtitle">
                {(r as Feedback).categoryDisplay} · {date((r as Feedback).createTime)}
              </div>
            </Link>
          ),
        },
        { key: 'apartment', title: 'Căn hộ', render: (r) => (r as Feedback).apartmentNumber },
        { key: 'sender', title: 'Người gửi', render: (r) => (r as Feedback).residentUsername },
        {
          key: 'staff',
          title: 'Người xử lý',
          render: (r) => (r as Feedback).assignedToUsername || 'Chưa phân công',
        },
      ]
  columns.push(
    {
      key: 'status',
      title: 'Trạng thái',
      render: (r) => <Badge value={r.status} label={r.statusDisplay} />,
    },
    {
      key: 'detail',
      title: 'Thao tác',
      render: (r) => (
        <Link to={`/${kind}/${r.id}`} className="table-link">
          Chi tiết →
        </Link>
      ),
    },
  )
  const title = maintenance
    ? me.role === 'TECHNICIAN'
      ? 'Công việc của tôi'
      : 'Bảo trì thiết bị'
    : me.role === 'RESIDENT'
      ? 'Phản ánh của tôi'
      : management
        ? 'Phản ánh cư dân'
        : 'Phản ánh được giao'
  return (
    <>
      <PageHeader
        title={title}
        description={
          maintenance
            ? 'Lập lịch, phân công và theo dõi tiến độ thực hiện.'
            : me.role === 'RESIDENT'
              ? 'Theo dõi các phản ánh bạn đã gửi và phản hồi từ BQL.'
              : 'Tiếp nhận ý kiến và phối hợp xử lý cùng cư dân.'
        }
      >
        {!maintenance && (
          <Button
            variant="secondary"
            pending={query.isFetching}
            onClick={() => void query.refetch()}
          >
            Làm mới
          </Button>
        )}
        {(maintenance ? management : me.role === 'RESIDENT') && (
          <Button disabled={!maintenance && !apartment} onClick={() => setCreating(true)}>
            <Icon name="plus" tone="white" />
            {maintenance ? 'Lập lịch bảo trì' : 'Gửi phản ánh'}
          </Button>
        )}
      </PageHeader>
      {me.role === 'RESIDENT' && !apartment && (
        <div className="mb-5">
          <Notice>Liên hệ BQL để liên kết căn hộ trước khi gửi phản ánh.</Notice>
        </div>
      )}
      <div className="filters">
        <input
          type="search"
          aria-label="Tìm kiếm công việc"
          placeholder={maintenance ? 'Tìm thiết bị, công việc…' : 'Tìm căn hộ, nội dung…'}
          value={state.q}
          onChange={(e) => state.set('q', e.target.value)}
        />
        <select
          aria-label="Trạng thái"
          value={params.status || ''}
          onChange={(e) => state.set('status', e.target.value)}
        >
          <option value="">Tất cả trạng thái</option>
          {options(
            maintenance
              ? ['SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED']
              : ['PENDING', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'],
          ).map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
        {!maintenance && (
          <select
            aria-label="Danh mục"
            value={state.search.get('category') || ''}
            onChange={(e) => state.set('category', e.target.value)}
          >
            <option value="">Tất cả danh mục</option>
            {options(['MAINTENANCE', 'COMPLAINT', 'SUGGESTION', 'EMERGENCY', 'OTHER']).map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        )}
        <input
          type="date"
          aria-label="Từ ngày"
          value={params.fromDate || ''}
          onChange={(e) => state.set('fromDate', e.target.value)}
        />
        <input
          type="date"
          aria-label="Đến ngày"
          value={params.toDate || ''}
          onChange={(e) => state.set('toDate', e.target.value)}
        />
      </div>
      <Card className="card-flush">
        <QueryState query={query}>
          <DataTable rows={rows} columns={columns} getKey={(r) => r.id} caption={title} />
          <Pagination
            page={state.page}
            size={state.size}
            total={total}
            totalPages={Math.ceil(total / state.size)}
            onChange={(p) => state.set('page', p)}
          />
        </QueryState>
      </Card>
      {creating && (maintenance ? management : me.role === 'RESIDENT') && (
        <FormModal
          title={maintenance ? 'Lập lịch bảo trì' : 'Gửi phản ánh mới'}
          submitLabel={maintenance ? 'Tạo lịch bảo trì' : 'Gửi phản ánh'}
          defaults={
            maintenance
              ? { scheduledDate: today() }
              : { apartmentNumber: apartment?.apartmentNumber || '' }
          }
          fields={
            maintenance
              ? [
                  {
                    name: 'deviceId',
                    label: 'Thiết bị',
                    required: true,
                    remote: { path: '/devices', label: 'deviceName' },
                  },
                  ...maintenanceFields,
                ]
              : feedbackFields.map((f) =>
                  f.name === 'apartmentNumber'
                    ? {
                        ...f,
                        options: me.apartments.map((a) => ({
                          value: a.apartmentNumber,
                          label: a.apartmentNumber,
                        })),
                      }
                    : f,
                )
          }
          onClose={() => setCreating(false)}
          onSubmit={async (data) => {
            await api(path, { method: 'POST', data })
            await qc.invalidateQueries({ queryKey: [kind] })
            await qc.invalidateQueries({ queryKey: ['overview'] })
            // A new PENDING submission can be hidden by an old status/category/date/search filter.
            if (!maintenance) navigate('/feedback', { replace: true })
            toast.success(maintenance ? 'Đã tạo lịch bảo trì.' : 'Đã gửi phản ánh.')
          }}
        />
      )}
    </>
  )
}
export function MaintenanceDetailPage() {
  const { id } = useParams(),
    me = useMe(),
    management = managers.includes(me.role),
    [action, setAction] = useState(''),
    qc = useQueryClient()
  const query = useQuery({
      queryKey: ['maintenance', 'detail', id],
      queryFn: ({ signal }) => api<Maintenance>(`/maintenances/${id}`, { signal }),
    }),
    job = query.data
  const update = async (suffix: string, data: unknown, method: 'PATCH' | 'PUT' = 'PATCH') => {
    await api(`/maintenances/${id}${suffix}`, { method, data })
    await Promise.all(
      ['maintenance', 'devices', 'financial', 'overview'].map((key) =>
        qc.invalidateQueries({ queryKey: [key] }),
      ),
    )
    toast.success('Đã cập nhật công việc.')
  }
  const open = job && !['COMPLETED', 'CANCELLED'].includes(job.status)
  return (
    <>
      <PageHeader
        title={job?.description || 'Chi tiết bảo trì'}
        description={job ? `${job.deviceName} · ${job.location || 'Chưa cập nhật vị trí'}` : ''}
        back="/maintenance"
      >
        {management && job?.status === 'SCHEDULED' && (
          <Button variant="secondary" onClick={() => setAction('edit')}>
            Chỉnh sửa lịch
          </Button>
        )}
        {management && open && (
          <Button variant="ghost" onClick={() => setAction('cancel')}>
            Hủy công việc
          </Button>
        )}
      </PageHeader>
      <QueryState query={query}>
        {job && (
          <div className="stack">
            <div>
              <Badge value={job.status} label={job.statusDisplay} />
            </div>
            <div className="detail-grid">
              <Card>
                <h2>Thông tin công việc</h2>
                <DetailList
                  items={[
                    [
                      'Thiết bị',
                      <Link className="text-primary" to={`/devices/${job.deviceId}`}>
                        {job.deviceName}
                      </Link>,
                    ],
                    ['Vị trí', job.location],
                    ['Ngày dự kiến', date(job.scheduledDate)],
                    ['Loại bảo trì', job.maintenanceType],
                    ['Kỹ thuật viên', job.technicianUsername || 'Chưa phân công'],
                    ['Ngày hoàn thành', date(job.completedDate)],
                    ['Chi phí thực tế', money(job.cost)],
                  ]}
                />
              </Card>
              <Card>
                <h2>Tiến độ thực hiện</h2>
                <div className="my-6 stack">
                  {['SCHEDULED', 'IN_PROGRESS', 'COMPLETED'].map((s, i) => (
                    <div className="flex gap-3 items-center" key={s}>
                      <span
                        className={`w-8 h-8 rounded-full flex items-center justify-center ${job.status === s ? 'bg-primary text-white' : 'bg-canvas text-muted'}`}
                      >
                        {i + 1}
                      </span>
                      <span>{options([s])[0].label}</span>
                    </div>
                  ))}
                </div>
                <div className="stack">
                  {management && open && (
                    <Button variant="secondary" onClick={() => setAction('assign')}>
                      {job.technicianId ? 'Đổi người phụ trách' : 'Phân công kỹ thuật viên'}
                    </Button>
                  )}
                  {job.status === 'SCHEDULED' && (
                    <Button disabled={!job.technicianId} onClick={() => setAction('start')}>
                      Bắt đầu công việc
                    </Button>
                  )}
                  {job.status === 'IN_PROGRESS' && (
                    <Button onClick={() => setAction('complete')}>Hoàn thành công việc</Button>
                  )}
                  {management && ['IN_PROGRESS', 'COMPLETED'].includes(job.status) && (
                    <Button variant="secondary" onClick={() => setAction('cost')}>
                      Cập nhật chi phí
                    </Button>
                  )}
                </div>
                {open && !job.technicianId && (
                  <p className="prose-note mt-4">Cần phân công kỹ thuật viên trước khi bắt đầu.</p>
                )}
              </Card>
            </div>
            <Card>
              <h2>Ghi chú công việc</h2>
              <p className="content-text">{job.notes || 'Chưa có ghi chú.'}</p>
            </Card>
          </div>
        )}
      </QueryState>
      {job && action === 'edit' && (
        <FormModal
          title="Chỉnh sửa lịch bảo trì"
          fields={maintenanceFields}
          defaults={{
            description: job.description,
            scheduledDate: job.scheduledDate,
            technicianId: job.technicianId || '',
            maintenanceType: job.maintenanceType || '',
            notes: job.notes || '',
          }}
          onClose={() => setAction('')}
          onSubmit={(values) => update('', values, 'PUT')}
        />
      )}
      {action === 'assign' && (
        <FormModal
          title="Phân công kỹ thuật viên"
          fields={[
            {
              name: 'technicianId',
              label: 'Kỹ thuật viên',
              required: true,
              remote: { path: '/maintenances/technicians', label: 'username' },
              wide: true,
            },
          ]}
          onClose={() => setAction('')}
          onSubmit={(values) => update('/assignment', values)}
        />
      )}
      {action === 'start' && (
        <Confirm
          title="Bắt đầu công việc?"
          description="Thiết bị sẽ chuyển sang trạng thái Đang bảo trì trong thời gian thực hiện."
          onClose={() => setAction('')}
          onConfirm={() => update('/status', { status: 'IN_PROGRESS' })}
        />
      )}
      {action === 'cancel' && (
        <Confirm
          title="Hủy công việc bảo trì?"
          description="Công việc đã hủy không thể mở lại. Kiểm tra nội dung trước khi xác nhận."
          danger
          onClose={() => setAction('')}
          onConfirm={() => update('/status', { status: 'CANCELLED' })}
        />
      )}
      {job && action === 'complete' && (
        <FormModal
          title="Hoàn thành công việc"
          description="Nhập chi phí thực tế, kể cả khi miễn phí (0 đồng). Ngày bảo trì gần nhất của thiết bị sẽ được cập nhật."
          fields={[
            {
              name: 'completedDate',
              label: 'Ngày hoàn thành',
              type: 'date',
              required: true,
              validate: (value) =>
                String(value) <= today() || 'Ngày hoàn thành không được ở tương lai.',
            },
            {
              name: 'cost',
              label: 'Chi phí thực tế (đ)',
              type: 'number',
              required: true,
              min: 0,
              max: 9999999999999.99,
              step: '0.01',
            },
            {
              name: 'notes',
              label: 'Ghi chú kết quả',
              type: 'textarea',
              maxLength: 500,
              wide: true,
            },
          ]}
          defaults={{ completedDate: today(), cost: job.cost ?? 0, notes: job.notes || '' }}
          onClose={() => setAction('')}
          onSubmit={(values) => update('/status', { ...values, status: 'COMPLETED' })}
        />
      )}
      {job && action === 'cost' && (
        <FormModal
          title="Cập nhật chi phí bảo trì"
          fields={[
            {
              name: 'cost',
              label: 'Chi phí thực tế (đ)',
              type: 'number',
              required: true,
              min: 0,
              max: 9999999999999.99,
              step: '0.01',
              wide: true,
            },
          ]}
          defaults={{ cost: job.cost ?? 0 }}
          onClose={() => setAction('')}
          onSubmit={(values) => update('/cost', values)}
        />
      )}
    </>
  )
}
export function FeedbackDetailPage() {
  const { id } = useParams(),
    me = useMe(),
    management = managers.includes(me.role),
    resident = me.role === 'RESIDENT',
    [action, setAction] = useState(''),
    qc = useQueryClient()
  const query = useQuery({
      queryKey: ['feedback', 'detail', id],
      staleTime: 0,
      refetchOnWindowFocus: true,
      refetchInterval: () => (useLive.getState().connected ? 60000 : 15000),
      queryFn: ({ signal }) => api<Feedback>(`/feedbacks/${id}`, { signal }),
    }),
    item = query.data
  const update = async (suffix: string, data: unknown) => {
    await api(`/feedbacks/${id}/${suffix}`, { method: 'PATCH', data })
    await qc.invalidateQueries({ queryKey: ['feedback'] })
    await qc.invalidateQueries({ queryKey: ['overview'] })
    toast.success('Đã cập nhật phản ánh.')
  }
  const next =
    item?.status === 'PENDING'
      ? 'IN_PROGRESS'
      : item?.status === 'IN_PROGRESS'
        ? 'RESOLVED'
        : item?.status === 'RESOLVED'
          ? 'CLOSED'
          : null
  return (
    <>
      <PageHeader
        title={item?.title || 'Chi tiết phản ánh'}
        description={item ? `Căn hộ ${item.apartmentNumber} · ${date(item.createTime, true)}` : ''}
        back="/feedback"
      />
      <QueryState query={query}>
        {item && (
          <div className="stack">
            <div className="flex gap-3">
              <Badge value={item.status} label={item.statusDisplay} />
              <Badge value={item.category} label={item.categoryDisplay} />
            </div>
            <div className="detail-grid">
              <Card>
                <h2>Nội dung phản ánh</h2>
                <p className="content-text">{item.content}</p>
                <p className="text-muted text-sm mt-6 pt-5 border-t border-line">
                  Người gửi: {item.residentUsername} · Căn hộ {item.apartmentNumber}
                </p>
              </Card>
              <Card>
                <h2>Xử lý phản ánh</h2>
                <DetailList
                  items={[
                    ['Người phụ trách', item.assignedToUsername || 'Chưa phân công'],
                    ['Cập nhật gần nhất', date(item.lastModifiedTime, true)],
                  ]}
                />
                <div className="stack mt-6">
                  {management && ['PENDING', 'IN_PROGRESS'].includes(item.status) && (
                    <Button variant="secondary" onClick={() => setAction('assign')}>
                      {item.assignedToId ? 'Đổi người xử lý' : 'Phân công xử lý'}
                    </Button>
                  )}
                  {next &&
                    ((resident && next === 'CLOSED') ||
                      (!resident && (next !== 'CLOSED' || management))) && (
                      <Button
                        disabled={!resident && next !== 'CLOSED' && !item.assignedToId}
                        onClick={() => setAction('status')}
                      >
                        {next === 'IN_PROGRESS'
                          ? 'Bắt đầu xử lý'
                          : next === 'RESOLVED'
                            ? 'Xác nhận đã xử lý'
                            : 'Xác nhận đóng phản ánh'}
                      </Button>
                    )}
                  {management && item.status === 'PENDING' && (
                    <Button variant="ghost" onClick={() => setAction('reject')}>
                      Từ chối và đóng
                    </Button>
                  )}
                </div>
              </Card>
            </div>
            <Card>
              <div className="section-title">
                <h2>Phản hồi hiện tại</h2>
                {!resident && item.status !== 'CLOSED' && (
                  <Button onClick={() => setAction('response')}>Cập nhật phản hồi</Button>
                )}
              </div>
              <div className="bg-canvas rounded-xl p-5">
                <p className="whitespace-pre-wrap leading-8">
                  {item.response || 'BQL chưa có phản hồi.'}
                </p>
              </div>
              <p className="prose-note mt-4">
                Cập nhật gần nhất: {date(item.lastModifiedTime, true)}
              </p>
            </Card>
            <FeedbackThread id={item.id} closed={item.status === 'CLOSED'} />
          </div>
        )}
      </QueryState>
      {action === 'assign' && (
        <FormModal
          title="Phân công xử lý phản ánh"
          fields={[
            {
              name: 'assignedToId',
              label: 'Người xử lý',
              required: true,
              remote: { path: '/feedbacks/assignees', label: 'username' },
              wide: true,
            },
          ]}
          onClose={() => setAction('')}
          onSubmit={(values) => update('assignment', values)}
        />
      )}
      {item && action === 'response' && (
        <FormModal
          title="Phản hồi cư dân"
          description="Nội dung mới sẽ thay thế phản hồi hiện tại."
          fields={[
            {
              name: 'response',
              label: 'Nội dung phản hồi',
              type: 'textarea',
              required: true,
              maxLength: 5000,
              wide: true,
            },
          ]}
          defaults={{ response: item.response || '' }}
          onClose={() => setAction('')}
          onSubmit={(values) => update('response', values)}
        />
      )}
      {item &&
        action === 'status' &&
        (resident ? (
          <Confirm
            title="Xác nhận đóng phản ánh?"
            description="Bạn xác nhận vấn đề đã được xử lý. Phản ánh đã đóng không thể chỉnh sửa."
            onClose={() => setAction('')}
            onConfirm={() => update('status', { status: 'CLOSED' })}
          />
        ) : (
          <FormModal
            title={
              next === 'IN_PROGRESS'
                ? 'Bắt đầu xử lý'
                : next === 'RESOLVED'
                  ? 'Xác nhận đã xử lý'
                  : 'Đóng phản ánh'
            }
            description="Cập nhật theo tiến độ thực tế. Cần có phản hồi trước khi hoàn tất xử lý."
            fields={[
              {
                name: 'response',
                label: 'Phản hồi cho cư dân',
                type: 'textarea',
                maxLength: 5000,
                required: next === 'RESOLVED',
                wide: true,
              },
            ]}
            defaults={{ response: item.response || '' }}
            onClose={() => setAction('')}
            onSubmit={(values) => update('status', { ...values, status: next })}
          />
        ))}
      {item && action === 'reject' && (
        <FormModal
          title="Từ chối và đóng phản ánh"
          fields={[
            {
              name: 'response',
              label: 'Lý do phản hồi cho cư dân',
              type: 'textarea',
              required: true,
              maxLength: 5000,
              wide: true,
            },
          ]}
          onClose={() => setAction('')}
          onSubmit={(values) => update('status', { ...values, status: 'CLOSED' })}
        />
      )}
    </>
  )
}
