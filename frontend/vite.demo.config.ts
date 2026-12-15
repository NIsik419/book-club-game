import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// 라이브 리그 시험 페이지만 따로 빌드 (상대 경로라 아무 곳에나 올려도 열림)
export default defineConfig({
  base: './',
  plugins: [react()],
  build: {
    outDir: 'dist-demo',
    rollupOptions: { input: 'rig-demo.html' },
  },
})
