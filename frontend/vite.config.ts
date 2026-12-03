import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// 개발할 때(npm run dev) /api 요청을 로컬 백엔드(8080)로 넘긴다. 운영에서는 nginx 가 같은 일을 한다.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: { '/api': 'http://localhost:8080' },
  },
})
