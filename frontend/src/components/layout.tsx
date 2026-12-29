import { useState } from 'react'
import { NavLink, Outlet, Link, useLocation, Navigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { format } from 'date-fns'
import { vi } from 'date-fns/locale'
import { toast } from 'sonner'
import { api, refreshSession, toApiError, ApiError } from '../lib/api'
import { useSession, useWorkspace } from '../lib/session'
import { canAccess } from '../lib/permissions'
import { useLiveUpdates } from '../lib/live'
import { roleLabels, cn } from '../lib/format'
import type { Me } from '../lib/types'
import { Button, ErrorState, Icon, Loading } from './ui'
export const navigation = [
  { key: 'overview', to: '/', label: 'Tổng quan', icon: 'grid' },
  { key: 'apartments', to: '/apartments', label: 'Căn hộ', icon: 'building' },
  { key: 'residents', to: '/residents', label: 'Cư dân', icon: 'users' },
  { key: 'invoices', to: '/invoices', label: 'Hóa đơn & thu phí', icon: 'receipt' },
  { key: 'financial', to: '/financial', label: 'Báo cáo tài chính', icon: 'chart' },
  { key: 'devices', to: '/devices', label: 'Thiết bị', icon: 'cpu' },
  { key: 'maintenance', to: '/maintenance', label: 'Bảo trì', icon: 'tool' },
  { key: 'feedback', to: '/feedback', label: 'Phản ánh', icon: 'message' },
  { key: 'notifications', to: '/notifications', label: 'Thông báo', icon: 'bell' },
  { key: 'events', to: '/events', label: 'Lịch sự kiện', icon: 'calendar' },
  { key: 'votes', to: '/votes', label: 'Biểu quyết', icon: 'check-square' },
  { key: 'users', to: '/users', label: 'Tài khoản', icon: 'shield' },
  { key: 'booking', to: '/operations/booking', label: 'Đặt tiện ích', icon: 'calendar' },
  { key: 'billing', to: '/operations/billing', label: 'Chỉ số & tính phí', icon: 'receipt' },
  { key: 'directory', to: '/operations/directory', label: 'Tòa nhà & block', icon: 'building' },
  { key: 'sepay', to: '/operations/sepay', label: 'Đối soát SePay', icon: 'chart' },
  { key: 'audit', to: '/operations/audit', label: 'Lịch sử thao tác', icon: 'shield' },
]
export function useMe(): Me {
  const me = useSession((s) => s.me)
  if (!me) throw new Error('Chưa xác thực tài khoản')
  return me
}
export function useApartment() {
  const me = useMe(),
    id = useWorkspace((s) => s.apartmentId)
  return me.apartments.find((a) => a.id === id) || me.apartments[0]
}
export function Brand() {
  return (
    <div className="brand">
      <span className="brand-mark">H</span>
      <div>
        <strong>Hưng Thịnh</strong>
        <small>RESIDENCE</small>
      </div>
    </div>
  )
}
export function AuthGate() {
  const { me, refreshToken, epoch } = useSession(),
    location = useLocation()
  const query = useQuery({
    queryKey: ['session', epoch],
    enabled: !me && !!refreshToken,
    retry: false,
    staleTime: Infinity,
    queryFn: async ({ signal }) => {
      if (!useSession.getState().accessToken) await refreshSession()
      const user = await api<Me>('/auth/me', { signal })
      if (signal.aborted || useSession.getState().epoch !== epoch)
        throw new ApiError('Phiên đã thay đổi.', 401)
      useSession.getState().setMe(user)
      return user
    },
  })
  if (me) return <Outlet />
  if (!refreshToken)
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  if (query.isError)
    return (
      <div className="full-page">
        <div>
          <ErrorState error={query.error} retry={() => void query.refetch()} />
          <Button variant="ghost" onClick={() => useSession.getState().clear()}>
            Đăng nhập lại
          </Button>
        </div>
      </div>
    )
  return (
    <div className="full-page">
      <Loading label="Đang xác thực tài khoản…" />
    </div>
  )
}
export function RoleGate({ module, children }: { module: string; children: React.ReactNode }) {
  const me = useMe()
  return canAccess(me.role, module) ? (
    children
  ) : (
    <ErrorState error={new ApiError('Bạn không có quyền truy cập trang này.', 403)} />
  )
}
export function AppLayout() {
  useLiveUpdates()
  const me = useMe(),
    apartment = useApartment(),
    setApartment = useWorkspace((s) => s.setApartmentId),
    [open, setOpen] = useState(false)
  const items = navigation.filter((n) => canAccess(me.role, n.key)),
    { pathname } = useLocation()
  const mobileItems =
    me.role === 'RESIDENT'
      ? [
          items[0],
          items.find((n) => n.key === 'invoices')!,
          items.find((n) => n.key === 'feedback')!,
          { to: '/profile', label: 'Tài khoản', icon: 'users', key: 'profile' },
        ]
      : [
          items[0],
          ...items
            .filter((n) => ['maintenance', 'financial', 'feedback'].includes(n.key))
            .slice(0, 2),
          { to: '/profile', label: 'Tài khoản', icon: 'users', key: 'profile' },
        ]
  return (
    <>
      <a href="#main" className="skip-link">
        Đến nội dung chính
      </a>
      {open && (
        <button aria-label="Đóng menu" className="mobile-shade" onClick={() => setOpen(false)} />
      )}
      <aside className={cn('app-sidebar', open && 'open')} aria-label="Điều hướng chính">
        <Link to="/" onClick={() => setOpen(false)}>
          <Brand />
        </Link>
        <p className="workspace-label">
          {me.role === 'RESIDENT'
            ? 'KHÔNG GIAN CƯ DÂN'
            : me.role === 'TECHNICIAN'
              ? 'CÔNG VIỆC CỦA TÔI'
              : 'KHÔNG GIAN QUẢN LÝ'}
        </p>
        <nav className="app-nav">
          {items.map((n) => (
            <NavLink to={n.to} end={n.to === '/'} key={n.key} onClick={() => setOpen(false)}>
              {({ isActive }) => (
                <>
                  <Icon name={n.icon} tone={isActive ? 'white' : 'mint'} />
                  {me.role === 'RESIDENT' && n.key === 'invoices' ? 'Hóa đơn của tôi' : n.label}
                </>
              )}
            </NavLink>
          ))}
        </nav>
        <div className="sidebar-footer">
          <Link to="/profile" onClick={() => setOpen(false)}>
            <Icon name="lock" tone="mint" size={18} />
            Tài khoản cá nhân
          </Link>
        </div>
      </aside>
      <header className="app-topbar">
        <div className="flex items-center gap-3">
          <button
            className="icon-button mobile-menu"
            onClick={() => setOpen(!open)}
            aria-label="Mở menu"
            aria-expanded={open}
          >
            <Icon name="menu" />
          </button>
          <span className="font-semibold topbar-title">Hưng Thịnh Residence</span>
          <span className="topbar-breadcrumb">
            <Icon name="chevron" size={16} />
          </span>
          <span className="topbar-breadcrumb topbar-role">{roleLabels[me.role]}</span>
        </div>
        <div className="topbar-meta">
          {me.role === 'RESIDENT' && me.apartments.length > 1 && (
            <select
              aria-label="Căn hộ đang xem"
              value={apartment?.id || ''}
              onChange={(e) => setApartment(e.target.value)}
            >
              {me.apartments.map((a) => (
                <option value={a.id} key={a.id}>
                  {a.apartmentNumber}
                </option>
              ))}
            </select>
          )}
          <span className="topbar-date flex items-center gap-2">
            <Icon name="calendar" />
            {format(new Date(), 'dd MMM, yyyy', { locale: vi })}
          </span>
          <Link to="/profile" className="topbar-identity">
            <span className="avatar">{me.username.slice(0, 2).toUpperCase()}</span>
            <div>
              <strong className="text-ink">{me.username}</strong>
              <p className="topbar-role">{roleLabels[me.role]}</p>
            </div>
          </Link>
        </div>
      </header>
      <main id="main" className="app-main" key={me.id}>
        <Outlet />
      </main>
      <nav className="mobile-bottom safe-bottom" aria-label="Điều hướng nhanh">
        {mobileItems.map((n) => (
          <NavLink
            key={n.key}
            to={n.to}
            end={n.to === '/'}
            className={cn(pathname.startsWith(n.to) && n.to !== '/' && 'active')}
          >
            {({ isActive }) => (
              <>
                <Icon name={n.icon} tone={isActive ? 'primary' : 'muted'} />
                <span>
                  {n.key === 'overview' ? 'Trang chủ' : n.key === 'invoices' ? 'Hóa đơn' : n.label}
                </span>
              </>
            )}
          </NavLink>
        ))}
      </nav>
    </>
  )
}
export async function logout() {
  try {
    await api('/auth/logout', { method: 'POST' })
    useSession.getState().clear()
    toast.success('Đã đăng xuất.')
  } catch (e) {
    toast.error(toApiError(e).message)
  }
}
