import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const target = process.env.VITE_BACKEND_URL || 'http://127.0.0.1:18080'
const proxy = {
  '/user': { target, changeOrigin: true },
  '/admin': { target, changeOrigin: true },
  '/internal': { target, changeOrigin: true },
  '/uploads': { target, changeOrigin: true }
}

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '127.0.0.1',
    port: 5173,
    proxy
  },
  preview: {
    host: '127.0.0.1',
    port: 4173,
    proxy
  }
})
