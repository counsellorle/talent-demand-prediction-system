import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

/**
 * 开发代理（P2）：`npm run dev` 时把 /api 转给后端，避免落到 5173 自己。
 * 默认本机 8080；连远端后端用 `VITE_DEV_API_TARGET=http://<host> npm run dev` 覆盖
 * （不要把内网地址写死进仓库）。
 */
const devTarget = process.env.VITE_DEV_API_TARGET ?? 'http://localhost:8080'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: devTarget,
        changeOrigin: true
      }
    }
  },
  build: {
    // 分包（P2）：element-plus 与 echarts 各自成块，避免出现单个 1.1MB 的首屏包。
    // 注意：这是「拆包」不是「减量」——总量不变，首屏可并行加载、缓存命中更细。
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (id.includes('node_modules')) {
            if (id.includes('element-plus')) return 'vendor-element'
            if (id.includes('echarts') || id.includes('zrender')) return 'vendor-charts'
            if (id.includes('vue') || id.includes('pinia') || id.includes('vue-router')) return 'vendor-vue'
            return 'vendor'
          }
        }
      }
    },
    chunkSizeWarningLimit: 800
  }
})
