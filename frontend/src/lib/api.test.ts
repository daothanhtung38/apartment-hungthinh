import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AxiosError, AxiosHeaders, type AxiosAdapter, type InternalAxiosRequestConfig } from 'axios'
import { api, ApiError, http, publicHttp, refreshSession, unpack, toApiError } from './api'
import { useSession } from './session'

const originalProtected = http.defaults.adapter
const originalPublic = publicHttp.defaults.adapter
const tokens = {
  accessToken: 'access-new',
  refreshToken: 'refresh-new',
  tokenType: 'Bearer',
  expiresIn: 900,
}
const ok = (config: InternalAxiosRequestConfig, data: unknown) => ({
  data: { status: true, data },
  status: 200,
  statusText: 'OK',
  headers: {},
  config,
})
const denied = (config: InternalAxiosRequestConfig, status: number) =>
  new AxiosError('Rejected', 'ERR_BAD_RESPONSE', config, undefined, {
    config,
    status,
    data: { userMessage: 'Server message', internalMessage: 'Never expose stack' },
    headers: { 'retry-after': '60' },
    statusText: 'Rejected',
  })
beforeEach(() => {
  useSession.getState().clear()
  useSession
    .getState()
    .setTokens({ ...tokens, accessToken: 'access-old', refreshToken: 'refresh-old' })
})
afterEach(() => {
  http.defaults.adapter = originalProtected
  publicHttp.defaults.adapter = originalPublic
  useSession.getState().clear()
  vi.restoreAllMocks()
})

describe('API and refresh token rotation', () => {
  it('preserves the server login error for incorrect credentials', () => {
    const error = denied({ headers: new AxiosHeaders() } as InternalAxiosRequestConfig, 401)
    error.response!.data.userMessage = 'Tên đăng nhập hoặc mật khẩu không chính xác'
    expect(toApiError(error).message).toBe('Tên đăng nhập hoặc mật khẩu không chính xác')
  })
  it('shows the proxy message when the backend is unavailable', () => {
    const error = denied({ headers: new AxiosHeaders() } as InternalAxiosRequestConfig, 502)
    error.response!.data.userMessage = 'Không kết nối được backend.'
    expect(toApiError(error).message).toBe('Không kết nối được backend.')
  })
  it('discards successful responses from an earlier session', async () => {
    let release!: () => void
    http.defaults.adapter = async (config) => {
      await new Promise<void>((resolve) => {
        release = resolve
      })
      return ok(config, { private: 'previous user' })
    }
    const pending = api('/private')
    await vi.waitFor(() => expect(release).toBeTypeOf('function'))
    useSession.getState().clear()
    release()
    await expect(pending).rejects.toThrow('Phiên đã thay đổi')
  })
  it('treats a failure envelope at HTTP 200 as failure without exposing internal messages', () => {
    expect(() =>
      unpack({
        status: false,
        userMessage: 'Không thể xóa',
        internalMessage: 'DB password',
        data: null,
      }),
    ).toThrow('Không thể xóa')
    expect(
      toApiError(denied({ headers: new AxiosHeaders() } as InternalAxiosRequestConfig, 503))
        .message,
    ).not.toContain('Never expose')
  })
  it('shares one refresh between simultaneous 401s and retries with the rotated token', async () => {
    let refreshCount = 0
    publicHttp.defaults.adapter = async (config) => {
      refreshCount++
      await new Promise((resolve) => setTimeout(resolve, 10))
      return ok(config, tokens)
    }
    http.defaults.adapter = async (config) => {
      if (config.headers.get('Authorization') === 'Bearer access-old') throw denied(config, 401)
      return ok(config, config.url)
    }
    await expect(Promise.all([api('/first'), api('/second'), api('/third')])).resolves.toEqual([
      '/first',
      '/second',
      '/third',
    ])
    expect(refreshCount).toBe(1)
    expect(useSession.getState().refreshToken).toBe('refresh-new')
    expect(sessionStorage.getItem('hungthinh.refresh-token')).toBe('refresh-new')
    expect(sessionStorage.getItem('accessToken')).toBeNull()
  })
  it('clears an invalid refresh token but preserves it during a service outage', async () => {
    publicHttp.defaults.adapter = async (config) => {
      throw denied(config, 503)
    }
    await expect(refreshSession()).rejects.toMatchObject({ status: 503 })
    expect(useSession.getState().refreshToken).toBe('refresh-old')
    publicHttp.defaults.adapter = async (config) => {
      throw denied(config, 401)
    }
    await expect(refreshSession()).rejects.toMatchObject({ status: 401 })
    expect(useSession.getState().refreshToken).toBeNull()
  })
  it('does not resurrect a session if logout occurs while refresh is pending', async () => {
    let release!: () => void
    publicHttp.defaults.adapter = async (config) => {
      await new Promise<void>((resolve) => {
        release = resolve
      })
      return ok(config, tokens)
    }
    const pending = refreshSession()
    await vi.waitFor(() => expect(release).toBeTypeOf('function'))
    useSession.getState().clear()
    release()
    await expect(pending).rejects.toBeInstanceOf(ApiError)
    expect(useSession.getState().accessToken).toBeNull()
  })
  it('stops after one refresh when the replacement token is also rejected', async () => {
    const refresh = vi.fn<AxiosAdapter>(async (config) => ok(config, tokens))
    publicHttp.defaults.adapter = refresh
    http.defaults.adapter = async (config) => {
      throw denied(config, 401)
    }
    await expect(api('/protected')).rejects.toMatchObject({ status: 401 })
    expect(refresh).toHaveBeenCalledTimes(1)
    expect(useSession.getState().refreshToken).toBeNull()
  })
  it('preserves the retry-after delay on rate limiting', () => {
    const result = toApiError(
      denied({ headers: new AxiosHeaders() } as InternalAxiosRequestConfig, 429),
    )
    expect(result.status).toBe(429)
    expect(result.retryAfter).toBe('60')
  })
})
