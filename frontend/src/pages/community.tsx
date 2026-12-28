import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import {
  addMonths,
  eachDayOfInterval,
  endOfDay,
  endOfMonth,
  endOfWeek,
  format,
  isSameDay,
  isSameMonth,
  parseISO,
  startOfDay,
  startOfMonth,
  startOfWeek,
} from 'date-fns'
import { vi } from 'date-fns/locale'
import { toast } from 'sonner'
import { api, toApiError } from '../lib/api'
import { cn, date, localDateTime, options } from '../lib/format'
import { managers } from '../lib/permissions'
import { useListParams } from '../lib/hooks'
import { useMe } from '../components/layout'
import {
  Badge,
  Button,
  Card,
  Confirm,
  DetailList,
  Empty,
  FormModal,
  Icon,
  LinkButton,
  Notice,
  PageHeader,
  Pagination,
  QueryState,
  type Field,
} from '../components/ui'
import type { Event, FormValues, Notification, NotificationTarget } from '../lib/types'
export function NotificationsPage() {
  const me = useMe(),
    state = useListParams(),
    params = {
      priority: state.search.get('priority') || undefined,
      targetType: me.role === 'RESIDENT' ? undefined : state.search.get('targetType') || undefined,
      fromDate: state.search.get('fromDate') || undefined,
      toDate: state.search.get('toDate') || undefined,
    }
  const query = useQuery({
      queryKey: ['notifications', me.role, params],
      queryFn: ({ signal }) =>
        api<Notification[]>(me.role === 'RESIDENT' ? '/notifications/me' : '/notifications', {
          signal,
          params,
        }),
    }),
    all = (query.data || []).filter(
      (n) =>
        !state.q ||
        `${n.title} ${n.content}`.toLocaleLowerCase('vi').includes(state.q.toLocaleLowerCase('vi')),
    ),
    items = all.slice(state.page * state.size, (state.page + 1) * state.size)
  return (
    <>
      <PageHeader
        title="Thông báo"
        description={
          me.role === 'RESIDENT'
            ? 'Các thông báo đã được gửi tới tài khoản của bạn.'
            : 'Gửi thông tin đến đúng khu vực và nhóm cư dân.'
        }
      >
        {managers.includes(me.role) && (
          <LinkButton to="/notifications/new">
            <Icon name="plus" tone="white" />
            Gửi thông báo
          </LinkButton>
        )}
      </PageHeader>
      <div className="filters">
        <input
          aria-label="Tìm thông báo"
          type="search"
          placeholder="Tìm trong các thông báo…"
          value={state.q}
          onChange={(e) => state.set('q', e.target.value)}
        />
        <select
          aria-label="Mức độ ưu tiên"
          value={params.priority || ''}
          onChange={(e) => state.set('priority', e.target.value)}
        >
          <option value="">Tất cả mức ưu tiên</option>
          {options(['NORMAL', 'HIGH', 'URGENT']).map((o) => (
            <option value={o.value} key={o.value}>
              {o.label}
            </option>
          ))}
        </select>
        {managers.includes(me.role) && (
          <select
            aria-label="Phạm vi thông báo"
            value={params.targetType || ''}
            onChange={(e) => state.set('targetType', e.target.value)}
          >
            <option value="">Tất cả phạm vi</option>
            {options(['ALL', 'BLOCK', 'FLOOR', 'APARTMENT']).map((o) => (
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
      <QueryState query={query}>
        <div className="stack">
          {!items.length && (
            <Card>
              <Empty title="Chưa có thông báo" />
            </Card>
          )}
          {items.map((n) => (
            <Link to={`/notifications/${n.id}`} key={n.id} className="card list-card">
              <div className="flex items-start gap-5">
                <span className="rounded-xl bg-mint p-3">
                  <Icon name="bell" tone="primary" />
                </span>
                <div className="flex-1 min-w-0">
                  <div className="flex justify-between gap-3 flex-wrap">
                    <h2>{n.title}</h2>
                    <Badge value={n.priority} label={n.priorityDisplay} />
                  </div>
                  <p className="text-muted my-4 line-clamp-2">{n.content}</p>
                  <div className="flex justify-between items-center gap-3 flex-wrap">
                    <Badge
                      label={`${n.targetTypeDisplay}${n.targetValue && n.targetType !== 'APARTMENT' ? ` · ${n.targetValue}` : ''}`}
                    />
                    <p className="text-muted text-xs">{date(n.sendTime, true)}</p>
                  </div>
                </div>
              </div>
            </Link>
          ))}
        </div>
        <Pagination
          page={state.page}
          size={state.size}
          total={all.length}
          totalPages={Math.ceil(all.length / state.size)}
          onChange={(p) => state.set('page', p)}
        />
      </QueryState>
    </>
  )
}
export function NotificationDetailPage() {
  const { id } = useParams()
  const query = useQuery({
      queryKey: ['notifications', 'detail', id],
      queryFn: ({ signal }) => api<Notification>(`/notifications/${id}`, { signal }),
    }),
    item = query.data
  return (
    <>
      <PageHeader title="Thông báo cư dân" back="/notifications" />
      <QueryState query={query}>
        {item && (
          <Card>
            <div className="flex gap-3 mb-7">
              <Badge value={item.priority} label={item.priorityDisplay} />
              <Badge label={item.targetTypeDisplay} />
            </div>
            <h1>{item.title}</h1>
            <p className="text-muted mt-5 border-b border-line pb-6">
              {item.senderUsername} · {date(item.sendTime, true)}
            </p>
            <p className="content-text">{item.content}</p>
          </Card>
        )}
      </QueryState>
    </>
  )
}
interface NotificationForm {
  title: string
  content: string
  targetType: string
  targetValue: string
  targetBlock: string
  priority: string
}
export function NotificationComposePage() {
  const navigate = useNavigate(),
    qc = useQueryClient(),
    [pending, setPending] = useState(false),
    [error, setError] = useState('')
  const {
      register,
      watch,
      setValue,
      handleSubmit,
      formState: { errors },
    } = useForm<NotificationForm>({
      defaultValues: { targetType: 'ALL', priority: 'NORMAL', targetValue: '', targetBlock: '' },
    }),
    scope = watch('targetType'),
    block = watch('targetBlock')
  const targets = useQuery({
      queryKey: ['notification-targets'],
      queryFn: ({ signal }) => api<NotificationTarget[]>('/notifications/targets', { signal }),
    }),
    all = targets.data || [],
    blocks = [...new Set(all.map((a) => a.block).filter(Boolean))].sort(),
    floors = [...new Set(all.filter((a) => !block || a.block === block).map((a) => a.floor))].sort(
      (a, b) => a - b,
    )
  return (
    <>
      <PageHeader
        title="Gửi thông báo"
        description="Thông báo được gửi ngay tới cư dân trong phạm vi đã chọn."
        back="/notifications"
      />
      <Card>
        <h2>Nội dung thông báo</h2>
        <form
          className="mt-6"
          onSubmit={handleSubmit(async (values) => {
            setError('')
            setPending(true)
            try {
              const payload = {
                ...values,
                targetValue: values.targetType === 'ALL' ? null : values.targetValue,
                targetBlock: values.targetType === 'FLOOR' ? values.targetBlock || null : null,
              }
              const result = await api<{ id: string; recipientCount: number }>('/notifications', {
                method: 'POST',
                data: payload,
              })
              await qc.invalidateQueries({ queryKey: ['notifications'] })
              toast.success(`Đã gửi thông báo tới ${result.recipientCount} cư dân.`)
              navigate(`/notifications/${result.id}`)
            } catch (e) {
              setError(toApiError(e).message)
            } finally {
              setPending(false)
            }
          })}
          noValidate
        >
          <div className="form-grid">
            <div className="field field-wide">
              <label htmlFor="notify-title">Tiêu đề *</label>
              <input
                id="notify-title"
                {...register('title', {
                  required: 'Vui lòng nhập tiêu đề.',
                  maxLength: { value: 200, message: 'Tối đa 200 ký tự.' },
                })}
              />
              <small className="field-error">{errors.title?.message}</small>
            </div>
            <div className="field">
              <label htmlFor="notify-scope">Phạm vi gửi</label>
              <select
                id="notify-scope"
                {...register('targetType')}
                onChange={(e) => {
                  setValue('targetType', e.target.value)
                  setValue('targetValue', '')
                  setValue('targetBlock', '')
                }}
              >
                {options(['ALL', 'BLOCK', 'FLOOR', 'APARTMENT']).map((o) => (
                  <option key={o.value} value={o.value}>
                    {o.label}
                  </option>
                ))}
              </select>
            </div>
            <div className="field">
              <label htmlFor="notify-priority">Mức độ ưu tiên</label>
              <select id="notify-priority" {...register('priority')}>
                {options(['NORMAL', 'HIGH', 'URGENT']).map((o) => (
                  <option key={o.value} value={o.value}>
                    {o.label}
                  </option>
                ))}
              </select>
            </div>
            {scope === 'FLOOR' && (
              <div className="field">
                <label htmlFor="notify-block">Block (tùy chọn)</label>
                <select
                  id="notify-block"
                  {...register('targetBlock')}
                  onChange={(e) => {
                    setValue('targetBlock', e.target.value)
                    setValue('targetValue', '')
                  }}
                >
                  <option value="">Tất cả block</option>
                  {blocks.map((b) => (
                    <option key={b} value={b}>
                      {b}
                    </option>
                  ))}
                </select>
              </div>
            )}
            {scope !== 'ALL' && (
              <div className="field">
                <label htmlFor="notify-value">
                  {scope === 'APARTMENT' ? 'Căn hộ' : scope === 'BLOCK' ? 'Block' : 'Tầng'} *
                </label>
                <select
                  id="notify-value"
                  {...register('targetValue', {
                    validate: (v) => scope === 'ALL' || !!v || 'Vui lòng chọn phạm vi nhận.',
                  })}
                >
                  <option value="">Chọn…</option>
                  {scope === 'BLOCK'
                    ? blocks.map((b) => (
                        <option value={b} key={b}>
                          {b}
                        </option>
                      ))
                    : scope === 'FLOOR'
                      ? floors.map((f) => (
                          <option value={f} key={f}>
                            Tầng {f}
                          </option>
                        ))
                      : all.map((a) => (
                          <option key={a.apartmentId} value={a.apartmentId}>
                            {a.apartmentNumber} · {a.block} · Tầng {a.floor}
                          </option>
                        ))}
                </select>
                <small className="field-error">{errors.targetValue?.message}</small>
              </div>
            )}
            <div className="field field-wide">
              <label htmlFor="notify-content">Nội dung *</label>
              <textarea
                id="notify-content"
                rows={8}
                {...register('content', {
                  required: 'Vui lòng nhập nội dung.',
                  maxLength: { value: 10000, message: 'Tối đa 10.000 ký tự.' },
                })}
              />
              <small className="field-error">{errors.content?.message}</small>
            </div>
          </div>
          {targets.isError && <p className="form-error">{toApiError(targets.error).message}</p>}
          {error && (
            <p className="form-error" role="alert">
              {error}
            </p>
          )}
          <Notice tone="warning">
            Kiểm tra nội dung và phạm vi trước khi gửi. Thông báo sẽ được gửi ngay sau khi xác nhận.
          </Notice>
          <div className="form-footer">
            <Button type="button" variant="secondary" onClick={() => navigate('/notifications')}>
              Hủy
            </Button>
            <Button pending={pending} disabled={scope !== 'ALL' && !targets.data}>
              Gửi thông báo
            </Button>
          </div>
        </form>
      </Card>
    </>
  )
}
const eventFields: Field[] = [
  { name: 'title', label: 'Tên sự kiện', required: true, maxLength: 200, wide: true },
  { name: 'startTime', label: 'Thời gian bắt đầu', type: 'datetime-local', required: true },
  {
    name: 'endTime',
    label: 'Thời gian kết thúc',
    type: 'datetime-local',
    validate: (value, values) =>
      !value || String(value) >= String(values.startTime) || 'Thời gian kết thúc phải sau bắt đầu.',
  },
  { name: 'location', label: 'Địa điểm', maxLength: 200 },
  { name: 'eventType', label: 'Loại sự kiện', maxLength: 50, placeholder: 'Họp cư dân, cắt nước…' },
  { name: 'description', label: 'Nội dung', type: 'textarea', maxLength: 10000, wide: true },
  { name: 'isPublic', label: 'Công khai cho cư dân và nhân sự', type: 'checkbox', wide: true },
]
function calendarMonth(value: string | null) {
  return value && /^\d{4}-(0[1-9]|1[0-2])$/.test(value)
    ? parseISO(value + '-01')
    : startOfMonth(new Date())
}
export function EventsPage() {
  const me = useMe(),
    management = managers.includes(me.role),
    state = useListParams(),
    [creating, setCreating] = useState(false),
    qc = useQueryClient(),
    month = calendarMonth(state.search.get('month')),
    visibility = state.search.get('visibility') || '',
    start = startOfMonth(month),
    end = endOfMonth(month)
  const params = {
    fromTime: (state.search.get('fromDate') || format(start, 'yyyy-MM-dd')) + 'T00:00:00',
    toTime: (state.search.get('toDate') || format(end, 'yyyy-MM-dd')) + 'T23:59:59',
    isPublic: management ? (visibility ? visibility === 'true' : undefined) : true,
    eventType: state.search.get('eventType') || undefined,
  }
  const query = useQuery({
      queryKey: ['events', params],
      queryFn: ({ signal }) => api<Event[]>('/events', { signal, params }),
    }),
    events = (query.data || []).filter(
      (e) =>
        !state.q ||
        `${e.title} ${e.description || ''}`
          .toLocaleLowerCase('vi')
          .includes(state.q.toLocaleLowerCase('vi')),
    ),
    days = eachDayOfInterval({
      start: startOfWeek(start, { weekStartsOn: 1 }),
      end: endOfWeek(end, { weekStartsOn: 1 }),
    })
  return (
    <>
      <PageHeader
        title="Lịch sự kiện"
        description={
          management
            ? 'Lịch công khai cho cư dân và lịch nội bộ của BQL.'
            : 'Lịch sự kiện công khai dành cho cư dân và nhân sự.'
        }
      >
        {management && (
          <Button onClick={() => setCreating(true)}>
            <Icon name="plus" tone="white" />
            Tạo sự kiện
          </Button>
        )}
      </PageHeader>
      <div className="filters">
        <input
          type="search"
          placeholder="Tìm sự kiện…"
          aria-label="Tìm sự kiện"
          value={state.q}
          onChange={(e) => state.set('q', e.target.value)}
        />
        <input
          type="month"
          aria-label="Tháng hiển thị"
          value={format(month, 'yyyy-MM')}
          onChange={(e) => state.set('month', e.target.value)}
        />
        <label>
          Từ ngày
          <input
            type="date"
            aria-label="Sự kiện từ ngày"
            value={state.search.get('fromDate') || ''}
            onChange={(e) => state.set('fromDate', e.target.value)}
          />
        </label>
        <label>
          Đến ngày
          <input
            type="date"
            aria-label="Sự kiện đến ngày"
            value={state.search.get('toDate') || ''}
            onChange={(e) => state.set('toDate', e.target.value)}
          />
        </label>
        <input
          aria-label="Loại sự kiện"
          placeholder="Loại sự kiện"
          value={params.eventType || ''}
          onChange={(e) => state.set('eventType', e.target.value)}
        />
        {(state.search.has('fromDate') || state.search.has('toDate')) && (
          <Button
            variant="ghost"
            onClick={() => {
              state.set('fromDate', '')
              state.set('toDate', '')
            }}
          >
            Xóa khoảng ngày
          </Button>
        )}
        {management && (
          <select
            aria-label="Quyền công khai"
            value={visibility}
            onChange={(e) => state.set('visibility', e.target.value)}
          >
            <option value="">Tất cả phạm vi</option>
            <option value="true">Công khai</option>
            <option value="false">Nội bộ BQL</option>
          </select>
        )}
      </div>
      <QueryState query={query}>
        <Card className="mb-6">
          <div className="section-title">
            <h2>{format(month, 'MMMM, yyyy', { locale: vi })}</h2>
            <div className="flex gap-1">
              <Button
                variant="ghost"
                aria-label="Tháng trước"
                onClick={() => state.set('month', format(addMonths(month, -1), 'yyyy-MM'))}
              >
                ←
              </Button>
              <Button
                variant="secondary"
                onClick={() => state.set('month', format(new Date(), 'yyyy-MM'))}
              >
                Hôm nay
              </Button>
              <Button
                variant="ghost"
                aria-label="Tháng sau"
                onClick={() => state.set('month', format(addMonths(month, 1), 'yyyy-MM'))}
              >
                →
              </Button>
            </div>
          </div>
          <div className="calendar-grid">
            {['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map((d) => (
              <div key={d} className="calendar-heading">
                {d}
              </div>
            ))}
            {days.map((day) => (
              <div
                key={day.toISOString()}
                className={cn(
                  'calendar-day',
                  isSameDay(day, new Date()) && 'today',
                  !isSameMonth(day, month) && 'opacity-45',
                )}
              >
                <span className="text-xs">{format(day, 'd')}</span>
                {events
                  .filter(
                    (e) =>
                      parseISO(e.startTime) <= endOfDay(day) &&
                      parseISO(e.endTime || e.startTime) >= startOfDay(day),
                  )
                  .slice(0, 3)
                  .map((e) => (
                    <Link key={e.id} to={`/events/${e.id}`} className="calendar-event">
                      {e.title}
                    </Link>
                  ))}
              </div>
            ))}
          </div>
        </Card>
        <div className="stack">
          {!events.length && (
            <Card>
              <Empty title="Chưa có sự kiện trong tháng" />
            </Card>
          )}
          {events.map((e) => (
            <Link to={`/events/${e.id}`} key={e.id} className="card list-card">
              <div className="flex items-start gap-5">
                <div className="rounded-xl bg-mint text-primary text-center min-w-14 p-3">
                  <strong className="text-2xl">{format(parseISO(e.startTime), 'dd')}</strong>
                  <p className="text-xs">TH{format(parseISO(e.startTime), 'MM')}</p>
                </div>
                <div className="flex-1 min-w-0">
                  <div className="flex gap-3 justify-between flex-wrap">
                    <h2>{e.title}</h2>
                    <Badge
                      value={e.isPublic ? 'ACTIVE' : 'DRAFT'}
                      label={e.isPublic ? 'Công khai' : 'Nội bộ BQL'}
                    />
                  </div>
                  <p className="text-muted mt-3">
                    {date(e.startTime, true)}
                    {e.endTime ? ` → ${date(e.endTime, true)}` : ''}
                  </p>
                  <p className="text-muted mt-2 flex gap-2">
                    <Icon name="pin" size={16} />
                    {e.location || 'Chưa cập nhật địa điểm'}
                  </p>
                </div>
              </div>
            </Link>
          ))}
        </div>
      </QueryState>
      {creating && (
        <FormModal
          title="Tạo sự kiện"
          fields={eventFields}
          defaults={{ isPublic: true }}
          onClose={() => setCreating(false)}
          onSubmit={async (data) => {
            await api('/events', { method: 'POST', data })
            await qc.invalidateQueries({ queryKey: ['events'] })
            toast.success('Đã tạo sự kiện.')
          }}
        />
      )}
    </>
  )
}
export function EventDetailPage() {
  const { id } = useParams(),
    management = managers.includes(useMe().role),
    [action, setAction] = useState(''),
    qc = useQueryClient(),
    navigate = useNavigate()
  const query = useQuery({
      queryKey: ['events', 'detail', id],
      queryFn: ({ signal }) => api<Event>(`/events/${id}`, { signal }),
    }),
    item = query.data
  return (
    <>
      <PageHeader title={item?.title || 'Chi tiết sự kiện'} back="/events">
        {management && (
          <>
            <Button variant="secondary" onClick={() => setAction('edit')}>
              Chỉnh sửa sự kiện
            </Button>
            <Button variant="ghost" onClick={() => setAction('delete')}>
              Xóa sự kiện
            </Button>
          </>
        )}
      </PageHeader>
      <QueryState query={query}>
        {item && (
          <Card>
            <Badge
              value={item.isPublic ? 'ACTIVE' : 'DRAFT'}
              label={item.isPublic ? 'Công khai' : 'Nội bộ BQL'}
            />
            <DetailList
              items={[
                ['Thời gian bắt đầu', date(item.startTime, true)],
                ['Thời gian kết thúc', date(item.endTime, true)],
                ['Địa điểm', item.location],
                ['Loại sự kiện', item.eventType],
                ['Người tạo', item.createdByUsername],
              ]}
            />
            <h2 className="border-t border-line pt-6 mt-6">Nội dung</h2>
            <p className="content-text">{item.description || 'Chưa có mô tả.'}</p>
          </Card>
        )}
      </QueryState>
      {item && action === 'edit' && (
        <FormModal
          title="Chỉnh sửa sự kiện"
          fields={eventFields}
          defaults={
            {
              title: item.title,
              description: item.description || '',
              location: item.location || '',
              eventType: item.eventType || '',
              startTime: localDateTime(item.startTime),
              endTime: localDateTime(item.endTime),
              isPublic: item.isPublic,
            } satisfies FormValues
          }
          onClose={() => setAction('')}
          onSubmit={async (data) => {
            await api(`/events/${id}`, { method: 'PUT', data })
            await qc.invalidateQueries({ queryKey: ['events'] })
            toast.success('Đã cập nhật sự kiện.')
          }}
        />
      )}
      {action === 'delete' && (
        <Confirm
          title="Xóa sự kiện?"
          description={`Sự kiện ${item?.title || ''} sẽ được xóa khỏi lịch.`}
          danger
          onClose={() => setAction('')}
          onConfirm={async () => {
            await api(`/events/${id}`, { method: 'DELETE' })
            await qc.invalidateQueries({ queryKey: ['events'] })
            navigate('/events')
            toast.success('Đã xóa sự kiện.')
          }}
        />
      )}
    </>
  )
}
