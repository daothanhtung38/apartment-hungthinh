import { useState } from 'react'
import { Link, Navigate, useNavigate, useLocation } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { toast } from 'sonner'
import { api, publicApi, toApiError } from '../lib/api'
import { useSession } from '../lib/session'
import { queryClient } from '../lib/query'
import type { Tokens, Me } from '../lib/types'
import { Button, Card, DetailList, FormModal, Icon, Notice, PageHeader } from '../components/ui'
import { Brand, useMe, logout } from '../components/layout'
import { roleLabels } from '../lib/format'
const password = z
  .string()
  .min(8, 'Mật khẩu cần ít nhất 8 ký tự.')
  .max(72, 'Mật khẩu tối đa 72 ký tự.')
  .refine((s) => new TextEncoder().encode(s).length <= 72, 'Mật khẩu tối đa 72 byte UTF-8.')
const schema = z.object({
  username: z.string().min(1, 'Vui lòng nhập tên đăng nhập.').max(50),
  password: z.string().min(1, 'Vui lòng nhập mật khẩu.').max(72),
})
type LoginValues = z.infer<typeof schema>
export function AuthPage({ mode }: { mode: 'login' | 'register' | 'reset' }) {
  const me = useSession((s) => s.me),
    navigate = useNavigate(),
    location = useLocation(),
    [visible, setVisible] = useState(false),
    [pending, setPending] = useState(false),
    [error, setError] = useState('')
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<LoginValues>({
    resolver: zodResolver(
      mode === 'register'
        ? schema.extend({
            username: z.string().min(4, 'Tên đăng nhập cần ít nhất 4 ký tự.').max(50),
            password,
          })
        : schema,
    ),
  })
  if (me) return <Navigate to="/" replace />
  const title =
    mode === 'login'
      ? 'Chào mừng trở lại'
      : mode === 'register'
        ? 'Tạo tài khoản cư dân'
        : 'Khôi phục mật khẩu'
  return (
    <div className="auth-layout">
      <aside className="auth-story">
        <Brand />
        <h2>
          Một nơi ở tốt.
          <br />
          <span>Một cộng đồng gắn kết.</span>
        </h2>
        <p>Quản lý minh bạch. Kết nối thuận tiện.</p>
        <div className="architecture" aria-hidden="true">
          {[0, 1, 2].map((i) => (
            <div key={i}>
              {Array.from({ length: 12 }, (_, j) => (
                <i key={j} />
              ))}
            </div>
          ))}
        </div>
        <footer>HƯNG THỊNH RESIDENCE · CỔNG THÔNG TIN</footer>
      </aside>
      <main className="auth-panel">
        <div className="auth-card">
          <h1>{title}</h1>
          <p>
            {mode === 'login'
              ? 'Đăng nhập để truy cập không gian của bạn.'
              : mode === 'register'
                ? 'Sau khi đăng ký, liên hệ BQL để liên kết căn hộ.'
                : 'Sử dụng mã dùng một lần do BQL cấp riêng cho bạn.'}
          </p>
          {mode === 'reset' ? (
            <ResetForm />
          ) : (
            <form
              onSubmit={handleSubmit(async (values) => {
                setError('')
                setPending(true)
                try {
                  if (mode === 'register') {
                    await publicApi('/auth/register', values)
                    toast.success('Đăng ký thành công. Liên hệ BQL để liên kết căn hộ.')
                    navigate('/login')
                  } else {
                    const tokens = await publicApi<Tokens>('/auth/login', values)
                    await queryClient.cancelQueries()
                    queryClient.clear()
                    useSession.getState().clear()
                    useSession.getState().setTokens(tokens)
                    const user = await api<Me>('/auth/me')
                    useSession.getState().setMe(user)
                    const from = (location.state as { from?: string } | null)?.from
                    navigate(from?.startsWith('/') && !from.startsWith('//') ? from : '/', {
                      replace: true,
                    })
                  }
                } catch (e) {
                  setError(toApiError(e).message)
                } finally {
                  setPending(false)
                }
              })}
              noValidate
            >
              <div className="field">
                <label htmlFor="username">Tên đăng nhập</label>
                <input
                  id="username"
                  {...register('username')}
                  autoComplete="username"
                  placeholder="Nhập tên đăng nhập"
                  aria-invalid={!!errors.username}
                  aria-describedby="username-error"
                />
                <small id="username-error" className="field-error">
                  {errors.username?.message}
                </small>
              </div>
              <div className="field">
                <label htmlFor="password">Mật khẩu</label>
                <div className="relative">
                  <input
                    id="password"
                    type={visible ? 'text' : 'password'}
                    {...register('password')}
                    autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                    placeholder={mode === 'register' ? 'Ít nhất 8 ký tự' : 'Nhập mật khẩu'}
                    aria-invalid={!!errors.password}
                    aria-describedby="password-error"
                    className="pr-12"
                  />
                  <button
                    type="button"
                    aria-label={visible ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                    onClick={() => setVisible(!visible)}
                    className="icon-button absolute right-0 top-0"
                  >
                    <Icon name="eye" size={18} />
                  </button>
                </div>
                <small id="password-error" className="field-error">
                  {errors.password?.message}
                </small>
              </div>
              {mode === 'login' && (
                <Link className="text-primary text-right text-sm font-medium" to="/reset-password">
                  Quên mật khẩu?
                </Link>
              )}
              {error && (
                <p className="form-error" role="alert">
                  {error}
                </p>
              )}
              <Button type="submit" pending={pending}>
                {mode === 'login' ? 'Đăng nhập' : 'Tạo tài khoản'}
              </Button>
            </form>
          )}
          <div className="auth-foot">
            {mode === 'login' ? (
              <>
                Chưa có tài khoản cư dân? <Link to="/register">Đăng ký</Link>
              </>
            ) : (
              <Link to="/login">Quay lại đăng nhập</Link>
            )}
          </div>
        </div>
      </main>
    </div>
  )
}
function ResetForm() {
  const navigate = useNavigate(),
    [pending, setPending] = useState(false),
    [error, setError] = useState('')
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<{ token: string; newPassword: string }>({
    resolver: zodResolver(
      z.object({
        token: z.string().min(1, 'Vui lòng nhập mã khôi phục.').max(200),
        newPassword: password,
      }),
    ),
  })
  return (
    <form
      onSubmit={handleSubmit(async (values) => {
        setPending(true)
        setError('')
        try {
          await publicApi('/auth/reset-password', values)
          toast.success('Đã đặt lại mật khẩu. Vui lòng đăng nhập.')
          navigate('/login')
        } catch (e) {
          setError(toApiError(e).message)
        } finally {
          setPending(false)
        }
      })}
      noValidate
    >
      <Notice title="Chưa có mã khôi phục?">
        Liên hệ BQL xác minh tài khoản và nhận mã có hiệu lực 15 phút.
      </Notice>
      {(['token', 'newPassword'] as const).map((name) => (
        <div className="field" key={name}>
          <label htmlFor={name}>{name === 'token' ? 'Mã khôi phục' : 'Mật khẩu mới'}</label>
          <input
            id={name}
            type={name === 'newPassword' ? 'password' : 'text'}
            {...register(name)}
            autoComplete={name === 'newPassword' ? 'new-password' : 'off'}
            aria-invalid={!!errors[name]}
          />
          <small className="field-error">{errors[name]?.message}</small>
        </div>
      ))}
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <Button pending={pending}>Đặt lại mật khẩu</Button>
    </form>
  )
}
export function ProfilePage() {
  const me = useMe(),
    [changing, setChanging] = useState(false)
  return (
    <>
      <PageHeader
        title="Tài khoản cá nhân"
        description="Thông tin tài khoản và bảo mật đăng nhập."
      />
      <div className="stack">
        <Card>
          <h2>Thông tin đăng nhập</h2>
          <DetailList
            items={[
              ['Tên đăng nhập', me.username],
              ['Vai trò', roleLabels[me.role]],
              [
                'Căn hộ liên kết',
                me.apartments.map((a) => a.apartmentNumber).join(', ') || 'Chưa liên kết',
              ],
            ]}
          />
          <div className="form-footer">
            <Button variant="secondary" onClick={() => void logout()}>
              <Icon name="logout" />
              Đăng xuất
            </Button>
          </div>
        </Card>
        <Card>
          <h2>Đổi mật khẩu</h2>
          <p className="text-muted mt-2 mb-6">
            Nhập mật khẩu hiện tại để xác nhận thay đổi. Bạn sẽ cần đăng nhập lại trên các thiết bị.
          </p>
          <Button onClick={() => setChanging(true)}>Đổi mật khẩu</Button>
        </Card>
      </div>
      {changing && (
        <FormModal
          title="Đổi mật khẩu"
          onClose={() => setChanging(false)}
          fields={[
            {
              name: 'currentPassword',
              label: 'Mật khẩu hiện tại',
              type: 'password',
              required: true,
              maxLength: 72,
            },
            {
              name: 'newPassword',
              label: 'Mật khẩu mới',
              type: 'password',
              required: true,
              minLength: 8,
              maxLength: 72,
              validate: (value) =>
                password.safeParse(value).success || 'Mật khẩu từ 8 ký tự, tối đa 72 byte UTF-8.',
            },
          ]}
          onSubmit={async (values) => {
            await api('/auth/change-password', { method: 'POST', data: values })
            useSession.getState().clear()
            toast.success('Đã đổi mật khẩu. Vui lòng đăng nhập lại.')
          }}
        />
      )}
    </>
  )
}
