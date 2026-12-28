import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClientProvider } from '@tanstack/react-query'
import { Toaster } from 'sonner'
import { App } from './app'
import { queryClient } from './lib/query'
import { useSession, useWorkspace } from './lib/session'
import './styles.css'

useSession.subscribe((next, previous) => {
  if (next.epoch !== previous.epoch) {
    void queryClient.cancelQueries()
    queryClient.clear()
    useWorkspace.getState().setApartmentId('')
  }
})
createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <App />
      <Toaster richColors position="top-right" closeButton />
    </QueryClientProvider>
  </StrictMode>,
)
