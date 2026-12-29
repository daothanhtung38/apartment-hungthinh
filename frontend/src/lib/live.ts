import { useEffect } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { create } from 'zustand'
import { useSession } from './session'
import { baseURL, refreshSession } from './api'
export const useLive = create<{ connected: boolean; setConnected: (connected: boolean) => void }>(
  (set) => ({ connected: false, setConnected: (connected) => set({ connected }) }),
)
export function useLiveUpdates() {
  const token = useSession((s) => s.accessToken),
    qc = useQueryClient()
  useEffect(() => {
    if (!token) return
    const controller = new AbortController()
    let retry: ReturnType<typeof setTimeout> | undefined
    const connect = async () => {
      try {
        const response = await fetch(`${baseURL}/live`, {
          headers: { Authorization: `Bearer ${token}` },
          signal: controller.signal,
        })
        if (response.status === 401) {
          await refreshSession()
          return
        }
        if (
          !response.ok ||
          !response.body ||
          !response.headers.get('Content-Type')?.includes('text/event-stream')
        )
          return
        useLive.getState().setConnected(true)
        const reader = response.body.getReader(),
          decoder = new TextDecoder()
        let buffer = ''
        while (!controller.signal.aborted) {
          const { done, value } = await reader.read()
          if (done) break
          buffer += decoder.decode(value, { stream: true }).replace(/\r/g, '')
          let boundary: number
          while ((boundary = buffer.indexOf('\n\n')) >= 0) {
            const event = buffer.slice(0, boundary)
            buffer = buffer.slice(boundary + 2)
            if (event.includes('event:changed'))
              void qc.invalidateQueries({
                predicate: (query) =>
                  [
                    'notifications',
                    'feedback',
                    'invoices',
                    'overview',
                    'financial',
                    'operations',
                  ].includes(String(query.queryKey[0])),
              })
          }
          if (buffer.length > 16384) buffer = ''
        }
      } catch {
        /* Polling remains available when streaming is unavailable. */
      } finally {
        useLive.getState().setConnected(false)
        if (!controller.signal.aborted) retry = setTimeout(() => void connect(), 3000)
      }
    }
    void connect()
    return () => {
      controller.abort()
      clearTimeout(retry)
      useLive.getState().setConnected(false)
    }
  }, [token, qc])
}
