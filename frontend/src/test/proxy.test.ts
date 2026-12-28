// @vitest-environment node
import { createServer as createHttpServer } from 'node:http'
import { createServer } from 'vite'
import { expect, it } from 'vitest'
import { createApiProxy } from '../../config/api-proxy'

it('returns a readable 502 for login and registration when Spring Boot is stopped', async () => {
  const unused = createHttpServer()
  await new Promise<void>((resolve) => unused.listen(0, '127.0.0.1', resolve))
  const upstreamAddress = unused.address()
  if (!upstreamAddress || typeof upstreamAddress === 'string') throw new Error('No upstream port')
  await new Promise<void>((resolve, reject) =>
    unused.close((error) => (error ? reject(error) : resolve())),
  )
  const server = await createServer({
    configFile: false,
    logLevel: 'silent',
    optimizeDeps: { noDiscovery: true, include: [] },
    server: {
      host: '127.0.0.1',
      port: 0,
      proxy: { '/api': createApiProxy(`http://127.0.0.1:${upstreamAddress.port}`) },
    },
  })
  try {
    await server.listen()
    const address = server.httpServer?.address()
    if (!address || typeof address === 'string') throw new Error('No proxy port')
    for (const action of ['login', 'register']) {
      const result = await fetch(`http://127.0.0.1:${address.port}/api/auth/${action}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: '{}',
      })
      expect(result.status).toBe(502)
      expect(result.headers.get('content-type')).toContain('application/json')
      expect(await result.json()).toMatchObject({
        status: false,
        userMessage: expect.stringContaining('Không kết nối được backend'),
      })
    }
  } finally {
    await server.close()
  }
})
