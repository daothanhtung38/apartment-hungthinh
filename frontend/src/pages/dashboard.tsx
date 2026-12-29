import { useLive } from '../lib/live'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { addDays, eachDayOfInterval, format, startOfDay } from 'date-fns'
import { vi } from 'date-fns/locale'
import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { api } from '../lib/api'
import { date, money, number, today } from '../lib/format'
import { managers } from '../lib/permissions'
import { useApartment, useMe } from '../components/layout'
import {
  Badge,
  Card,
  DataTable,
  Empty,
  Icon,
  LinkButton,
  Metric,
  Notice,
  PageHeader,
  QueryState,
} from '../components/ui'
import type {
  Apartment,
  DeviceAlerts,
  Event,
  Feedback,
  Financial,
  Invoice,
  InvoiceDetail,
  Maintenance,
  Notification,
  Page,
  Vote,
} from '../lib/types'
export function DashboardPage() {
  const me = useMe()
  return me.role === 'RESIDENT' ? <ResidentDashboard /> : <StaffDashboard />
}
function StaffDashboard() {
  const me = useMe(),
    management = managers.includes(me.role),
    technician = me.role === 'TECHNICIAN',
    accountant = me.role === 'ACCOUNTANT',
    end = today(),
    start = format(addDays(new Date(), -6), 'yyyy-MM-dd')
  const apartments = useQuery({
      queryKey: ['overview', 'apartments'],
      enabled: management,
      queryFn: ({ signal }) => api<Page<Apartment>>('/apartments', { signal, params: { size: 1 } }),
    }),
    occupied = useQuery({
      queryKey: ['overview', 'occupied'],
      enabled: management,
      queryFn: ({ signal }) =>
        api<Page<Apartment>>('/apartments', { signal, params: { size: 1, status: 'OCCUPIED' } }),
    }),
    pending = useQuery({
      queryKey: ['overview', 'feedback-pending'],
      queryFn: ({ signal }) =>
        api<Feedback[]>('/feedbacks', { signal, params: { status: 'PENDING' } }),
    }),
    feedback = useQuery({
      queryKey: ['overview', 'feedback-week', start, end],
      queryFn: ({ signal }) =>
        api<Feedback[]>('/feedbacks', { signal, params: { fromDate: start, toDate: end } }),
    }),
    maintenance = useQuery({
      queryKey: ['overview', 'maintenance', end],
      enabled: !accountant,
      queryFn: ({ signal }) =>
        api<Maintenance[]>('/maintenances', { signal, params: { fromDate: end, toDate: end } }),
    }),
    overdue = useQuery({
      queryKey: ['overview', 'overdue'],
      enabled: !technician,
      queryFn: ({ signal }) =>
        api<Page<Invoice>>('/invoices', { signal, params: { status: 'OVERDUE', size: 1 } }),
    }),
    alerts = useQuery({
      queryKey: ['devices', 'dashboard-alerts'],
      enabled: !accountant,
      queryFn: ({ signal }) => api<DeviceAlerts>('/devices/alerts', { signal }),
    }),
    financial = useQuery({
      queryKey: ['financial', 'overview', end],
      enabled: accountant,
      queryFn: ({ signal }) =>
        api<Financial>('/admin-accountant/financial/monthly', {
          method: 'POST',
          data: { month: new Date().getMonth() + 1, year: new Date().getFullYear() },
          signal,
        }),
    })
  const chart = eachDayOfInterval({
    start: startOfDay(addDays(new Date(), -6)),
    end: new Date(),
  }).map((d) => {
    const day = format(d, 'yyyy-MM-dd'),
      items = feedback.data?.filter((f) => f.createTime.startsWith(day)) || []
    return {
      day: format(d, 'EEEEEE', { locale: vi }),
      received: items.length,
      resolved: items.filter((f) => ['RESOLVED', 'CLOSED'].includes(f.status)).length,
    }
  })
  const value = (query: { isPending: boolean; isError: boolean }, value: React.ReactNode) =>
    query.isPending ? '…' : query.isError ? 'Chưa tải được' : value
  return (
    <>
      <PageHeader
        title={
          technician
            ? `Chào ${me.username}, đây là công việc hôm nay`
            : accountant
              ? 'Tổng quan kế toán'
              : 'Một ngày vận hành hiệu quả'
        }
        description={
          format(new Date(), 'EEEE, dd MMMM, yyyy', { locale: vi }) + ' · Hưng Thịnh Residence'
        }
      />
      <div className="metrics">
        {management ? (
          <Metric
            label="Căn hộ đang sử dụng"
            value={value(
              apartments,
              `${number(occupied.data?.totalElements)} / ${number(apartments.data?.totalElements)}`,
            )}
            note="Theo tình trạng cư trú hiện tại"
            icon="building"
          />
        ) : accountant ? (
          <Metric
            label="Tổng phí kỳ này"
            value={value(financial, money(financial.data?.totalRevenue))}
            note="Theo kỳ hóa đơn tháng hiện tại"
            icon="receipt"
          />
        ) : (
          <Metric
            label="Công việc trong lịch hôm nay"
            value={value(maintenance, number(maintenance.data?.length))}
            note="Chỉ công việc được phân công"
            icon="tool"
          />
        )}
        <Metric
          label={management ? 'Phản ánh chờ xử lý' : 'Phản ánh được giao còn chờ'}
          value={value(pending, number(pending.data?.length))}
          note={management ? 'Cần tiếp nhận và phân công' : 'Trong phạm vi tài khoản của bạn'}
          icon="message"
          danger
        />
        {accountant ? (
          <Metric
            label="Công nợ kỳ này"
            value={value(financial, money(financial.data?.totalOutstanding))}
            note="Sau khi cộng dồn các khoản thu"
            icon="clock"
            danger
          />
        ) : (
          <Metric
            label="Đang thực hiện hôm nay"
            value={value(
              maintenance,
              number(maintenance.data?.filter((m) => m.status === 'IN_PROGRESS').length),
            )}
            note="Theo lịch dự kiến hôm nay"
            icon="tool"
          />
        )}
        {technician ? (
          <Metric
            label="Đã hoàn thành trong lịch"
            value={value(
              maintenance,
              number(maintenance.data?.filter((m) => m.status === 'COMPLETED').length),
            )}
            note="Theo lịch dự kiến hôm nay"
            icon="check"
          />
        ) : (
          <Metric
            label="Hóa đơn quá hạn"
            value={value(overdue, number(overdue.data?.totalElements))}
            note="Tất cả kỳ hóa đơn"
            icon="receipt"
            danger
          />
        )}
      </div>
      <div className="detail-grid mb-6">
        <Card>
          <h2>{management ? 'Vận hành trong tuần' : 'Phản ánh được giao trong tuần'}</h2>
          <p className="prose-note mt-2 mb-5">
            Số phản ánh tiếp nhận theo ngày, và phần trong số đó đã xử lý ở thời điểm hiện tại.
          </p>
          <QueryState query={feedback}>
            <div className="chart">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={chart}>
                  <CartesianGrid stroke="#e4ebe7" vertical={false} />
                  <XAxis dataKey="day" tickLine={false} axisLine={false} fontSize={12} />
                  <YAxis allowDecimals={false} tickLine={false} axisLine={false} fontSize={12} />
                  <Tooltip />
                  <Legend />
                  <Line
                    name="Tiếp nhận"
                    type="monotone"
                    dataKey="received"
                    stroke="#0f766e"
                    strokeWidth={3}
                    dot={false}
                    isAnimationActive={false}
                  />
                  <Line
                    name="Đã xử lý"
                    type="monotone"
                    dataKey="resolved"
                    stroke="#57877a"
                    strokeWidth={2}
                    strokeDasharray="5 4"
                    dot={false}
                    isAnimationActive={false}
                  />
                </LineChart>
              </ResponsiveContainer>
            </div>
          </QueryState>
        </Card>
        <Card>
          <h2>Cần chú ý</h2>
          <div className="stack mt-6">
            {!accountant && (
              <Link to="/devices/alerts" className="flex gap-3 items-start">
                <span className="p-2 rounded-xl bg-amber-50">
                  <Icon name="cpu" tone="amber" />
                </span>
                <div>
                  <h3>Bảo hành sắp kết thúc</h3>
                  <p className="prose-note mt-1">
                    {alerts.isError
                      ? 'Không tải được cảnh báo'
                      : `${alerts.data?.warrantyAlerts.length ?? '…'} thiết bị đã hoặc sắp hết bảo hành`}
                  </p>
                </div>
              </Link>
            )}
            {!technician && (
              <Link to="/invoices?status=OVERDUE" className="flex gap-3 items-start">
                <span className="p-2 rounded-xl bg-red-50">
                  <Icon name="receipt" tone="red" />
                </span>
                <div>
                  <h3>Hóa đơn quá hạn</h3>
                  <p className="prose-note mt-1">
                    {overdue.isError
                      ? 'Không tải được công nợ'
                      : `${overdue.data?.totalElements ?? '…'} hóa đơn cần đối soát`}
                  </p>
                </div>
              </Link>
            )}
            <Link to="/feedback?status=PENDING" className="flex gap-3 items-start">
              <span className="p-2 rounded-xl bg-blue-50">
                <Icon name="message" tone="blue" />
              </span>
              <div>
                <h3>Phản ánh cần xử lý</h3>
                <p className="prose-note mt-1">
                  {pending.isError
                    ? 'Không tải được phản ánh'
                    : `${pending.data?.length ?? '…'} phản ánh đang chờ`}
                </p>
              </div>
            </Link>
            {accountant && (
              <LinkButton to="/financial" variant="secondary">
                Báo cáo tài chính
              </LinkButton>
            )}
          </div>
        </Card>
      </div>
      {accountant ? (
        <Card>
          <h2>Công việc kế toán</h2>
          <p className="text-muted my-5">
            Rà soát hóa đơn, xác nhận tiền thực nhận và theo dõi công nợ.
          </p>
          <LinkButton to="/invoices">Hóa đơn & thu phí</LinkButton>
        </Card>
      ) : (
        <>
          <div className="section-title">
            <h2>Công việc hôm nay</h2>
            <Link className="table-link" to="/maintenance">
              Xem tất cả →
            </Link>
          </div>
          <Card className="card-flush">
            <QueryState query={maintenance}>
              <DataTable
                rows={maintenance.data?.slice(0, 5) || []}
                getKey={(r) => r.id}
                caption="Công việc bảo trì hôm nay"
                columns={[
                  {
                    key: 'job',
                    title: 'Công việc',
                    render: (r) => (
                      <Link to={`/maintenance/${r.id}`} className="cell-title">
                        {r.description}
                      </Link>
                    ),
                  },
                  { key: 'location', title: 'Vị trí', render: (r) => r.location || r.deviceName },
                  {
                    key: 'staff',
                    title: 'Phụ trách',
                    render: (r) => r.technicianUsername || 'Chưa phân công',
                  },
                  {
                    key: 'status',
                    title: 'Trạng thái',
                    render: (r) => <Badge value={r.status} label={r.statusDisplay} />,
                  },
                ]}
              />
            </QueryState>
          </Card>
        </>
      )}
    </>
  )
}
function ResidentDashboard() {
  const me = useMe(),
    apartment = useApartment()
  const apartmentQuery = useQuery({
      queryKey: ['apartments', 'detail', apartment?.id],
      enabled: !!apartment,
      queryFn: ({ signal }) => api<Apartment>(`/apartments/${apartment!.id}`, { signal }),
    }),
    invoices = useQuery({
      queryKey: ['invoices', 'resident-home', apartment?.id],
      enabled: !!apartment,
      queryFn: ({ signal }) =>
        api<Page<Invoice>>('/invoices', {
          signal,
          params: { apartmentId: apartment!.id, size: 1, sort: 'createTime,desc' },
        }),
    }),
    latest = invoices.data?.content[0],
    detail = useQuery({
      queryKey: ['invoices', 'detail', latest?.id],
      enabled: !!latest,
      queryFn: ({ signal }) => api<InvoiceDetail>(`/invoices/${latest!.id}`, { signal }),
    }),
    feedback = useQuery({
      queryKey: ['feedback', 'resident-home'],
      staleTime: 0,
      refetchOnWindowFocus: true,
      refetchInterval: () => (useLive.getState().connected ? 60000 : 15000),
      queryFn: ({ signal }) => api<Feedback[]>('/feedbacks', { signal }),
    }),
    votes = useQuery({
      queryKey: ['votes', 'resident-home'],
      queryFn: ({ signal }) => api<Vote[]>('/votes', { signal, params: { status: 'ACTIVE' } }),
    }),
    notifications = useQuery({
      queryKey: ['notifications', 'resident-home'],
      staleTime: 0,
      refetchOnWindowFocus: true,
      refetchInterval: () => (useLive.getState().connected ? 60000 : 15000),
      queryFn: ({ signal }) => api<Notification[]>('/notifications/me', { signal }),
    }),
    events = useQuery({
      queryKey: ['events', 'resident-home'],
      queryFn: ({ signal }) =>
        api<Event[]>('/events', {
          signal,
          params: {
            fromTime: today() + 'T00:00:00',
            toTime: format(addDays(new Date(), 30), 'yyyy-MM-dd') + 'T23:59:59',
            isPublic: true,
          },
        }),
    }),
    openFeedback =
      feedback.data?.find((f) => !['RESOLVED', 'CLOSED'].includes(f.status)) || feedback.data?.[0],
    vote = votes.data?.find((v) => v.votingOpen) || votes.data?.[0]
  return (
    <>
      <PageHeader
        title={`Xin chào, ${me.username}`}
        description="Chúc bạn một ngày tốt lành tại Hưng Thịnh Residence."
      />
      {!apartment ? (
        <Notice title="Chào mừng cư dân mới">
          Liên hệ BQL để xác minh và liên kết tài khoản với căn hộ của bạn.
        </Notice>
      ) : (
        <Card className="!bg-primary !text-white !border-0 mb-6">
          <div className="grid md:grid-cols-2 gap-8">
            <div>
              <p className="text-xs tracking-wider text-mint font-semibold">CĂN HỘ CỦA BẠN</p>
              <h2 className="!text-4xl my-3">{apartment.apartmentNumber}</h2>
              <p className="text-mint mb-5">
                Block {apartment.block || '—'} · Tầng {apartment.floor ?? '—'}
                {apartmentQuery.data?.area ? ` · ${apartmentQuery.data.area} m²` : ''}
              </p>
              <LinkButton to={`/apartments/${apartment.id}`} variant="secondary">
                Xem thành viên căn hộ
              </LinkButton>
            </div>
            <div className="md:text-right flex flex-col md:items-end">
              <p className="text-mint text-sm">
                {latest ? `Hóa đơn gần nhất · ${latest.month}/${latest.year}` : 'Hóa đơn gần nhất'}
              </p>
              <strong className="text-3xl my-3">
                {invoices.isError || detail.isError
                  ? 'Chưa tải được'
                  : invoices.isPending || (latest && detail.isPending)
                    ? 'Đang tải…'
                    : detail.data
                      ? money(detail.data.outstandingAmount)
                      : 'Chưa có hóa đơn'}
              </strong>
              <p className="text-mint text-sm mb-5">
                {detail.data ? 'Còn phải trả trên hóa đơn này' : 'Theo dữ liệu được BQL phát hành'}
              </p>
              <LinkButton to={latest ? `/invoices/${latest.id}` : '/invoices'} variant="secondary">
                Xem hóa đơn
              </LinkButton>
            </div>
          </div>
        </Card>
      )}
      <div className="grid md:grid-cols-2 gap-6 my-6">
        <Card>
          <h2>Phản ánh của tôi</h2>
          <QueryState query={feedback}>
            {openFeedback ? (
              <>
                <div className="mt-5 mb-3">
                  <Badge value={openFeedback.status} label={openFeedback.statusDisplay} />
                </div>
                <p className="font-medium mb-5">{openFeedback.title}</p>
                <Link className="table-link" to={`/feedback/${openFeedback.id}`}>
                  Theo dõi phản ánh →
                </Link>
              </>
            ) : (
              <p className="text-muted my-5">Bạn chưa gửi phản ánh nào.</p>
            )}
          </QueryState>
          <div className="mt-4">
            <LinkButton to="/feedback?create=1" variant="secondary">
              Gửi phản ánh mới
            </LinkButton>
          </div>
        </Card>
        <Card>
          <h2>Cùng quyết định, cùng xây dựng</h2>
          <QueryState query={votes}>
            {vote ? (
              <>
                <p className="font-medium mt-5 mb-3">{vote.title}</p>
                <p className="prose-note mb-6">Hạn bỏ phiếu · {date(vote.endDate, true)}</p>
                <LinkButton to={`/votes/${vote.id}`}>
                  {vote.votingOpen ? 'Tham gia biểu quyết' : 'Xem biểu quyết'}
                </LinkButton>
              </>
            ) : (
              <Empty
                title="Chưa có biểu quyết đang mở"
                description="Các cuộc biểu quyết được công bố sẽ hiển thị tại đây."
              />
            )}
          </QueryState>
        </Card>
      </div>
      <Card>
        <div className="section-title">
          <h2>Bảng tin cộng đồng</h2>
          <Link className="table-link" to="/notifications">
            Xem tất cả →
          </Link>
        </div>
        <QueryState query={notifications}>
          {notifications.data?.slice(0, 3).map((n) => (
            <Link
              to={`/notifications/${n.id}`}
              key={n.id}
              className="flex gap-4 items-start py-5 border-b border-line"
            >
              <span className="bg-amber-50 rounded-xl p-3">
                <Icon name="bell" tone="amber" />
              </span>
              <div>
                <h3>{n.title}</h3>
                <p className="prose-note mt-2">{date(n.sendTime, true)}</p>
              </div>
            </Link>
          ))}
          {!notifications.data?.length && (
            <p className="text-muted py-5">Bạn chưa có thông báo được gửi đến.</p>
          )}
        </QueryState>
        <QueryState query={events}>
          {events.data?.slice(0, 2).map((e) => (
            <Link to={`/events/${e.id}`} key={e.id} className="flex gap-4 items-center py-5">
              <span className="p-3 rounded-xl bg-mint">
                <Icon name="calendar" tone="primary" />
              </span>
              <div>
                <h3>{e.title}</h3>
                <p className="prose-note mt-1">
                  {date(e.startTime, true)} · {e.location || 'Chưa cập nhật địa điểm'}
                </p>
              </div>
            </Link>
          ))}
        </QueryState>
      </Card>
    </>
  )
}
