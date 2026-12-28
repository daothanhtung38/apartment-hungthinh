import axios, { AxiosError, CanceledError } from 'axios'
import type { InternalAxiosRequestConfig, Method } from 'axios'
import { useSession } from './session'
import type { ApiResult, Tokens, Params } from './types'
export class ApiError extends Error {
  constructor(
    message: string,
    public status = 0,
    public retryAfter?: string,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}
export const baseURL = import.meta.env.VITE_API_BASE_URL || '/api'
export const publicHttp = axios.create({
  baseURL,
  timeout: 20000,
  headers: { 'Content-Type': 'application/json' },
})
export const http = axios.create({
  baseURL,
  timeout: 20000,
  headers: { 'Content-Type': 'application/json' },
})
export function unpack<T>(body: ApiResult<T>): T {
  if (!body.status) throw new ApiError(body.userMessage || 'Không thể thực hiện yêu cầu.', 400)
  return body.data as T
}
export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  if (axios.isAxiosError(error)) {
    const status = error.response?.status || 0,
      body = error.response?.data as ApiResult<unknown> | undefined
    const message =
      status === 429
        ? 'Bạn thao tác hơi nhanh. Vui lòng đợi rồi thử lại.'
        : status === 502
          ? body?.userMessage || 'Không kết nối được backend. Vui lòng kiểm tra máy chủ API.'
          : status === 503
            ? 'Dịch vụ tạm gián đoạn. Vui lòng thử lại sau.'
            : status === 403
              ? 'Bạn không có quyền truy cập dữ liệu này.'
              : status === 401
                ? body?.userMessage || 'Phiên đăng nhập đã hết hạn.'
                : !error.response
                  ? 'Không kết nối được máy chủ. Vui lòng kiểm tra kết nối và thử lại.'
                  : body?.userMessage || 'Yêu cầu không thành công.'
    return new ApiError(message, status, error.response?.headers['retry-after'])
  }
  return new ApiError(error instanceof Error ? error.message : 'Đã xảy ra lỗi.')
}
let refreshing: Promise<Tokens> | null = null
export function refreshSession(): Promise<Tokens> {
  if (refreshing) return refreshing
  const { refreshToken, epoch } = useSession.getState()
  if (!refreshToken) return Promise.reject(new ApiError('Vui lòng đăng nhập.', 401))
  const flight = publicHttp
    .post<ApiResult<Tokens>>('/auth/refresh-token', { refreshToken })
    .then((r) => {
      const tokens = unpack(r.data)
      if (
        useSession.getState().epoch !== epoch ||
        useSession.getState().refreshToken !== refreshToken
      )
        throw new CanceledError('Phiên đã thay đổi')
      useSession.getState().setTokens(tokens)
      return tokens
    })
    .catch((error: unknown) => {
      if (
        ((error instanceof ApiError && [400, 401, 403].includes(error.status)) ||
          (axios.isAxiosError(error) && [400, 401, 403].includes(error.response?.status || 0))) &&
        useSession.getState().epoch === epoch
      )
        useSession.getState().clear()
      throw toApiError(error)
    })
    .finally(() => {
      if (refreshing === flight) refreshing = null
    })
  refreshing = flight
  return flight
}
interface AuthConfig extends InternalAxiosRequestConfig {
  _retry?: boolean
  _epoch?: number
}
http.interceptors.request.use((config: AuthConfig) => {
  const state = useSession.getState()
  config._epoch ??= state.epoch
  if (config._epoch !== state.epoch) throw new CanceledError('Phiên đã thay đổi')
  if (state.accessToken) config.headers.set('Authorization', `Bearer ${state.accessToken}`)
  return config
})
http.interceptors.response.use(
  (r) => {
    if ((r.config as AuthConfig)._epoch !== useSession.getState().epoch)
      throw new CanceledError('Phiên đã thay đổi')
    return r
  },
  async (error: AxiosError) => {
    const config = error.config as AuthConfig | undefined
    if (error.response?.status === 401 && config && !config._retry) {
      if (config._epoch !== useSession.getState().epoch)
        throw new CanceledError('Phiên đã thay đổi')
      config._retry = true
      const current = useSession.getState().accessToken
      const sent = config.headers.get('Authorization')
      const tokens =
        current && sent !== `Bearer ${current}` ? { accessToken: current } : await refreshSession()
      if (config.signal?.aborted) throw new CanceledError()
      config.headers.set('Authorization', `Bearer ${tokens.accessToken}`)
      return http(config)
    }
    if (
      error.response?.status === 401 &&
      config?._retry &&
      config._epoch === useSession.getState().epoch
    )
      useSession.getState().clear()
    throw toApiError(error)
  },
)
export async function api<T>(
  path: string,
  options: { method?: Method; data?: unknown; params?: Params; signal?: AbortSignal } = {},
): Promise<T> {
  const r = await http.request<ApiResult<T>>({ url: path, ...options })
  return unpack(r.data)
}
export async function publicApi<T>(path: string, data: unknown): Promise<T> {
  try {
    return unpack((await publicHttp.post<ApiResult<T>>(path, data)).data)
  } catch (error) {
    throw toApiError(error)
  }
}
