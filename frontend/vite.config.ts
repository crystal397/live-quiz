import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// 개발할 때(npm run dev / npm run preview) /api 요청을 로컬 백엔드로 넘긴다. 운영에서는 nginx 가 같은 일을 한다.
// 두 앱을 동시에 띄울 때는 API_PORT 로 백엔드 포트를 바꾼다 (기본 8080).
const apiPort = process.env.API_PORT ?? '8080'
const proxy = { '/api': `http://localhost:${apiPort}` }
// Cloudflare 터널 주소로 휴대폰 테스트를 할 수 있게 허용한다.
const allowedHosts = ['.trycloudflare.com']

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, proxy, allowedHosts },
  preview: { port: 5173, proxy, allowedHosts },
})
