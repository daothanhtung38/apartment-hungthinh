import { Component, lazy, Suspense, type ReactNode } from 'react'
import { createBrowserRouter, RouterProvider } from 'react-router-dom'
import { AppLayout, AuthGate, RoleGate } from './components/layout'
import { Button, Empty, LinkButton, Loading } from './components/ui'

const AuthPage = lazy(() => import('./pages/auth').then((m) => ({ default: m.AuthPage })))
const ProfilePage = lazy(() => import('./pages/auth').then((m) => ({ default: m.ProfilePage })))
const DashboardPage = lazy(() =>
  import('./pages/dashboard').then((m) => ({ default: m.DashboardPage })),
)
const ResourceList = lazy(() =>
  import('./pages/resources').then((m) => ({ default: m.ResourceList })),
)
const ResourceDetail = lazy(() =>
  import('./pages/resources').then((m) => ({ default: m.ResourceDetail })),
)
const DeviceAlertsPage = lazy(() =>
  import('./pages/resources').then((m) => ({ default: m.DeviceAlertsPage })),
)
const InvoicesPage = lazy(() =>
  import('./pages/invoices').then((m) => ({ default: m.InvoicesPage })),
)
const InvoiceDetailPage = lazy(() =>
  import('./pages/invoices').then((m) => ({ default: m.InvoiceDetailPage })),
)
const WorkList = lazy(() => import('./pages/work').then((m) => ({ default: m.WorkList })))
const MaintenanceDetailPage = lazy(() =>
  import('./pages/work').then((m) => ({ default: m.MaintenanceDetailPage })),
)
const FeedbackDetailPage = lazy(() =>
  import('./pages/work').then((m) => ({ default: m.FeedbackDetailPage })),
)
const NotificationsPage = lazy(() =>
  import('./pages/community').then((m) => ({ default: m.NotificationsPage })),
)
const NotificationDetailPage = lazy(() =>
  import('./pages/community').then((m) => ({ default: m.NotificationDetailPage })),
)
const NotificationComposePage = lazy(() =>
  import('./pages/community').then((m) => ({ default: m.NotificationComposePage })),
)
const EventsPage = lazy(() => import('./pages/community').then((m) => ({ default: m.EventsPage })))
const EventDetailPage = lazy(() =>
  import('./pages/community').then((m) => ({ default: m.EventDetailPage })),
)
const VotesPage = lazy(() => import('./pages/votes').then((m) => ({ default: m.VotesPage })))
const VoteDetailPage = lazy(() =>
  import('./pages/votes').then((m) => ({ default: m.VoteDetailPage })),
)
const FinancialPage = lazy(() =>
  import('./pages/financial').then((m) => ({ default: m.FinancialPage })),
)
const OperationsPage = lazy(() =>
  import('./pages/operations').then((m) => ({ default: m.OperationsPage })),
)
const guard = (module: string, children: ReactNode) => (
  <RoleGate module={module}>{children}</RoleGate>
)
function NotFound() {
  return (
    <Empty
      title="Không tìm thấy trang"
      description="Đường dẫn không tồn tại hoặc đã được thay đổi."
    >
      <LinkButton to="/">Về trang chủ</LinkButton>
    </Empty>
  )
}
export class AppErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false }
  static getDerivedStateFromError() {
    return { failed: true }
  }
  render() {
    return this.state.failed ? (
      <div className="full-page">
        <div className="error-state" role="alert">
          <h1>Không thể hiển thị trang</h1>
          <p>Vui lòng tải lại để thử lại.</p>
          <Button onClick={() => location.reload()}>Tải lại trang</Button>
        </div>
      </div>
    ) : (
      this.props.children
    )
  }
}
const router = createBrowserRouter([
  { path: '/login', element: <AuthPage mode="login" /> },
  { path: '/register', element: <AuthPage mode="register" /> },
  { path: '/reset-password', element: <AuthPage mode="reset" /> },
  {
    element: <AuthGate />,
    children: [
      {
        element: <AppLayout />,
        children: [
          { index: true, element: <DashboardPage /> },
          ...(['apartments', 'residents', 'users', 'devices'] as const).flatMap((resource) => [
            { path: resource, element: guard(resource, <ResourceList resource={resource} />) },
            {
              path: `${resource}/:id`,
              element: guard(resource, <ResourceDetail resource={resource} />),
            },
          ]),
          { path: 'devices/alerts', element: guard('devices', <DeviceAlertsPage />) },
          { path: 'invoices', element: guard('invoices', <InvoicesPage />) },
          { path: 'invoices/:id', element: guard('invoices', <InvoiceDetailPage />) },
          { path: 'invoices/:id/qr', element: guard('invoices', <InvoiceDetailPage qr />) },
          { path: 'maintenance', element: guard('maintenance', <WorkList kind="maintenance" />) },
          { path: 'maintenance/:id', element: guard('maintenance', <MaintenanceDetailPage />) },
          { path: 'feedback', element: guard('feedback', <WorkList kind="feedback" />) },
          { path: 'feedback/:id', element: guard('feedback', <FeedbackDetailPage />) },
          { path: 'notifications', element: guard('notifications', <NotificationsPage />) },
          {
            path: 'notifications/new',
            element: guard(
              'notifications',
              <RoleGate module="residents">
                <NotificationComposePage />
              </RoleGate>,
            ),
          },
          {
            path: 'notifications/:id/edit',
            element: guard('notificationManagement', <NotificationComposePage editing />),
          },
          {
            path: 'notifications/:id',
            element: guard('notifications', <NotificationDetailPage />),
          },
          { path: 'events', element: guard('events', <EventsPage />) },
          { path: 'events/:id', element: guard('events', <EventDetailPage />) },
          { path: 'votes', element: guard('votes', <VotesPage />) },
          { path: 'votes/:id', element: guard('votes', <VoteDetailPage />) },
          { path: 'financial', element: guard('financial', <FinancialPage />) },
          ...(['booking', 'billing', 'directory', 'sepay', 'audit'] as const).map((section) => ({
            path: `operations/${section}`,
            element: guard(section, <OperationsPage section={section} />),
          })),
          { path: 'profile', element: <ProfilePage /> },
          { path: '*', element: <NotFound /> },
        ],
      },
    ],
  },
])
export function App() {
  return (
    <AppErrorBoundary>
      <Suspense
        fallback={
          <div className="full-page">
            <Loading label="Đang mở giao diện…" />
          </div>
        }
      >
        <RouterProvider router={router} />
      </Suspense>
    </AppErrorBoundary>
  )
}
