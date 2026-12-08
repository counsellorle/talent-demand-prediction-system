import { defineConfig } from 'vitest/config'
import { fileURLToPath, URL } from 'node:url'

/**
 * 前端单元测试配置（P2）。
 * 与 vite.config.ts 分开：测试只覆盖纯 TS 模块（权限映射 / 请求层），
 * 不需要 vue 插件与 Element Plus 按需解析，省掉整条构建链。
 */
export default defineConfig({
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) }
  },
  test: {
    environment: 'node',
    include: ['tests/**/*.spec.ts']
  }
})
