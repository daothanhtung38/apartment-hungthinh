import { QueryClient } from '@tanstack/react-query'
import { ApiError } from './api'
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30000,
      gcTime: 300000,
      refetchOnWindowFocus: false,
      retry: (count, error) =>
        count < 1 &&
        (!(error instanceof ApiError) || (error.status >= 500 && error.status !== 503)),
    },
    mutations: { retry: false },
  },
})
