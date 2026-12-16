import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { VitePWA } from 'vite-plugin-pwa'
import layoutSave from './vite-plugin-layout-save.ts'

export default defineConfig({
  plugins: [
    react(),
    layoutSave(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['assets/icons/icon.svg'],
      manifest: {
        name: '책 동아리',
        short_name: '책 동아리',
        description: '책을 읽으면 부원이 늘어나는 독서 동아리 게임',
        lang: 'ko',
        start_url: '/',
        display: 'standalone',
        orientation: 'any',
        background_color: '#f6efe3',
        theme_color: '#6b4a2f',
        icons: [
          { src: '/assets/icons/icon.svg', sizes: 'any', type: 'image/svg+xml', purpose: 'any' },
        ],
      },
      workbox: {
        // 테스트 HTML과 지연 로드되는 3D/Pixi 청크는 첫 방문 precache 에서 제외
        globIgnores: [
          '**/shelf-test/**',
          '**/shelf-test.html',
          '**/demo-phone.html',
          '**/LibraryShelf3D-*.js',
          '**/registry-*.js',
          '**/Geometry-*.js',
          '**/CanvasSource-*.js',
          '**/browserAll-*.js',
          '**/mockApi-*.js',
          '**/WebGPURenderer-*.js',
          '**/WebGLRenderer-*.js',
          '**/CanvasRenderer-*.js',
          '**/RenderTargetSystem-*.js',
          '**/BitmapFont-*.js',
        ],
        // API 응답은 캐시하지 않음. 따로 있는 .html 페이지(데모 틀, 서재 테스트 등)는 앱 index.html 로 바꿔 치지 않음
        navigateFallbackDenylist: [/^\/api\//, /\.html(\?|$)/],
      },
    }),
  ],
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (/[\\/]node_modules[\\/](react|react-dom|react-router|react-router-dom|scheduler)[\\/]/.test(id)) {
            return 'react-vendor'
          }
          return undefined
        },
      },
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
