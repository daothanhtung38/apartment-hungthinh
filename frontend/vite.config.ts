import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { createApiProxy } from './config/api-proxy'
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    plugins: [react(), tailwindcss()],
    server: {
      port: 8081,
      strictPort: true,
      proxy: {
        '/api': createApiProxy(env.API_PROXY_TARGET || 'http://127.0.0.1:8080'),
      },
    },
    build: {
      rollupOptions: {
        output: {
          manualChunks: {
            charts: ['recharts'],
            router: ['react-router-dom'],
            query: ['@tanstack/react-query'],
            forms: ['react-hook-form', '@radix-ui/react-dialog', '@radix-ui/react-alert-dialog'],
          },
        },
      },
    },
  }
})
