/**
 * 功能演示视频录制（纯画面，无字幕、无配音、无标题卡）
 *
 * 只做一件事：把「点哪个按钮 → 跳到哪个页面 → 页面有什么」这条路径真实走一遍并录下来。
 * 页面上唯一的额外元素是一个跟随鼠标的指针图形（便于看清点击位置），不含任何文字。
 *
 * 换角色必须重新登录：访问令牌只存内存（ADR-04），不落 localStorage，所以四个角色各起一个
 * context 各录一段，最后用 ffmpeg 按顺序拼成一个 mp4。
 *
 * 用法：
 *   node scripts/verify/record-demo.mjs --dry     # 只校验点击目标能否命中，不出片
 *   node scripts/verify/record-demo.mjs           # 正式录制四段
 *   node scripts/verify/record-demo.mjs --only=1  # 只录第 1 段
 *
 * 产物：.cache/demo/video/seg-*.webm
 */
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = fileURLToPath(new URL('../../', import.meta.url))
const BASE = process.env.DEMO_BASE || 'http://192.168.40.136'
const EDGE = process.env.BROWSER_PATH || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
const VIDEO_DIR = path.join(ROOT, '.cache/demo/video')
const DRY = process.argv.includes('--dry')
const ONLY = (process.argv.find(a => a.startsWith('--only=')) || '').split('=')[1]

const W = 1600, H = 900

function accounts () {
  const f = process.env.E2E_ACCOUNTS || path.join(ROOT, '.cache/demo/accounts.json')
  let m = {}
  try { m = JSON.parse(fs.readFileSync(f, 'utf8')) } catch { /* 退回环境变量 */ }
  const out = {}
  for (const k of ['analyst01', 'lead01', 'sysadmin', 'auditor01']) {
    const v = m[k] || process.env['PW_' + k.toUpperCase()]
    if (v) out[k] = v
  }
  const miss = ['analyst01', 'lead01', 'sysadmin', 'auditor01'].filter(k => !out[k])
  if (miss.length) {
    console.error('缺少口令：' + miss.join(', ') + '（.cache/demo/accounts.json 或 PW_<账号>）')
    process.exit(2)
  }
  return out
}

/** 只注入鼠标指针（含点击涟漪），不含任何文字元素 */
const CURSOR_ONLY = () => {
  const mount = () => {
    if (!document.body) return setTimeout(mount, 50)
    if (document.getElementById('__dCur')) return

    const st = document.createElement('style')
    st.textContent = `
      #__dCur{position:fixed;left:0;top:0;width:26px;height:26px;z-index:2147483646;pointer-events:none;
        will-change:transform;filter:drop-shadow(0 3px 4px rgba(0,0,0,.42))}
      #__dRing{position:fixed;border:2px solid rgba(24,144,255,.95);border-radius:50%;
        z-index:2147483645;pointer-events:none;opacity:0}
    `
    document.head.appendChild(st)

    const cur = document.createElement('div')
    cur.id = '__dCur'
    cur.innerHTML = '<svg width="26" height="26" viewBox="0 0 24 24"><path d="M4 2 L18 10.6 L11.4 11.9 L14.2 19.4 L11.6 20.4 L8.8 12.9 L4 16.4 Z" fill="#ffffff" stroke="#0b0f16" stroke-width="1.6" stroke-linejoin="round"/></svg>'
    document.body.appendChild(cur)

    const ring = document.createElement('div')
    ring.id = '__dRing'
    document.body.appendChild(ring)

    document.addEventListener('mousemove', e => {
      cur.style.transform = `translate(${e.clientX - 3}px,${e.clientY - 3}px)`
    }, true)

    document.addEventListener('mousedown', e => {
      ring.style.transition = 'none'
      ring.style.width = '10px'; ring.style.height = '10px'; ring.style.opacity = '1'
      ring.style.left = (e.clientX - 5) + 'px'; ring.style.top = (e.clientY - 5) + 'px'
      requestAnimationFrame(() => {
        ring.style.transition = 'all .5s cubic-bezier(.2,.7,.3,1)'
        ring.style.width = '52px'; ring.style.height = '52px'
        ring.style.left = (e.clientX - 26) + 'px'; ring.style.top = (e.clientY - 26) + 'px'
        ring.style.opacity = '0'
      })
    }, true)
  }
  mount()
}

// ---------- 动作 ----------
// dry 模式放慢一点点即可：压得太狠会让图表/下拉还没渲染就去找元素，出现假性 MISS
const sleep = ms => new Promise(r => setTimeout(r, DRY ? Math.max(320, ms * 0.55) : ms))

