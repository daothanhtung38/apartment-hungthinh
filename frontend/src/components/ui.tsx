import { useState, type ReactNode, type ComponentProps } from 'react'
import { Link } from 'react-router-dom'
import * as Dialog from '@radix-ui/react-dialog'
import * as AlertDialog from '@radix-ui/react-alert-dialog'
import { useForm, Controller } from 'react-hook-form'
import { useQuery } from '@tanstack/react-query'
import { api } from '../lib/api'
import { useDebounced } from '../lib/hooks'
import { cn, labels, number } from '../lib/format'
import { toApiError } from '../lib/api'
import type { FormValues } from '../lib/types'

export function Icon({
  name,
  tone = 'muted',
  size = 20,
  className,
}: {
  name: string
  tone?: string
  size?: number
  className?: string
}) {
  return (
    <img
      src={`/icons/${name}-${tone}-${size}.svg`}
      width={size}
      height={size}
      alt=""
      aria-hidden="true"
      className={cn('shrink-0', className)}
    />
  )
}
export function Button({
  variant = 'primary',
  pending,
  children,
  className,
  disabled,
  ...props
}: ComponentProps<'button'> & {
  variant?: 'primary' | 'secondary' | 'ghost' | 'danger'
  pending?: boolean
}) {
  return (
    <button
      className={cn('btn', `btn-${variant}`, className)}
      disabled={disabled || pending}
      {...props}
    >
      {pending && <span className="spinner" aria-hidden="true" />}
      {children}
    </button>
  )
}
export function LinkButton({
  to,
  children,
  variant = 'primary',
  className,
}: {
  to: string
  children: ReactNode
  variant?: 'primary' | 'secondary' | 'ghost'
  className?: string
}) {
  return (
    <Link to={to} className={cn('btn', `btn-${variant}`, className)}>
      {children}
    </Link>
  )
}
export function Card({ children, className, ...props }: ComponentProps<'section'>) {
  return (
    <section className={cn('card', className)} {...props}>
      {children}
    </section>
  )
}
export function PageHeader({
  title,
  description,
  children,
  back,
}: {
  title: string
  description?: string
  children?: ReactNode
  back?: string
}) {
  return (
    <header className="page-header">
      <div>
        {back && (
          <Link to={back} className="back-link">
            ← Quay lại danh sách
          </Link>
        )}
        <h1>{title}</h1>
        {description && <p>{description}</p>}
      </div>
      {children && <div className="page-actions">{children}</div>}
    </header>
  )
}
export function Metric({
  label,
  value,
  note,
  icon = 'chart',
  danger = false,
}: {
  label: string
  value: ReactNode
  note?: string
  icon?: string
  danger?: boolean
}) {
  return (
    <Card className="metric">
      <div className="flex items-start justify-between gap-2">
        <span>{label}</span>
        <span className="metric-icon">
          <Icon name={icon} tone="primary" />
        </span>
      </div>
      <strong>{value}</strong>
      {note && <small className={danger ? 'text-danger' : ''}>{note}</small>}
    </Card>
  )
}
export function Badge({ value, label }: { value?: string | null; label?: string }) {
  const tone = ['OVERDUE', 'BROKEN', 'URGENT', 'CANCELLED'].includes(value || '')
    ? 'red'
    : ['PENDING', 'SCHEDULED', 'HIGH', 'DRAFT'].includes(value || '')
      ? 'amber'
      : ['IN_PROGRESS', 'UNDER_MAINTENANCE'].includes(value || '')
        ? 'blue'
        : ['INACTIVE', 'CLOSED', 'VACANT'].includes(value || '')
          ? 'gray'
          : 'green'
  return (
    <span className={`badge badge-${tone}`}>
      {label || labels[value || ''] || value || 'Chưa cập nhật'}
    </span>
  )
}
export function Notice({
  title,
  children,
  tone = 'info',
}: {
  title?: string
  children: ReactNode
  tone?: 'info' | 'warning' | 'success'
}) {
  return (
    <div className={cn('notice', `notice-${tone}`)}>
      <Icon
        name={tone === 'warning' ? 'alert' : tone === 'success' ? 'check' : 'info'}
        tone={tone === 'warning' ? 'amber' : tone === 'success' ? 'primary' : 'blue'}
      />
      <div>
        {title && <strong>{title}</strong>}
        <p>{children}</p>
      </div>
    </div>
  )
}
export function Loading({ label = 'Đang tải dữ liệu…' }: { label?: string }) {
  return (
    <div className="loading" role="status">
      <span className="spinner" />
      {label}
    </div>
  )
}
export function Empty({
  title = 'Chưa có dữ liệu',
  description = 'Thử thay đổi bộ lọc hoặc quay lại sau.',
  children,
}: {
  title?: string
  description?: string
  children?: ReactNode
}) {
  return (
    <div className="empty">
      <span className="empty-icon">
        <Icon name="search" tone="primary" size={24} />
      </span>
      <h2>{title}</h2>
      <p>{description}</p>
      {children}
    </div>
  )
}
export function ErrorState({ error, retry }: { error: unknown; retry?: () => void }) {
  const e = toApiError(error)
  return (
    <div className="error-state" role="alert">
      <Icon name={e.status === 403 ? 'lock' : 'alert'} tone="red" size={24} />
      <h2>{e.status === 403 ? 'Bạn không có quyền truy cập' : 'Không thể tải dữ liệu'}</h2>
      <p>
        {e.message}
        {e.retryAfter ? ` Thử lại sau ${e.retryAfter} giây.` : ''}
      </p>
      {retry && (
        <Button variant="secondary" onClick={retry}>
          Thử lại
        </Button>
      )}
    </div>
  )
}
export function QueryState({
  query,
  children,
}: {
  query: { isPending: boolean; isError: boolean; error: unknown; refetch: () => unknown }
  children: ReactNode
}) {
  if (query.isPending) return <Loading />
  if (query.isError) return <ErrorState error={query.error} retry={() => void query.refetch()} />
  return children
}
export interface Column<T> {
  key: string
  title: string
  render: (item: T) => ReactNode
  sort?: string
}
export function DataTable<T>({
  columns,
  rows,
  getKey,
  caption,
  sort,
  onSort,
}: {
  columns: Column<T>[]
  rows: T[]
  getKey: (item: T) => string
  caption: string
  sort?: string
  onSort?: (sort: string) => void
}) {
  if (!rows.length) return <Empty />
  return (
    <div className="table-scroll">
      <table>
        <caption className="sr-only">{caption}</caption>
        <thead>
          <tr>
            {columns.map((c) => (
              <th key={c.key} scope="col">
                {c.sort && onSort ? (
                  <button
                    className="table-sort"
                    onClick={() => onSort(`${c.sort},${sort === `${c.sort},asc` ? 'desc' : 'asc'}`)}
                  >
                    {c.title}
                    <span aria-hidden="true">↕</span>
                  </button>
                ) : (
                  c.title
                )}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={getKey(row)}>
              {columns.map((c) => (
                <td key={c.key}>{c.render(row)}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
export function Pagination({
  page,
  totalPages,
  total,
  size,
  onChange,
}: {
  page: number
  totalPages: number
  total: number
  size: number
  onChange: (page: number) => void
}) {
  return (
    <div className="pagination">
      <p>
        {total
          ? `${number(page * size + 1)}–${number(Math.min((page + 1) * size, total))} trong ${number(total)} kết quả`
          : '0 kết quả'}
      </p>
      <div>
        <Button variant="ghost" disabled={!page} onClick={() => onChange(page - 1)}>
          Trước
        </Button>
        <span className="page-number">
          {page + 1} / {Math.max(1, totalPages)}
        </span>
        <Button
          variant="ghost"
          disabled={page + 1 >= totalPages}
          onClick={() => onChange(page + 1)}
        >
          Sau
        </Button>
      </div>
    </div>
  )
}
export function DetailList({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl className="detail-list">
      {items.map(([label, value]) => (
        <div key={label}>
          <dt>{label}</dt>
          <dd>{value ?? 'Chưa cập nhật'}</dd>
        </div>
      ))}
    </dl>
  )
}
export interface Option {
  value: string
  label: string
}
export function ReadModal({
  title,
  children,
  onClose,
}: {
  title: string
  children: ReactNode
  onClose: () => void
}) {
  return (
    <Dialog.Root
      open
      onOpenChange={(open) => {
        if (!open) onClose()
      }}
    >
      <Dialog.Portal>
        <Dialog.Overlay className="dialog-overlay" />
        <Dialog.Content className="dialog-content">
          <Dialog.Title>{title}</Dialog.Title>
          <Dialog.Description className="sr-only">
            Thông tin mã khôi phục dùng một lần.
          </Dialog.Description>
          {children}
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  )
}
export interface Field {
  name: string
  label: string
  type?:
    | 'text'
    | 'textarea'
    | 'number'
    | 'date'
    | 'datetime-local'
    | 'select'
    | 'password'
    | 'email'
    | 'checkbox'
  required?: boolean
  options?: Option[]
  remote?: { path: string; label: string; params?: Record<string, string> }
  placeholder?: string
  helper?: string
  min?: number
  max?: number
  minLength?: number
  maxLength?: number
  step?: string
  wide?: boolean
  readOnly?: boolean
  validate?: (value: unknown, values: FormValues) => string | true
}
function RemoteSelect({
  field,
  id,
  value,
  onChange,
  invalid,
}: {
  field: Field
  id: string
  value: unknown
  onChange: (value: string) => void
  invalid: boolean
}) {
  const [term, setTerm] = useState(''),
    q = useDebounced(term),
    remote = field.remote!
  const query = useQuery({
    queryKey: ['lookup', remote.path, remote.params, q],
    queryFn: ({ signal }) =>
      api<{ content: Record<string, unknown>[] } | Record<string, unknown>[]>(remote.path, {
        signal,
        params: { ...remote.params, q, size: 50 },
      }),
  })
  const records = Array.isArray(query.data)
    ? query.data.filter(
        (r) =>
          !q || String(r[remote.label]).toLocaleLowerCase('vi').includes(q.toLocaleLowerCase('vi')),
      )
    : query.data?.content || []
  return (
    <div className="space-y-2">
      <input
        type="search"
        value={term}
        onChange={(e) => setTerm(e.target.value)}
        placeholder="Tìm kiếm…"
        aria-label={`Tìm ${field.label.toLocaleLowerCase('vi')}`}
      />
      <select
        id={id}
        value={String(value || '')}
        onChange={(e) => onChange(e.target.value)}
        aria-invalid={invalid}
      >
        <option value="">{query.isPending ? 'Đang tải…' : 'Chọn…'}</option>
        {value && !records.some((r) => r.id === value) ? (
          <option value={String(value)}>Lựa chọn hiện tại</option>
        ) : null}
        {records.map((r) => (
          <option value={String(r.id)} key={String(r.id)}>
            {String(r[remote.label] || '')}
          </option>
        ))}
      </select>
      {query.isError && <small className="field-error">{toApiError(query.error).message}</small>}
    </div>
  )
}
export function FormModal({
  title,
  description,
  fields,
  defaults = {},
  onSubmit,
  onClose,
  submitLabel = 'Lưu thay đổi',
}: {
  title: string
  description?: string
  fields: Field[]
  defaults?: FormValues
  onSubmit: (values: FormValues) => Promise<unknown>
  onClose: () => void
  submitLabel?: string
}) {
  const {
    register,
    control,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({ defaultValues: defaults })
  const [error, setError] = useState<unknown>(null)
  const submit = handleSubmit(async (values) => {
    setError(null)
    const data = { ...values }
    fields.forEach((f) => {
      if (data[f.name] === '') data[f.name] = f.required ? '' : null
      else if (f.type === 'number' && data[f.name] != null) data[f.name] = Number(data[f.name])
    })
    try {
      await onSubmit(data)
      onClose()
    } catch (e) {
      setError(e)
    }
  })
  return (
    <Dialog.Root
      open
      onOpenChange={(open) => {
        if (!open && !isSubmitting) onClose()
      }}
    >
      <Dialog.Portal>
        <Dialog.Overlay className="dialog-overlay" />
        <Dialog.Content
          className="dialog-content"
          onPointerDownOutside={(e) => {
            if (isSubmitting) e.preventDefault()
          }}
          onEscapeKeyDown={(e) => {
            if (isSubmitting) e.preventDefault()
          }}
        >
          <div className="dialog-heading">
            <div>
              <Dialog.Title>{title}</Dialog.Title>
              <Dialog.Description>
                {description || 'Kiểm tra thông tin trước khi lưu.'}
              </Dialog.Description>
            </div>
            <Dialog.Close asChild>
              <button className="icon-button" aria-label="Đóng" disabled={isSubmitting}>
                <Icon name="x" />
              </button>
            </Dialog.Close>
          </div>
          <form onSubmit={submit} noValidate>
            <div className="form-grid">
              {fields.map((f) => {
                const id = `field-${f.name}`,
                  error = errors[f.name]?.message,
                  { ref, ...reg } = f.remote
                    ? { ref: undefined }
                    : register(f.name, {
                        required: f.required
                          ? `Vui lòng nhập ${f.label.toLocaleLowerCase('vi')}.`
                          : false,
                        minLength: f.minLength
                          ? { value: f.minLength, message: `Tối thiểu ${f.minLength} ký tự.` }
                          : undefined,
                        maxLength: {
                          value: f.maxLength || 10000,
                          message: `Tối đa ${f.maxLength || 10000} ký tự.`,
                        },
                        min:
                          f.min == null
                            ? undefined
                            : { value: f.min, message: `Giá trị tối thiểu ${f.min}.` },
                        max:
                          f.max == null
                            ? undefined
                            : { value: f.max, message: `Giá trị tối đa ${f.max}.` },
                        validate: (value, values) => {
                          const text = String(value ?? '').trim()
                          if (f.required && !text) return 'Vui lòng nhập thông tin.'
                          if (
                            text &&
                            f.type === 'email' &&
                            !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(text)
                          )
                            return 'Email không hợp lệ.'
                          if (
                            text &&
                            f.type === 'number' &&
                            f.step === '1' &&
                            !Number.isSafeInteger(Number(value))
                          )
                            return 'Vui lòng nhập số nguyên.'
                          if (
                            f.type === 'password' &&
                            new TextEncoder().encode(String(value ?? '')).length > 72
                          )
                            return 'Mật khẩu tối đa 72 byte UTF-8.'
                          return f.validate ? f.validate(value, values) : true
                        },
                      })
                return (
                  <div
                    key={f.name}
                    className={cn(
                      'field',
                      f.wide && 'field-wide',
                      f.type === 'checkbox' && 'field-checkbox',
                    )}
                  >
                    <label htmlFor={id}>
                      {f.label}
                      {f.required && <span aria-hidden="true"> *</span>}
                    </label>
                    {f.remote ? (
                      <Controller
                        control={control}
                        name={f.name}
                        rules={{ required: f.required ? 'Vui lòng chọn một giá trị.' : false }}
                        render={({ field }) => (
                          <RemoteSelect
                            field={f}
                            id={id}
                            value={field.value}
                            onChange={field.onChange}
                            invalid={!!error}
                          />
                        )}
                      />
                    ) : f.type === 'select' ? (
                      <select
                        {...reg}
                        ref={ref}
                        id={id}
                        aria-invalid={!!error}
                        aria-describedby={`${id}-help`}
                        disabled={f.readOnly}
                      >
                        <option value="">{f.placeholder || 'Chọn…'}</option>
                        {f.options?.map((o) => (
                          <option value={o.value} key={o.value}>
                            {o.label}
                          </option>
                        ))}
                      </select>
                    ) : f.type === 'textarea' ? (
                      <textarea
                        {...reg}
                        ref={ref}
                        id={id}
                        rows={5}
                        maxLength={f.maxLength || 10000}
                        placeholder={f.placeholder}
                        readOnly={f.readOnly}
                        aria-invalid={!!error}
                        aria-describedby={`${id}-help`}
                      />
                    ) : (
                      <input
                        {...reg}
                        ref={ref}
                        id={id}
                        type={f.type || 'text'}
                        step={f.step || (f.type === 'number' ? 'any' : undefined)}
                        placeholder={f.placeholder}
                        readOnly={f.readOnly}
                        autoComplete={f.type === 'password' ? 'new-password' : 'off'}
                        aria-invalid={!!error}
                        aria-describedby={`${id}-help`}
                      />
                    )}
                    <small id={`${id}-help`} className={error ? 'field-error' : ''}>
                      {error ? String(error) : f.helper}
                    </small>
                  </div>
                )
              })}
            </div>
            {error != null && (
              <p className="form-error" role="alert">
                {toApiError(error).message}
              </p>
            )}
            <div className="form-footer">
              <Button type="button" variant="secondary" disabled={isSubmitting} onClick={onClose}>
                Hủy
              </Button>
              <Button type="submit" pending={isSubmitting}>
                {submitLabel}
              </Button>
            </div>
          </form>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  )
}
export function Confirm({
  title,
  description,
  onConfirm,
  onClose,
  label = 'Xác nhận',
  danger = false,
}: {
  title: string
  description: string
  onConfirm: () => Promise<unknown>
  onClose: () => void
  label?: string
  danger?: boolean
}) {
  const [pending, setPending] = useState(false),
    [error, setError] = useState<unknown>(null)
  return (
    <AlertDialog.Root
      open
      onOpenChange={(open) => {
        if (!open && !pending) onClose()
      }}
    >
      <AlertDialog.Portal>
        <AlertDialog.Overlay className="dialog-overlay" />
        <AlertDialog.Content className="dialog-content confirm-content">
          <AlertDialog.Title>{title}</AlertDialog.Title>
          <AlertDialog.Description>{description}</AlertDialog.Description>
          {error != null && (
            <p role="alert" className="form-error">
              {toApiError(error).message}
            </p>
          )}
          <div className="form-footer">
            <Button variant="secondary" disabled={pending} onClick={onClose}>
              Quay lại
            </Button>
            <Button
              variant={danger ? 'danger' : 'primary'}
              pending={pending}
              onClick={async () => {
                setPending(true)
                setError(null)
                try {
                  await onConfirm()
                  onClose()
                } catch (e) {
                  setError(e)
                } finally {
                  setPending(false)
                }
              }}
            >
              {label}
            </Button>
          </div>
        </AlertDialog.Content>
      </AlertDialog.Portal>
    </AlertDialog.Root>
  )
}
