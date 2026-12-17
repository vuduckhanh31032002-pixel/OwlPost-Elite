import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    host: true,
    allowedHosts: ['.trycloudflare.com'],
    // Chuyển API và WebSocket sang backend để chỉ cần mở 1 cổng ra Internet (link Cloudflare).
    // `vite preview` dùng lại đúng cấu hình này.
    proxy: {
      '/api': { target: 'http://localhost:8081' },
      '/ws': { target: 'ws://localhost:8081', ws: true },
    },
  },
})