async function locate (page, target) {
  const el = typeof target === 'string' ? page.locator(target).first() : target
  if (!(await el.count())) return null
  await el.scrollIntoViewIfNeeded().catch(() => {})
  await sleep(180)
  const box = await el.boundingBox()
  return box ? { el, box } : null
}

/** 滑块式移动后点击：让观众看清"移到哪个按钮、按下、页面变了" */
async function tap (page, target, { wait = 0, ms = 640, label = '' } = {}) {
  const hit = await locate(page, target)
  if (!hit) {
    if (DRY) { console.log(`  MISS  ${label || String(target)}`); return false }
    throw new Error('目标未命中: ' + (label || String(target)))
  }
  if (DRY) {
    const ok = await hit.el.click({ timeout: 6000 }).then(() => true).catch(e => {
      console.log(`  CLICK-FAIL ${label || String(target)}: ${String(e.message).split('\n')[0].slice(0, 90)}`)
      return false
    })
    if (ok) console.log(`  OK    ${label || String(target)}  @ ${Math.round(hit.box.x)},${Math.round(hit.box.y)}`)
    return ok
  }
  await page.mouse.move(hit.box.x + hit.box.width / 2, hit.box.y + Math.min(hit.box.height / 2, 34), {
    steps: Math.max(8, Math.round(ms / 18))
  })
  await sleep(150)
  await page.mouse.down(); await sleep(90); await page.mouse.up()
  if (wait) await sleep(wait)
  return true
}

/** 只移动不点击：用于"划过图表/表格"这类浏览动作 */
async function moveTo (page, target, { ms = 700, hold = 1100, label = '' } = {}) {
  const hit = await locate(page, target)
  if (!hit) { if (DRY) console.log(`  MISS(move) ${label || String(target)}`); return false }
  if (DRY) return true
  await page.mouse.move(hit.box.x + hit.box.width / 2, hit.box.y + Math.min(hit.box.height / 2, 30), {
    steps: Math.max(8, Math.round(ms / 18))
  })
  await sleep(hold)
  return true
}

async function typeInto (page, selector, text, delay = 100) {
  await tap(page, selector, { wait: 300 })
  await page.locator(selector).first().pressSequentially(text, { delay })
  await sleep(300)
}

async function login (page, user, pass, landsAt) {
  await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await sleep(1200)
  await typeInto(page, 'input[autocomplete="username"]', user, 115)
  await typeInto(page, 'input[autocomplete="current-password"]', pass, 100)
  await tap(page, 'button.submit', { wait: 300 })
  await page.waitForURL(u => !String(u).includes('/login'), { timeout: 20000 }).catch(() => {})
  await page.waitForLoadState('networkidle').catch(() => {})
  await sleep(3000)
  const at = new URL(page.url()).pathname
  console.log(`  登录 ${user} → ${at}${landsAt && at !== landsAt ? `  ⚠ 期望 ${landsAt}` : ''}`)
  return at
}

async function nav (page, label, wait = 2600) {
  await tap(page, page.locator('a.nav-item', { hasText: label }).first(), { wait, label: '导航:' + label })
  await page.waitForLoadState('networkidle').catch(() => {})
  await sleep(600)
}

async function grabDownload (page, target, destName, label = '') {
  const dest = path.join(VIDEO_DIR, '_downloads', destName)
  fs.mkdirSync(path.dirname(dest), { recursive: true })
  if (DRY) {
    const hit = await locate(page, target)
    console.log(hit ? `  OK    ${label}（下载）` : `  MISS  ${label}（下载）`)
    return null
  }
  const [dl] = await Promise.all([
    page.waitForEvent('download', { timeout: 25000 }),
    tap(page, target, { wait: 200, label })
  ])
  await dl.saveAs(dest)
  console.log(`  下载 ${dl.suggestedFilename()} ${(fs.statSync(dest).size / 1024).toFixed(0)}KB`)
  await sleep(1100)
  return dest
}

/** 上传：走真实弹窗 → 选文件 → 开始导入 */
async function upload (page, file, waitAfter) {
  await tap(page, page.locator('button', { hasText: '导入数据' }).first(), { wait: 1600, label: '导入数据' })
  if (DRY) {
    const n = await page.locator('.el-dialog input[type=file]').count()
    console.log(n ? '  OK    弹窗内 file 输入' : '  MISS  弹窗内 file 输入')
    await page.keyboard.press('Escape'); await sleep(400)
    return
  }
  await page.locator('.el-dialog input[type=file]').first().setInputFiles(file)
  await sleep(1500)
  await tap(page, page.locator('.el-dialog button', { hasText: '开始导入' }).first(), { wait: waitAfter, label: '开始导入' })
  await page.keyboard.press('Escape')
  await sleep(900)
}

