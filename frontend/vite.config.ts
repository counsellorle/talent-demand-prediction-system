import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { readFileSync } from 'node:fs'
import { fileURLToPath, URL } from 'node:url'
import { dirname, resolve } from 'node:path'

/**
 * 开发代理（P2）：`npm run dev` 时把 /api 转给后端，避免落到 5173 自己。
 * 默认本机 8080；连远端后端用 `VITE_DEV_API_TARGET=http://<host> npm run dev` 覆盖
 * （不要把内网地址写死进仓库）。
 */
const devTarget = process.env.VITE_DEV_API_TARGET ?? 'http://localhost:8080'

const rootDir = dirname(fileURLToPath(import.meta.url))
const EP = 'element-plus/es'

/**
 * Element Plus 按需引入为什么不能只用 ElementPlusResolver：
 *
 * <p>那个 resolver 生成的语句是 `import { ElButton } from 'element-plus/es'`，
 * 而 `es/index.mjs` 会 `import defaults.mjs`，后者顶层执行 `makeInstaller([...全部组件])`。
 * 顶层调用属副作用，rollup 无法摇掉 —— 只要碰主入口就等于全量打包
 * （实测：只加 resolver，产物仍旧 814KB，一分未减）。</p>
 *
 * <p>所以这里直接从 element-plus 自身的组件索引文件解析「组件名 → 组件目录」，
 * 让编译产物写成 `element-plus/es/components/button/index.mjs`，绕开主入口的副作用。</p>
 *
 * <p>映射在构建时读取，随依赖版本自动同步，不需要手工维护列表。</p>
 */
function loadElementPlusComponentDirs(): Map<string, string> {
  const indexFile = resolve(rootDir, 'node_modules/element-plus/es/components/index.mjs')
  const source = readFileSync(indexFile, 'utf8')
  // 形如：import { ElButton, ElButtonGroup } from "./button/index.mjs";
  const pattern = /import\s*\{([^}]*)\}\s*from\s*["']\.\/([\w-]+)\/index\.mjs["']/g
  const map = new Map<string, string>()
  let match: RegExpExecArray | null
  while ((match = pattern.exec(source))) {
    const dir = match[2]
    for (const entry of match[1].split(',')) {
      const raw = entry.trim()
      if (!raw) continue
      // 处理 `vLoading as ElLoadingDirective` 这类别名，取对外导出的名字
      const alias = raw.split(/\s+as\s+/)
      const exported = (alias[1] ?? alias[0]).trim()
      if (/^El[\w]+$/.test(exported)) map.set(exported, dir)
    }
  }
  return map
}

const epComponentDirs = loadElementPlusComponentDirs()

/** 模板里的 el-* 组件按需解析。 */
const elementPlusComponents = {
  type: 'component' as const,
  resolve(name: string) {
    if (!name.startsWith('El')) return
    // 兜底：索引里没有的用 kebab-case 猜目录，避免静默变成运行时 resolveComponent
    const dir = epComponentDirs.get(name) ?? name.slice(2).replace(/([a-z])([A-Z])/g, '$1-$2').toLowerCase()
    return {
      name,
      from: `${EP}/components/${dir}/index.mjs`,
      sideEffects: `${EP}/components/${dir}/style/css`
    }
  }
}

/** v-loading 等指令按需解析（指令不是组件，uvc 需要单独一条 resolver）。 */
const elementPlusDirectives = {
  type: 'directive' as const,
  resolve(name: string) {
    if (name === 'loading') {
      return {
        name: 'ElLoadingDirective',
        from: `${EP}/components/loading/index.mjs`,
        sideEffects: `${EP}/components/loading/style/css`
      }
    }
    if (name === 'infinite-scroll') {
      return {
        name: 'ElInfiniteScroll',
        from: `${EP}/components/infinite-scroll/index.mjs`,
        sideEffects: `${EP}/components/infinite-scroll/style/css`
      }
    }
    return undefined
  }
}

export default defineConfig({
  plugins: [
    vue(),
    Components({
      resolvers: [elementPlusComponents, elementPlusDirectives],
      // v-loading 是指令不是组件，需要显式开启指令解析
      directives: true,
      /**
       * dts 关掉：开启后会生成 components.d.ts 把 el-* 升为强类型，
       * 从而暴露既有模板里 9 处 el-table 作用域插槽的 DefaultRow 赋值问题
       * （report/system 页的 row 直接传给业务函数）。那属于独立的类型债，
       * 不在「按需引入」这一改动的范围内，故此处先保持与改动前一致的宽松类型。
       * 若日后要开，需同步给那些插槽加 `as XxxRecord` 断言。
       */
      dts: false
    })
  ],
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
    // 分包（P2）：echarts 单独成块；按需引入后 element-plus 已不再是首屏大头。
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
