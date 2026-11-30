import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// In dev, /api and /ws calls are forwarded to the Spring Boot backend (no CORS setup needed)
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/ws': {
        target: 'http://localhost:8080',
        ws: true
      }
    }
  },
})