// ---------- 四段 ----------
const seg1 = async (page, tok) => {
  await login(page, 'analyst01', tok.analyst01, '/dashboard')
  await sleep(1200)

  // 概览：划过 KPI 与图表
  await moveTo(page, page.locator('.stat').first(), { hold: 900 })
  await sleep(800)
  await moveTo(page, page.locator('canvas').first(), { ms: 900, hold: 2400 })
  await page.mouse.move(700, 700, { steps: 14 }); await sleep(1200)
  await moveTo(page, page.locator('.stat').nth(3), { hold: 1400 })
  await sleep(1000)

  // 分析
  await nav(page, '岗位需求与技能分析', 3200)
  await moveTo(page, page.locator('canvas').first(), { hold: 2200 })
  await sleep(700)
  await tap(page, page.locator('.el-select__wrapper').first(), { wait: 1000, label: '城市下拉' })
  await tap(page, page.locator('.el-select-dropdown__item', { hasText: '北京' }).first(), { wait: 900, label: '北京' })
  await tap(page, page.locator('button', { hasText: '查询' }).first(), { wait: 3200, label: '查询' })
  await moveTo(page, page.locator('canvas').first(), { hold: 2000 })
  await sleep(600)
  await tap(page, page.locator('button', { hasText: '重置' }).first(), { wait: 3000, label: '重置' })
  await moveTo(page, page.locator('table').first(), { ms: 800, hold: 2200 })
  await sleep(600)

  // 需求预测
  await tap(page, page.locator('button', { hasText: '需求预测' }).first(), { wait: 3600, label: '需求预测' })
  await moveTo(page, page.locator('canvas').first(), { ms: 900, hold: 3000 })
  await page.mouse.wheel(0, 320); await sleep(1600)
  await page.mouse.wheel(0, -320); await sleep(1000)

  // 调整建议
  await nav(page, '专业调整建议', 3000)
  await moveTo(page, page.locator('.el-tag').first(), { hold: 1500 })
  await sleep(600)
  await page.mouse.wheel(0, 420); await sleep(1800)
  await page.mouse.wheel(0, -420); await sleep(1000)

  // 课程体系
  await nav(page, '课程体系与知识点', 3000)
  await moveTo(page, page.locator('table').first(), { ms: 800, hold: 2000 })
  await tap(page, page.locator('button', { hasText: 'AI 协同软件开发' }).first(), { wait: 2800, label: '课程' })
  await page.mouse.wheel(0, 520); await sleep(1800)
  await page.mouse.wheel(0, -520); await sleep(1000)

  // 数据导入：合规 + 不合规
  await nav(page, '数据导入与分析', 3000)
  await moveTo(page, page.locator('table').first(), { ms: 800, hold: 2000 })
  await sleep(600)
  await upload(page, path.join(ROOT, 'samples/import-ok.csv'), 4200)
  await moveTo(page, page.locator('table').first(), { ms: 800, hold: 2600 })
  await sleep(800)
  await upload(page, path.join(ROOT, 'samples/import-bad.csv'), 4800)
  await page.mouse.wheel(0, 300); await sleep(1600)
  await page.mouse.wheel(0, -300); await sleep(900)

  // AI
  await nav(page, 'AI 大模型', 3000)
  await moveTo(page, page.locator('canvas').first(), { hold: 2400 })
  await page.mouse.wheel(0, 500); await sleep(1800)
  await page.mouse.wheel(0, -500); await sleep(900)

  // 报告
  await nav(page, '报告与成果', 3000)
  await moveTo(page, page.locator('table').first(), { ms: 800, hold: 2000 })
  await sleep(500)
  await grabDownload(page, page.locator('button', { hasText: 'PDF' }).first(), 'report-1.pdf', 'PDF 下载')
  await grabDownload(page, page.locator('button', { hasText: 'Word' }).first(), 'report-1.docx', 'Word 下载')
  await grabDownload(page, page.locator('button', { hasText: 'Excel' }).first(), 'report-1.xlsx', 'Excel 下载')
  await sleep(1200)
}

const seg2 = async (page, tok) => {
  await login(page, 'lead01', tok.lead01, '/dashboard')
  await sleep(1000)
  await nav(page, '专业调整建议', 3200)
  await moveTo(page, page.locator('table, .el-tag').first(), { hold: 1800 })
  await sleep(700)

  await tap(page, page.locator('button', { hasText: '确认建议' }).first(), { wait: 1800, label: '确认建议' })
  for (const sel of ['.el-message-box', '.el-dialog']) {
    if (await page.locator(sel).count()) {
      await sleep(1200)
      const btn = page.locator(`${sel} button`, { hasText: /确定|确认/ }).last()
      if (await btn.count()) await tap(page, btn, { wait: 3200, label: '弹窗确定' })
      break
    }
  }
  await moveTo(page, page.locator('.stat').first(), { hold: 2400 })
  await page.mouse.wheel(0, 420); await sleep(1800)
  await page.mouse.wheel(0, -420); await sleep(1000)
}

