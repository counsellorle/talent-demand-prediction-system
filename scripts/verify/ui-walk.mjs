/**
 * 前端逐页巡检（录制前的"画面体检"）：站内点击逐页、统计控制台错误与失败请求、截图存档。
 *
 * 为什么不用 page.goto 逐页访问：访问令牌只存内存（ADR-04），整页刷新会掉登录跳回 /login。
 * 所以这里统一从侧栏 a.nav-item 点击跳转，模拟真实操作路径。
 *
 * 用法：
 *   node scripts/verify/ui-walk.mjs
 *   E2E_BASE=http://192.168.40.136 node scripts/verify/ui-walk.mjs
 *   BROWSER_PATH=/path/to/chrome node scripts/verify/ui-walk.mjs     # 默认用系统 Edge
 *
 * 依赖：playwright-core（本项目安装在 .cache/pw，脚本会自动找）
 * 口令：同 core-e2e.mjs（.cache/demo/accounts.json 或 PW_<账号> 环境变量）
 * 产物：.cache/demo/shots/*.png + summary.json
 */
import fs from 'node:fs'
import { fileURLToPath } from 'node:url'

const BASE = process.env.E2E_BASE || 'http://192.168.40.136'
const EDGE = process.env.BROWSER_PATH || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
const OUT = fileURLToPath(new URL('../../.cache/demo/shots', import.meta.url))
fs.mkdirSync(OUT, { recursive: true })

function accounts() {
  const f = process.env.E2E_ACCOUNTS || fileURLToPath(new URL('../../.cache/demo/accounts.json', import.meta.url))
  let m = {}
  try { m = JSON.parse(fs.readFileSync(f, 'utf8')) } catch { /* 退回环境变量 */ }
  const pw = {}
  for (const k of ['analyst01', 'sysadmin']) {
    const v = m[k] || process.env['PW_' + k.toUpperCase()]
    if (v) pw[k] = v
  }
  if (!pw.analyst01 || !pw.sysadmin) {
    console.error('缺少口令：需要 analyst01 与 sysadmin（.cache/demo/accounts.json 或 PW_ANALYST01 / PW_SYSADMIN）')
    process.exit(2)
  }
  return pw
}
const PW = accounts()

let chromium
try {
  // 动态 import 必须给 file:// URL，直接传 Windows 路径会被当成裸包名
  chromium = (await import(new URL('../../.cache/pw/node_modules/playwright-core/index.mjs', import.meta.url).href)).chromium
} catch {
  chromium = (await import('playwright-core')).chromium
}

const PAGES = [
  ['产业数据库概览', '/dashboard'],
  ['岗位需求与技能分析', '/analysis'],
  ['专业调整建议', '/adjustment'],
  ['课程体系与知识点', '/curriculum'],
  ['数据导入与分析', '/collection'],
  ['AI 大模型', '/ai'],
  ['报告与成果', '/report']
]

async function login(page, user, pass) {
  await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await page.fill('input[autocomplete="username"]', user)
  await page.fill('input[autocomplete="current-password"]', pass)
  await page.click('button.submit')
  await page.waitForTimeout(3000)
}

const browser = await chromium.launch({ executablePath: EDGE, headless: true })
const ctx = await browser.newContext({ viewport: { width: 1600, height: 900 }, deviceScaleFactor: 1.5 })
const page = await ctx.newPage()
const errors = [], failed = []
page.on('console', m => { if (m.type() === 'error') errors.push(m.text().slice(0, 200)) })
page.on('requestfailed', r => failed.push(`${r.method()} ${r.url().slice(0, 90)} ${r.failure()?.errorText}`))
page.on('response', r => { if (r.status() >= 400 && r.url().includes('/api/')) failed.push(`HTTP ${r.status()} ${r.url().slice(0, 90)}`) })

await login(page, 'analyst01', PW.analyst01)
console.log('登录后落点 =', new URL(page.url()).pathname, '（期望 /dashboard）')

const summary = []
for (const [label, path] of PAGES) {
  const before = { e: errors.length, f: failed.length }
  const link = page.locator('a.nav-item', { hasText: label }).first()
  if (!(await link.count())) { summary.push({ label, path, nav: 'MISSING' }); console.log(`MISSING  ${label}`); continue }
  await link.click()
  await page.waitForTimeout(2600)
  const canvas = await page.locator('canvas').count()
  const title = ((await page.locator('h1,h2,.page-title').first().textContent().catch(() => '')) || '').trim().slice(0, 30)
  await page.screenshot({ path: `${OUT}/${path.slice(1)}.png`, fullPage: true })
  const row = { label, path, url: new URL(page.url()).pathname, canvas, title, newErrors: errors.length - before.e, newFailed: failed.length - before.f }
  summary.push(row)
  console.log(`${label.padEnd(10)} ${row.url.padEnd(13)} 图表=${canvas} 标题=${title.padEnd(16)} 新错误=${row.newErrors} 失败请求=${row.newFailed}`)
}

// 预测看板：藏在分析页的"需求预测"按钮里，不占导航
await page.locator('a.nav-item', { hasText: '岗位需求与技能分析' }).first().click()
await page.waitForTimeout(2000)
const predBtn = page.locator('button', { hasText: '需求预测' }).first()
if (await predBtn.count()) {
  await predBtn.click(); await page.waitForTimeout(2800)
  const canvas = await page.locator('canvas').count()
  await page.screenshot({ path: `${OUT}/prediction.png`, fullPage: true })
  console.log(`需求预测     ${new URL(page.url()).pathname.padEnd(13)} 图表=${canvas}`)
  summary.push({ label: '需求预测', path: '/prediction', url: new URL(page.url()).pathname, canvas })
}

// 三员账号：验证落点与可见菜单（三员分立）
const ctx2 = await browser.newContext({ viewport: { width: 1600, height: 900 }, deviceScaleFactor: 1.5 })
const p2 = await ctx2.newPage()
const e2 = []
p2.on('console', m => { if (m.type() === 'error') e2.push(m.text().slice(0, 150)) })
await login(p2, 'sysadmin', PW.sysadmin)
const land = new URL(p2.url()).pathname
await p2.screenshot({ path: `${OUT}/system.png`, fullPage: true })
const nav = (await p2.locator('a.nav-item').allTextContents()).map(t => t.trim())
console.log(`sysadmin 落点 = ${land}（期望 /system），可见菜单 = ${nav.join(' | ')}`)

fs.writeFileSync(`${OUT}/summary.json`, JSON.stringify({ summary, errors, failed, sysadmin: { land, nav, errors: e2 } }, null, 2))
console.log(`\n控制台错误 ${errors.length} 条，失败请求 ${failed.length} 条，sysadmin 页错误 ${e2.length} 条`)
if (errors.length) console.log(errors.slice(0, 5))
if (failed.length) console.log(failed.slice(0, 5))
await browser.close()
process.exit(errors.length + failed.length + e2.length > 0 ? 1 : 0)
