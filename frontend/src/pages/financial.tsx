import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { api } from '../lib/api'
import { money, date, number, cn } from '../lib/format'
import {
  Badge,
  Button,
  Card,
  DataTable,
  Metric,
  Notice,
  PageHeader,
  QueryState,
} from '../components/ui'
import type { Financial, FinancialMonth, Outstanding, YearlyFinancial } from '../lib/types'
export function FinancialChart({ data }: { data: FinancialMonth[] }) {
  return (
    <div
      className="chart"
      role="img"
      aria-label="Biểu đồ tổng phí và chi phí bảo trì theo 12 tháng, số liệu chi tiết có trong bảng"
    >
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={data}>
          <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#e4ebe7" />
          <XAxis
            dataKey="month"
            tickLine={false}
            axisLine={false}
            tickFormatter={(v) => `T${v}`}
            fontSize={12}
          />
          <YAxis
            width={50}
            tickLine={false}
            axisLine={false}
            tickFormatter={(v) => `${Number(v) / 1000000}`}
            fontSize={11}
          />
          <Tooltip
            formatter={(value) => money(Number(value))}
            labelFormatter={(value) => `Tháng ${value}`}
          />
          <Legend />
          <Bar
            dataKey="revenue"
            name="Tổng phí (đ)"
            fill="#0f766e"
            radius={[4, 4, 0, 0]}
            isAnimationActive={false}
          />
          <Bar
            dataKey="expense"
            name="Chi phí bảo trì (đ)"
            fill="#99631c"
            radius={[4, 4, 0, 0]}
            isAnimationActive={false}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  )
}
export function FinancialPage() {
  const [view, setView] = useState<'monthly' | 'yearly' | 'debt'>('monthly'),
    [month, setMonth] = useState(new Date().getMonth() + 1),
    [year, setYear] = useState(new Date().getFullYear()),
    [block, setBlock] = useState('')
  const validYear = Number.isInteger(year) && year >= 2020 && year <= 9999
  const monthly = useQuery({
      queryKey: ['financial', 'monthly', month, year, block],
      enabled: validYear && view === 'monthly',
      queryFn: ({ signal }) =>
        api<Financial>('/admin-accountant/financial/monthly', {
          method: 'POST',
          data: { month, year, block: block || null },
          signal,
        }),
    }),
    yearly = useQuery({
      queryKey: ['financial', 'yearly', year, block],
      enabled: validYear && view !== 'debt',
      queryFn: ({ signal }) =>
        api<YearlyFinancial>('/admin-accountant/financial/yearly', {
          params: { year, block: block || undefined },
          signal,
        }),
    }),
    debt = useQuery({
      queryKey: ['financial', 'debt', block],
      enabled: view === 'debt',
      queryFn: ({ signal }) =>
        api<Outstanding>('/admin-accountant/financial/outstanding', {
          params: { block: block || undefined },
          signal,
        }),
    })
  const report = monthly.data,
    annual = yearly.data
  return (
    <>
      <PageHeader
        title="Báo cáo tài chính"
        description="Tổng phí theo kỳ hóa đơn, chi phí bảo trì và công nợ hiện tại."
      />
      <div className="flex justify-between items-start flex-wrap gap-4 mb-6">
        <div className="tabs mb-0">
          {(
            [
              ['monthly', 'Báo cáo tháng'],
              ['yearly', 'Báo cáo năm'],
              ['debt', 'Công nợ'],
            ] as const
          ).map(([key, label]) => (
            <Button
              key={key}
              variant="secondary"
              className={cn(view === key && 'active')}
              onClick={() => setView(key)}
            >
              {label}
            </Button>
          ))}
        </div>
        <div className="filters mb-0">
          {view === 'monthly' && (
            <select
              aria-label="Tháng báo cáo"
              value={month}
              onChange={(e) => setMonth(Number(e.target.value))}
            >
              {Array.from({ length: 12 }, (_, i) => (
                <option value={i + 1} key={i + 1}>
                  Tháng {i + 1}
                </option>
              ))}
            </select>
          )}
          {view !== 'debt' && (
            <input
              type="number"
              min={2020}
              max={9999}
              aria-label="Năm báo cáo"
              value={year || ''}
              onChange={(e) => setYear(Number(e.target.value))}
            />
          )}
          <input
            aria-label="Block cần lọc"
            placeholder="Tất cả block"
            value={block}
            onChange={(e) => setBlock(e.target.value)}
            className="max-w-40"
          />
        </div>
      </div>
      {view !== 'debt' && !validYear ? (
        <Notice tone="warning">Vui lòng nhập năm từ 2020 đến 9999.</Notice>
      ) : view === 'debt' ? (
        <QueryState query={debt}>
          {debt.data && (
            <>
              <div className="metrics metrics-three">
                <Metric
                  label="Tổng công nợ"
                  value={money(debt.data.totalOutstanding)}
                  note="Tất cả kỳ hóa đơn"
                  icon="receipt"
                />
                <Metric
                  label="Hóa đơn quá hạn"
                  value={number(debt.data.totalOverdueInvoices)}
                  note="Theo số dư còn phải trả"
                  icon="clock"
                  danger
                />
              </div>
              <div className="mb-6">
                <Notice>Công nợ tính cho tất cả kỳ hóa đơn, theo block đang chọn.</Notice>
              </div>
              <Card className="card-flush">
                <DataTable
                  rows={debt.data.outstandingDetails}
                  getKey={(r) => r.invoiceNumber}
                  caption="Công nợ theo căn hộ và hóa đơn"
                  columns={[
                    { key: 'apartment', title: 'Căn hộ', render: (r) => r.apartmentNumber },
                    { key: 'invoice', title: 'Hóa đơn', render: (r) => r.invoiceNumber },
                    { key: 'period', title: 'Kỳ thu', render: (r) => `${r.month}/${r.year}` },
                    { key: 'total', title: 'Tổng phí', render: (r) => money(r.totalAmount) },
                    {
                      key: 'debt',
                      title: 'Công nợ',
                      render: (r) => (
                        <strong className="text-danger">{money(r.outstandingAmount)}</strong>
                      ),
                    },
                    { key: 'due', title: 'Hạn thanh toán', render: (r) => date(r.dueDate) },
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
                  ]}
                />
              </Card>
            </>
          )}
        </QueryState>
      ) : view === 'monthly' ? (
        <QueryState query={monthly}>
          {report && (
            <>
              <div className="metrics">
                <Metric
                  label="Tổng phí theo hóa đơn"
                  value={money(report.totalRevenue)}
                  note={`${report.totalInvoices} hóa đơn trong kỳ`}
                  icon="receipt"
                />
                <Metric
                  label="Chi phí bảo trì"
                  value={money(report.maintenanceExpense)}
                  note="Công việc đã hoàn thành"
                  icon="tool"
                />
                <Metric
                  label="Lợi nhuận theo kỳ"
                  value={money(report.netProfit)}
                  note="Tổng phí trừ chi phí bảo trì"
                  icon="chart"
                />
                <Metric
                  label="Công nợ hiện tại"
                  value={money(report.totalOutstanding)}
                  note={`${report.outstandingInvoicesCount} hóa đơn còn dư nợ`}
                  icon="clock"
                  danger
                />
              </div>
              <Card className="mb-6">
                <h2>Tổng phí và chi phí bảo trì</h2>
                <p className="prose-note mb-5">Năm {year} · Trục dọc: triệu đồng</p>
                <QueryState query={yearly}>
                  {annual && <FinancialChart data={annual.monthlyDetails} />}
                </QueryState>
              </Card>
              <div className="mb-6">
                <Notice title="Báo cáo theo kỳ hóa đơn">
                  Tổng phí không đồng nghĩa tiền đã thu trong tháng.
                  {block
                    ? ' Chi phí và lợi nhuận chưa xác định khi lọc theo block vì chưa có cơ sở phân bổ chi phí.'
                    : ' Lợi nhuận chỉ tính chi phí bảo trì được ghi nhận, không bao gồm các chi phí vận hành khác.'}
                </Notice>
              </div>
              <Card className="card-flush">
                <DataTable
                  rows={report.apartmentDetails}
                  getKey={(r) => r.apartmentNumber}
                  caption="Chi tiết tài chính theo căn hộ"
                  columns={[
                    { key: 'apt', title: 'Căn hộ', render: (r) => r.apartmentNumber },
                    { key: 'block', title: 'Block', render: (r) => r.block || '—' },
                    { key: 'total', title: 'Tổng phí', render: (r) => money(r.totalAmount) },
                    { key: 'paid', title: 'Đã ghi nhận thu', render: (r) => money(r.paidAmount) },
                    {
                      key: 'debt',
                      title: 'Còn phải thu',
                      render: (r) => money(r.outstandingAmount),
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
                  ]}
                />
              </Card>
            </>
          )}
        </QueryState>
      ) : (
        <QueryState query={yearly}>
          {annual && (
            <>
              <div className="metrics">
                <Metric
                  label="Tổng phí cả năm"
                  value={money(annual.totalYearRevenue)}
                  note={`${annual.totalYearInvoices} hóa đơn`}
                  icon="receipt"
                />
                <Metric
                  label="Chi phí bảo trì"
                  value={money(annual.totalYearExpense)}
                  icon="tool"
                />
                <Metric
                  label="Lợi nhuận theo kỳ"
                  value={money(annual.totalYearProfit)}
                  icon="chart"
                />
                <Metric
                  label="Công nợ các kỳ trong năm"
                  value={money(annual.totalYearOutstanding)}
                  icon="clock"
                  danger
                />
              </div>
              <Card className="mb-6">
                <div className="section-title">
                  <h2>Tổng hợp 12 tháng</h2>
                  <p className="text-muted text-sm">
                    Tỷ lệ thu: {Number(annual.yearCollectionRate).toLocaleString('vi-VN')}%
                  </p>
                </div>
                <FinancialChart data={annual.monthlyDetails} />
              </Card>
              <Card className="card-flush">
                <DataTable
                  rows={annual.monthlyDetails}
                  getKey={(r) => String(r.month)}
                  caption="Số liệu tài chính từng tháng"
                  columns={[
                    {
                      key: 'month',
                      title: 'Tháng',
                      render: (r) => r.monthName || `Tháng ${r.month}`,
                    },
                    { key: 'revenue', title: 'Tổng phí', render: (r) => money(r.revenue) },
                    { key: 'expense', title: 'Chi phí', render: (r) => money(r.expense) },
                    { key: 'profit', title: 'Lợi nhuận', render: (r) => money(r.profit) },
                    { key: 'debt', title: 'Công nợ', render: (r) => money(r.outstanding) },
                    { key: 'invoices', title: 'Hóa đơn', render: (r) => number(r.totalInvoices) },
                  ]}
                />
              </Card>
              {block && (
                <div className="mt-6">
                  <Notice>
                    Chi phí và lợi nhuận theo block chưa xác định vì chưa có cơ sở phân bổ chi phí.
                  </Notice>
                </div>
              )}
            </>
          )}
        </QueryState>
      )}
    </>
  )
}