const seg3 = async (page, tok) => {
  await login(page, 'sysadmin', tok.sysadmin, '/system')
  await sleep(1000)
  await moveTo(page, page.locator('.el-table__row').first(), { hold: 2000 })
  await page.mouse.wheel(0, 700); await sleep(2000)
  await page.mouse.wheel(0, -700); await sleep(1000)

  const t1 = page.locator('.el-tabs__item, .el-radio-button__inner', { hasText: '角色权限' }).first()
  if (await t1.count()) { await tap(page, t1, { wait: 2600, label: '页签:角色权限' }); await moveTo(page, page.locator('table').first(), { hold: 2200 }) }
  const t2 = page.locator('.el-tabs__item, .el-radio-button__inner', { hasText: '系统信息' }).first()
  if (await t2.count()) { await tap(page, t2, { wait: 2400, label: '页签:系统信息' }); await sleep(1800) }
  const t3 = page.locator('.el-tabs__item, .el-radio-button__inner', { hasText: '账号' }).first()
  if (await t3.count()) { await tap(page, t3, { wait: 2400, label: '页签:账号' }); await sleep(1600) }
}

const seg4 = async (page, tok) => {
  await login(page, 'auditor01', tok.auditor01, '/system')
  await sleep(1000)
  await page.mouse.wheel(0, 700); await sleep(2200)
  await moveTo(page, page.locator('table').first(), { ms: 800, hold: 3000 })
  await sleep(800)
  const exp = page.locator('button', { hasText: /导出/ }).first()
  if (await exp.count()) await grabDownload(page, exp, 'audit.csv', '审计 CSV 导出')
  await page.mouse.wheel(0, -700); await sleep(1500)
}

const SEGMENTS = [
  { id: 1, name: 'seg-1-analyst', title: '段1 数据分析员', fn: seg1 },
  { id: 2, name: 'seg-2-lead', title: '段2 专业负责人', fn: seg2 },
  { id: 3, name: 'seg-3-sysadmin', title: '段3 系统管理员', fn: seg3 },
  { id: 4, name: 'seg-4-auditor', title: '段4 审计员', fn: seg4 }
]

// ---------- 主流程 ----------
const tok = accounts()
fs.mkdirSync(VIDEO_DIR, { recursive: true })

const chromium = (await import(
  new URL('../../.cache/pw/node_modules/playwright-core/index.mjs', import.meta.url).href
).catch(() => import('playwright-core'))).chromium

const browser = await chromium.launch({
  executablePath: EDGE,
  headless: true,
  args: ['--force-device-scale-factor=1', '--hide-scrollbars']
})

const picked = ONLY ? SEGMENTS.filter(s => String(s.id) === ONLY) : SEGMENTS
console.log(`基线 ${BASE}｜${DRY ? 'DRY（不出片）' : '录制'}｜段数 ${picked.length}\n`)

const started = Date.now()
for (const seg of picked) {
  console.log(`▶ ${seg.title}`)
  const ctxOpts = { viewport: { width: W, height: H }, deviceScaleFactor: 1 }
  if (!DRY) ctxOpts.recordVideo = { dir: VIDEO_DIR, size: { width: W, height: H } }
  const ctx = await browser.newContext(ctxOpts)
  await ctx.addInitScript(CURSOR_ONLY)
  const page = await ctx.newPage()
  page.on('console', m => { if (m.type() === 'error') console.log('  ! console:', m.text().slice(0, 120)) })
  page.on('pageerror', e => console.log('  ! pageerror:', String(e).slice(0, 120)))

  const t0 = Date.now()
  try {
    await seg.fn(page, tok)
  } catch (e) {
    console.log(`  ✗ ${seg.name} 中断: ${String(e.message).slice(0, 200)}`)
  } finally {
    const vid = DRY ? null : page.video()
    await ctx.close()
    if (vid) {
      const dest = path.join(VIDEO_DIR, seg.name + '.webm')
      await vid.saveAs(dest)
      console.log(`  ✓ ${path.basename(dest)}  ${((Date.now() - t0) / 1000).toFixed(0)}s  ${(fs.statSync(dest).size / 1048576).toFixed(1)}MB\n`)
    } else {
      console.log(`  ✓ ${seg.name} dry  ${((Date.now() - t0) / 1000).toFixed(0)}s\n`)
    }
  }
}

await browser.close()
console.log(`总耗时 ${((Date.now() - started) / 1000).toFixed(0)}s｜产物目录 ${VIDEO_DIR}`)
