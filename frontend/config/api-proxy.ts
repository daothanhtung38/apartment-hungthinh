import type { ProxyOptions } from 'vite'

export function createApiProxy(target: string): ProxyOptions {
  return {
    target,
    changeOrigin: true,
    configure(proxy) {
      // Run before Vite's default handler, which otherwise sends an empty HTTP 500.
      proxy.prependListener('error', (_error, _request, response) => {
        if (!('writeHead' in response) || response.headersSent || response.writableEnded) return
        response.writeHead(502, {
          'Content-Type': 'application/json; charset=utf-8',
          'Cache-Control': 'no-store',
        })
        response.end(
          JSON.stringify({
            status: false,
            userMessage:
              'Không kết nối được backend. Vui lòng khởi động Spring Boot ở cổng 8080 hoặc kiểm tra API_PROXY_TARGET.',
          }),
        )
      })
    },
  }
}
