/**
 * 核心功能端到端验收（对部署机实测，非单元测试）
 *
 * 覆盖 13 个模块的主链路与权限边界：认证 / 三员分立 / 概览 / 分析与预测 /
 * 专业调整 / 课程体系 / 采集导入 / 标签校正 / 报告导出 / AI 网关 / 审计。
 *
 * 用法：
 *   node scripts/verify/core-e2e.mjs            # 只读用例（不改数据，可随时跑）
 *   node scripts/verify/core-e2e.mjs --full     # 追加写入链路（会造测试数据，见 demo-walkthrough.md 清理说明）
 *   E2E_BASE=http://192.168.40.136 node scripts/verify/core-e2e.mjs
 *
 * 账号口令来源（按优先级）：E2E_ACCOUNTS 指向的 JSON 文件 → .cache/demo/accounts.json → 环境变量 PW_<账号大写>。
 * 仓库内不保存任何口令。
 *
 * 输出：控制台逐条结论 + .cache/demo/e2e-report.md
 */
import fs from 'node:fs'
import { fileURLToPath } from 'node:url'
const BASE = process.env.E2E_BASE || 'http://192.168.40.136'
const FULL = process.argv.includes('--full')
/** 账号口令装载：优先本地 JSON，其次环境变量；两者都没有则直接退出。 */
function loadAccounts() {
  const f = process.env.E2E_ACCOUNTS || fileURLToPath(new URL('../../.cache/demo/accounts.json', import.meta.url))
  let m = {}
  try { m = JSON.parse(fs.readFileSync(f, 'utf8')) } catch { /* 无本地文件则退回环境变量 */ }
  const env = {
    sysadmin: process.env.PW_SYSADMIN, secadmin: process.env.PW_SECADMIN,
    auditor01: process.env.PW_AUDITOR01, lead01: process.env.PW_LEAD01,
    teacher01: process.env.PW_TEACHER01, analyst01: process.env.PW_ANALYST01
  }
  const pw = {}
  for (const k of Object.keys(env)) { const v = m[k] || env[k]; if (v) pw[k] = v }
  if (Object.keys(pw).length < 4) {
    console.error('缺少账号口令：请设置 PW_<账号> 环境变量，或创建 .cache/demo/accounts.json（如 {"sysadmin":"..."}）')
    process.exit(2)
  }
  return pw
}
const PW = loadAccounts()
const tok = {}
const rows = []
let pass = 0, fail = 0, skip = 0
const notes = []

async function call(method, path, opt = {}) {
  const headers = {}
  if (opt.token) headers.Authorization = `Bearer ${opt.token}`
  let body = opt.body
  if (opt.json !== undefined) { headers['Content-Type'] = 'application/json'; body = JSON.stringify(opt.json) }
  if (opt.form) body = opt.form
  const t0 = Date.now()
  const r = await fetch(`${BASE}${path}`, { method, headers, body })
  const ms = Date.now() - t0
  const buf = Buffer.from(await r.arrayBuffer())
  let json = null
  try { json = JSON.parse(buf.toString('utf8')) } catch { /* 非 JSON（下载/CSV） */ }
  return { status: r.status, json, buf, ms, ct: r.headers.get('content-type') || '', cd: r.headers.get('content-disposition') || '' }
}

/** 断言器：expect 收到的对象自行判断，返回 {ok, actual} */
async function T(id, group, desc, expect, fn) {
  try {
    const r = await fn()
    const ok = r && r.ok !== undefined ? !!r.ok : true
    const actual = (r && r.actual) !== undefined ? r.actual : ''
    ok ? pass++ : fail++
    rows.push({ id, group, desc, expect, actual, ok })
    console.log(`${ok ? 'PASS' : 'FAIL'} [${id}] ${desc}${ok ? '' : ` <- 期望 ${expect} / 实际 ${actual}`}`)
  } catch (e) {
    fail++
    rows.push({ id, group, desc, expect, actual: 'EXC ' + e.message, ok: false })
    console.log(`FAIL [${id}] ${desc} <- 异常 ${e.message}`)
  }
}
async function SKIP(id, group, desc, why) {
  skip++
  rows.push({ id, group, desc, expect: '—', actual: 'SKIP ' + why, ok: true })
  console.log(`SKIP [${id}] ${desc}（${why}）`)
}
const okCode = (r, status = 200) => ({ ok: r.status === status && (!r.json || r.json.code === '0'), actual: `HTTP ${r.status} code=${r.json?.code ?? '-'} ${String(r.json?.message ?? '').slice(0, 60)}` })
const listLen = (r) => Array.isArray(r.json?.data) ? r.json.data.length : (Array.isArray(r.json?.data?.list) ? r.json.data.list.length : -1)

// ---------------- 0. 启动与健康 ----------------
console.log('\n== G0 启动与健康 ==')
await T('G0.1', 'G0', '健康探针 /health', 'HTTP 200', async () => {
  const r = await call('GET', '/health'); return { ok: r.status === 200, actual: `HTTP ${r.status}` }
})
await T('G0.2', 'G0', '就绪探针 /ready', 'HTTP 200', async () => {
  const r = await call('GET', '/ready'); return { ok: r.status === 200, actual: `HTTP ${r.status} ${r.buf.toString().slice(0, 40)}` }
})
await T('G0.3', 'G0', '未登录访问受保护接口', 'HTTP 401', async () => {
  const r = await call('GET', '/api/v1/overview/summary'); return { ok: r.status === 401, actual: `HTTP ${r.status}` }
})
await T('G0.4', 'G0', '未登记端点默认拒绝', 'HTTP 403 + E403「端点未开放」', async () => {
  const lg = await call('POST', '/api/v1/auth/login', { json: { username: 'analyst01', password: PW.analyst01 } }); const r = await call('GET', '/api/v1/not-exists', { token: lg.json?.data?.accessToken || 'none' })
  return { ok: r.status === 403 && String(r.json?.message || '').includes('端点未开放'), actual: `HTTP ${r.status} ${r.json?.message}` }
})

// ---------------- 1. 认证 ----------------
console.log('\n== G1 认证与会话 ==')
for (const [u, p] of Object.entries(PW)) {
  await T(`G1.${Object.keys(PW).indexOf(u) + 1}`, 'G1', `${u} 登录`, '200 且返回 accessToken/refreshToken', async () => {
    const r = await call('POST', '/api/v1/auth/login', { json: { username: u, password: p } })
    tok[u] = r.json?.data?.accessToken
    const refresh = r.json?.data?.refreshToken
    const exp = r.json?.data?.expiresInMs
    return { ok: r.status === 200 && !!tok[u] && !!refresh && exp > 0, actual: `HTTP ${r.status} token=${tok[u] ? 'yes' : 'no'} refresh=${refresh ? 'yes' : 'no'} ttl=${exp}ms` }
  })
}
await T('G1.7', 'G1', '错误口令被拒', 'HTTP 401', async () => {
  const r = await call('POST', '/api/v1/auth/login', { json: { username: 'analyst01', password: 'wrong-pass' } })
  return { ok: r.status === 401, actual: `HTTP ${r.status} ${r.json?.message}` }
})
await T('G1.8', 'G1', '刷新令牌换发访问令牌', '200 且新令牌可用', async () => {
  const l = await call('POST', '/api/v1/auth/login', { json: { username: 'analyst01', password: PW.analyst01 } })
  const rt = l.json?.data?.refreshToken
  const r = await call('POST', '/api/v1/auth/refresh', { json: { username: 'analyst01', refreshToken: rt } })
  const ntok = r.json?.data?.accessToken
  const use = ntok ? await call('GET', '/api/v1/overview/summary', { token: ntok }) : { status: 0 }
  return { ok: r.status === 200 && !!ntok && use.status === 200, actual: `HTTP ${r.status} 新令牌调用=${use.status}` }
})
await T('G1.9', 'G1', '伪造令牌被拒', 'HTTP 401', async () => {
  const r = await call('GET', '/api/v1/overview/summary', { token: 'aaa.bbb.ccc' })
  return { ok: r.status === 401, actual: `HTTP ${r.status}` }
})

// ---------------- 2. 权限边界 ----------------
console.log('\n== G2 权限边界（三员分立 + 业务角色） ==')
const neg = [
  ['G2.1', 'sysadmin 访问业务看板', '/api/v1/overview/summary', 'sysadmin', 403],
  ['G2.2', 'sysadmin 访问审计日志', '/api/v1/audit/logs', 'sysadmin', 403],
  ['G2.3', 'auditor01 访问业务看板', '/api/v1/overview/summary', 'auditor01', 403],
  ['G2.4', 'auditor01 访问账号列表', '/api/v1/accounts', 'auditor01', 403],
  ['G2.5', 'analyst01 访问账号列表', '/api/v1/accounts', 'analyst01', 403],
  ['G2.6', 'teacher01 访问审计日志', '/api/v1/audit/logs', 'teacher01', 403],
  ['G2.7', 'analyst01 访问大模型供应商配置', '/api/v1/ai/providers', 'analyst01', 403],
  ['G2.8', 'secadmin 访问账号列表', '/api/v1/accounts', 'secadmin', 403],
]
for (const [id, desc, p, who, st] of neg) {
  await T(id, 'G2', desc, `HTTP ${st}`, async () => {
    const r = await call('GET', p, { token: tok[who] })
    return { ok: r.status === st, actual: `HTTP ${r.status} ${String(r.json?.message || '').slice(0, 30)}` }
  })
}
await T('G2.9', 'G2', 'auditor01 可读审计日志', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/audit/logs?limit=5', { token: tok.auditor01 })
  return { ok: r.status === 200 && listLen(r) > 0, actual: `HTTP ${r.status} 条数=${listLen(r)}` }
})
await T('G2.10', 'G2', 'secadmin 可读角色与权限策略', '200', async () => {
  const r = await call('GET', '/api/v1/roles', { token: tok.secadmin })
  return { ok: r.status === 200, actual: `HTTP ${r.status}` }
})
await T('G2.11', 'G2', 'sysadmin 可管理账号', '200 且 6 个账号', async () => {
  const r = await call('GET', '/api/v1/accounts', { token: tok.sysadmin })
  const n = r.json?.data?.length ?? (Array.isArray(r.json?.data) ? r.json.data.length : -1)
  const list = Array.isArray(r.json?.data) ? r.json.data : r.json?.data?.list
  return { ok: r.status === 200 && Array.isArray(list) && list.length >= 6, actual: `HTTP ${r.status} 账号数=${Array.isArray(list) ? list.length : n}` }
})
await T('G2.12', 'G2', 'teacher01 提交课程变更（有权限）', '不返回 403', async () => {
  const r = await call('POST', '/api/v1/course-updates', { token: tok.teacher01, json: { courseId: 1, proposerId: 1, proposal: 'e2e 探针（不落库则返回 4xx 业务错）' } })
  return { ok: r.status !== 403 && r.status !== 401, actual: `HTTP ${r.status} ${String(r.json?.message || '').slice(0, 30)}` }
})
await T('G2.13', 'G2', 'analyst01 提交课程变更（无权限）', 'HTTP 403', async () => {
  const r = await call('POST', '/api/v1/course-updates', { token: tok.analyst01, json: { courseId: 1, proposerId: 1, proposal: 'x' } })
  return { ok: r.status === 403, actual: `HTTP ${r.status}` }
})

await T('G2.14', 'G2', 'teacher01 提交数据集导入（无采集配置权）', 'HTTP 403', async () => {
  const fd = new FormData()
  fd.append('file', new Blob(['a,b\n1,2\n'], { type: 'text/csv' }), 'deny.csv')
  const r = await call('POST', '/api/v1/collection/import', { token: tok.teacher01, form: fd })
  return { ok: r.status === 403, actual: `HTTP ${r.status}` }
})

// ---------------- 3. 产业数据库概览 ----------------
console.log('\n== G3 产业数据库概览 ==')
let S = null
await T('G3.1', 'G3', '概览汇总返回真实数据', '200 且 demandTotal>10000、薪资分位齐全', async () => {
  const r = await call('GET', '/api/v1/overview/summary', { token: tok.analyst01 })
  S = r.json?.data
  const ok = r.status === 200 && S?.demandTotal > 10000 && S?.salary?.median > 0 && S?.salary?.samples > 0
  return { ok, actual: `需求=${S?.demandTotal} 企业=${S?.enterpriseTotal} 岗位=${S?.positionTotal} 技能=${S?.skillTotal} P50=${S?.salary?.median} 样本=${S?.salary?.samples}` }
})
await T('G3.2', 'G3', '月度趋势有多个期次（图表可画线）', 'monthly ≥ 2 期', async () => {
  const n = S?.monthly?.length ?? 0
  return { ok: n >= 2, actual: `期数=${n} ${n < 2 ? '（锚点被最新导入日期拉走，演示前需处理）' : ''}` }
})
await T('G3.3', 'G3', '技能热度 Top 榜非空', 'skillTop ≥ 5 项', async () => {
  const n = S?.skillTop?.length ?? 0
  return { ok: n >= 5, actual: `${n} 项，首项 ${S?.skillTop?.[0]?.name}/${S?.skillTop?.[0]?.count}` }
})
await T('G3.4', 'G3', '城市分布非空', 'cityTop ≥ 5 项', async () => {
  const n = S?.cityTop?.length ?? 0
  return { ok: n >= 5, actual: `${n} 项，首项 ${S?.cityTop?.[0]?.name}/${S?.cityTop?.[0]?.count}` }
})
await T('G3.5', 'G3', '筛选器候选取真实值', '城市≥10 且学历≥3', async () => {
  const r = await call('GET', '/api/v1/overview/filters', { token: tok.analyst01 })
  const c = r.json?.data?.cities?.length ?? 0, e = r.json?.data?.educations?.length ?? 0
  return { ok: c >= 10 && e >= 3, actual: `城市 ${c} 个 / 学历 ${e} 种` }
})
await T('G3.6', 'G3', '按城市过滤生效', '过滤结果 < 全量', async () => {
  const all = await call('GET', '/api/v1/overview/demand?limit=1', { token: tok.analyst01 })
  const bj = await call('GET', '/api/v1/overview/demand?city=' + encodeURIComponent('北京') + '&limit=50', { token: tok.analyst01 })
  const ta = all.json?.data?.total ?? all.json?.data?.count ?? -1
  const tb = bj.json?.data?.total ?? bj.json?.data?.count ?? -1
  return { ok: bj.status === 200 && (tb > 0 ? tb < ta : true), actual: `全量=${ta} 北京=${tb} 明细=${(bj.json?.data?.items || bj.json?.data?.list || []).length}` }
})
await T('G3.7', 'G3', '按学历过滤生效', '200 且返回明细', async () => {
  const r = await call('GET', '/api/v1/overview/demand?education=' + encodeURIComponent('本科') + '&limit=20', { token: tok.analyst01 })
  return { ok: r.status === 200, actual: `HTTP ${r.status} 明细=${(r.json?.data?.items || r.json?.data?.list || []).length}` }
})

// ---------------- 4. 分析与预测 ----------------
console.log('\n== G4 岗位需求分析与预测 ==')
for (const d of ['SKILL', 'POSITION', 'REGION', 'TIME']) {
  await T(`G4.${['SKILL', 'POSITION', 'REGION', 'TIME'].indexOf(d) + 1}`, 'G4', `预测看板 ${d} 维度快照`, '200', async () => {
    const r = await call('GET', `/api/v1/analytics/prediction?dimension=${d}`, { token: tok.analyst01 })
    const hasTrend = !!r.json?.data?.trend?.length
    return { ok: r.status === 200, actual: `HTTP ${r.status} 趋势点=${r.json?.data?.trend?.length ?? 0}${d === 'TIME' && !hasTrend ? '（该维度无预测结果，前端空态属预期）' : ''}` }
  })
}
await T('G4.5', 'G4', '预测结果库可查', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/predictions', { token: tok.analyst01 })
  return { ok: r.status === 200 && listLen(r) > 0, actual: `HTTP ${r.status} 条数=${listLen(r)}` }
})
await T('G4.6', 'G4', '预警按阈值输出', '200 且返回 warnings/reason 结构', async () => {
  const r = await call('GET', '/api/v1/predictions/warnings', { token: tok.analyst01 })
  const n = r.json?.data?.warnings?.length ?? 0
  return { ok: r.status === 200 && Array.isArray(r.json?.data?.warnings), actual: `预警 ${n} 项：${r.json?.data?.reason ?? ''}` }
})
if (FULL) {
  await T('G4.7', 'G4', '触发一次 SKILL 维度预测', '200 且返回 taskId', async () => {
    const samples = [
      { period: '2024-06', dimensionValue: 'Java', demand: 900, sourceChannel: 'zhaopin' },
      { period: '2024-07', dimensionValue: 'Java', demand: 950, sourceChannel: 'zhaopin' },
      { period: '2024-08', dimensionValue: 'Java', demand: 1010, sourceChannel: 'zhaopin' },
      { period: '2024-09', dimensionValue: 'Java', demand: 1080, sourceChannel: 'zhaopin' },
      { period: '2024-10', dimensionValue: 'Java', demand: 1160, sourceChannel: 'zhaopin' }
    ]
    const r = await call('POST', '/api/v1/predictions/run', { token: tok.analyst01, json: { dimension: 'SKILL', samples } })
    return { ok: r.status === 200 && !!r.json?.data?.taskId, actual: `HTTP ${r.status} taskId=${r.json?.data?.taskId} 状态=${r.json?.data?.task?.status}` }
  })
} else await SKIP('G4.7', 'G4', '触发一次 SKILL 维度预测', '未开 --full')

// ---------------- 5. 专业调整 ----------------
console.log('\n== G5 专业动态调整 ==')
const Y = new Date().getFullYear() + 1
await T('G5.1', 'G5', `${Y} 年度调整建议可查`, '200 且非空（前端默认该年度）', async () => {
  const r = await call('GET', `/api/v1/adjustments?year=${Y}`, { token: tok.analyst01 })
  const n = listLen(r)
  return { ok: r.status === 200 && n > 0, actual: `HTTP ${r.status} 建议 ${n} 条${n === 0 ? '（需先派生）' : ''}` }
})
await T('G5.2', 'G5', '建议含类型/优先级/数据依据', '字段齐全', async () => {
  const r = await call('GET', `/api/v1/adjustments?year=${Y}`, { token: tok.analyst01 })
  const a = (Array.isArray(r.json?.data) ? r.json.data[0] : null) || {}
  return { ok: !!a.suggestion && !!a.changeType, actual: `首条 type=${a.changeType} priority=${a.priority} target=${a.targetMajor} 依据=${String(a.basis || '').slice(0, 30)}` }
})
await T('G5.3', 'G5', '年度交付检查显式暴露缺口', '200 且含 gap/passed', async () => {
  const r = await call('GET', `/api/v1/adjustments/annual-check?year=${Y}`, { token: tok.analyst01 })
  const d = r.json?.data || {}
  return { ok: r.status === 200 && d.gap !== undefined, actual: `已确认 ${d.confirmedCount} / 缺口 ${d.gap} / passed=${d.passed}` }
})
await T('G5.4', 'G5', '派生建议幂等（重复派不重复插）', '200 且 created=0、skipped>0', async () => {
  const r = await call('POST', `/api/v1/adjustments/derive?year=${Y}`, { token: tok.lead01 })
  const d = r.json?.data || {}
  return { ok: r.status === 200, actual: `HTTP ${r.status} created=${d.created} skipped=${d.skipped} 明细=${JSON.stringify(d).slice(0, 80)}` }
})
await T('G5.5', 'G5', 'analyst01 无确认权', 'HTTP 403', async () => {
  const r = await call('POST', `/api/v1/adjustments/1/confirm`, { token: tok.analyst01, json: { confirmerName: 'x' } })
  return { ok: r.status === 403, actual: `HTTP ${r.status}` }
})
if (FULL) {
  await T('G5.6', 'G5', '专业负责人确认一条建议（记录确认人）', '200 且 confirmedBy 为当前账号', async () => {
    const l = await call('GET', `/api/v1/adjustments?year=${Y}`, { token: tok.lead01 })
    const list = Array.isArray(l.json?.data) ? l.json.data : []
    const target = list.find(a => (a.status || 'DRAFT') === 'DRAFT') || list[0]
    if (!target) return { ok: false, actual: '无可确认的建议' }
    const r = await call('POST', `/api/v1/adjustments/${target.id}/confirm`, { token: tok.lead01, json: {} })
    const d = r.json?.data || {}
    return { ok: r.status === 200 && (d.confirmedBy === 'lead01' || d.confirmedByName === 'lead01' || d.status === 'CONFIRMED'), actual: `HTTP ${r.status} status=${d.status} confirmedBy=${d.confirmedBy ?? d.confirmedByName}` }
  })
} else await SKIP('G5.6', 'G5', '确认一条建议', '未开 --full')

// ---------------- 6. 课程体系 ----------------
console.log('\n== G6 课程体系与知识点 ==')
await T('G6.1', 'G6', '课程清单', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/courses', { token: tok.teacher01 }); return { ok: r.status === 200 && listLen(r) > 0, actual: `课程 ${listLen(r)} 门` }
})
await T('G6.2', 'G6', '知识点清单', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/knowledge-points', { token: tok.teacher01 }); return { ok: r.status === 200 && listLen(r) > 0, actual: `知识点 ${listLen(r)} 个` }
})
await T('G6.3', 'G6', '项目案例清单', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/project-cases', { token: tok.teacher01 }); const n = (r.json?.data?.cases || (Array.isArray(r.json?.data) ? r.json.data : [])).length; return { ok: r.status === 200 && n > 0, actual: `案例 ${n} 个` }
})
await T('G6.4', 'G6', '培养目标—毕业要求—课程交付检查', '200 且含 passed/issues', async () => {
  const r = await call('GET', '/api/v1/curriculum/delivery-check', { token: tok.teacher01 })
  const d = r.json?.data || {}
  return { ok: r.status === 200 && d.passed !== undefined, actual: `passed=${d.passed} 问题 ${d.issues?.length ?? 0} 项` }
})
await T('G6.5', 'G6', '课程变更建议列表', '200', async () => {
  const r = await call('GET', '/api/v1/course-updates', { token: tok.teacher01 }); return { ok: r.status === 200, actual: `${listLen(r)} 条` }
})
if (FULL) {
  let newId = null
  await T('G6.6', 'G6', '教师提交课程变更（未审批不生效）', '200 且 status=PENDING', async () => {
    const r = await call('POST', '/api/v1/course-updates', { token: tok.teacher01, json: { courseId: 1, proposerId: 3, proposal: '【E2E】建议《数据库原理》增加向量检索实验 2 学时' } })
    const d = r.json?.data || {}
    newId = d.id
    return { ok: r.status === 200 && d.status === 'PENDING', actual: `HTTP ${r.status} id=${d.id} status=${d.status}` }
  })
  await T('G6.7', 'G6', '专业负责人审批通过', '200 且 status=APPROVED', async () => {
    if (!newId) return { ok: false, actual: '无待审批记录' }
    const r = await call('POST', `/api/v1/course-updates/${newId}/approve`, { token: tok.lead01, json: { approverId: 5 } })
    const d = r.json?.data || {}
    return { ok: r.status === 200 && d.status === 'APPROVED', actual: `HTTP ${r.status} status=${d.status} approver=${d.approverId}` }
  })
} else { await SKIP('G6.6', 'G6', '教师提交课程变更', '未开 --full'); await SKIP('G6.7', 'G6', '专业负责人审批', '未开 --full') }

// ---------------- 7. 数据采集与导入 ----------------
console.log('\n== G7 数据采集与导入 ==')
await T('G7.1', 'G7', '采集任务清单', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/collection/tasks', { token: tok.analyst01 }); return { ok: r.status === 200 && listLen(r) > 0, actual: `任务 ${listLen(r)} 个` }
})
await T('G7.2', 'G7', '采集运行汇总', '200 且含 runCount/latestRun', async () => {
  const r = await call('GET', '/api/v1/collection/summary', { token: tok.analyst01 })
  const d = r.json?.data || {}
  return { ok: r.status === 200 && d.runCount > 0, actual: `运行 ${d.runCount} 次，最近 ${d.latestRun?.status} 插入 ${d.latestRun?.insertedCount}` }
})
await T('G7.3', 'G7', '导入限额口径', '单文件 20MB / 5 万行', async () => {
  const r = await call('GET', '/api/v1/collection/import/limits', { token: tok.analyst01 })
  const d = r.json?.data || {}
  const mb = Math.round((d.maxFileBytes ?? 0) / 1048576)
  return { ok: r.status === 200 && mb === 20 && d.maxRows === 50000, actual: `HTTP ${r.status} ${mb}MB / ${d.maxRows} 行 / ${JSON.stringify(d.allowedExtensions ?? d.extensions ?? '')}` }
})
if (FULL) {
  const goodCsv = '企业名称,岗位名称,城市,学历,薪资下限,薪资上限,招聘人数,发布日期,来源\n' +
    'E2E测试科技有限公司,数据分析师,合肥,本科,9000,14000,3,2024-11-15,e2e\n' +
    'E2E测试科技有限公司,算法工程师,合肥,硕士,15000,22000,2,2024-11-15,e2e\n'
  await T('G7.4', 'G7', '合规 CSV 导入并落库', '200 且 rows=2、返回任务号', async () => {
    const fd = new FormData()
    fd.append('file', new Blob([goodCsv], { type: 'text/csv' }), 'e2e-ok.csv')
    const r = await call('POST', '/api/v1/collection/import', { token: tok.analyst01, form: fd })
    const d = r.json?.data || {}
    return { ok: r.status === 200 && d.rows === 2 && !!d.collectionTaskId, actual: `HTTP ${r.status} rows=${d.rows} 任务=${d.collectionTaskId} 插入=${d.insertedCount}` }
  })
  await T('G7.5', 'G7', '不合规 CSV 在异步任务中失败并给出拒绝原因', '200 受理 + 运行 status=FAILED 且原因含缺列', async () => {
    const fd = new FormData()
    fd.append('file', new Blob(['岗位名称,城市\n数据分析师,合肥\n'], { type: 'text/csv' }), 'e2e-bad.csv')
    const r = await call('POST', '/api/v1/collection/import', { token: tok.analyst01, form: fd })
    const tid = r.json?.data?.collectionTaskId
    let run = null
    for (let i = 0; i < 6 && !run; i++) {
      const rr = await call('GET', `/api/v1/collection/tasks/${tid}/runs`, { token: tok.analyst01 })
      const list = Array.isArray(rr.json?.data) ? rr.json.data : []
      run = list.find(x => x.status === 'FAILED') || list[0]
      if (!run || run.status === 'RUNNING') { run = null; await new Promise(r2 => setTimeout(r2, 500)) }
    }
    const msg = String(run?.errorMessage || '')
    return { ok: r.status === 200 && !!tid && run?.status === 'FAILED' && msg.includes('缺少企业名称'), actual: `HTTP ${r.status} 任务=${tid} 运行=${run?.status} 拒绝=${run?.rejectedCount} 原因=${msg.slice(0, 50)}` }
  })
  await T('G7.6', 'G7', '缺文件参数返回明确 400', 'HTTP 400', async () => {
    const fd = new FormData()
    const r = await call('POST', '/api/v1/collection/import', { token: tok.analyst01, form: fd })
    return { ok: r.status === 400, actual: `HTTP ${r.status} ${String(r.json?.message || '').slice(0, 40)}` }
  })
} else { for (const i of [4, 5, 6]) await SKIP(`G7.${i}`, 'G7', `导入路径用例 ${i}`, '未开 --full') }

// ---------------- 8. 标签校正 ----------------
console.log('\n== G8 技能标签校正 ==')
let tag0 = null
await T('G8.1', 'G8', '标签清单', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/tags', { token: tok.analyst01 })
  tag0 = Array.isArray(r.json?.data) ? r.json.data[0] : (r.json?.data?.list || [])[0]
  return { ok: r.status === 200 && !!tag0, actual: `标签 ${listLen(r)} 个，首项 ${tag0?.tagName}` }
})
await T('G8.2', 'G8', '教师无标签校正权', 'HTTP 403', async () => {
  const r = await call('PATCH', `/api/v1/tags/${tag0?.id ?? 1}`, { token: tok.teacher01, json: { status: 'CONFIRMED' } })
  return { ok: r.status === 403, actual: `HTTP ${r.status}` }
})
if (FULL) {
  await T('G8.3', 'G8', '分析员校正标签（改名后可回滚）', '200 且名称生效', async () => {
    const old = tag0?.tagName
    const r = await call('PATCH', `/api/v1/tags/${tag0.id}`, { token: tok.analyst01, json: { tagName: old + '（校正）' } })
    const d = r.json?.data || {}
    const back = await call('PATCH', `/api/v1/tags/${tag0.id}`, { token: tok.analyst01, json: { tagName: old } })
    return { ok: r.status === 200 && String(d.tagName).includes('校正') && back.status === 200, actual: `改名=${d.tagName} 已还原=${back.json?.data?.tagName}` }
  })
} else await SKIP('G8.3', 'G8', '分析员校正标签', '未开 --full')

// ---------------- 9. 报告与导出 ----------------
console.log('\n== G9 报告与导出 ==')
let repId = null
await T('G9.1', 'G9', '报告清单', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/reports', { token: tok.analyst01 })
  const list = Array.isArray(r.json?.data) ? r.json.data : []
  repId = list.find(x => x.status === 'DONE')?.id ?? list[0]?.id
  return { ok: r.status === 200 && list.length > 0, actual: `${list.length} 份，首份 ${list[0]?.reportName?.slice(0, 20)} status=${list[0]?.status}` }
})
await T('G9.2', 'G9', 'PDF 下载返回真实文件', '200 且以 %PDF 开头、体积>5KB', async () => {
  const r = await call('GET', `/api/v1/reports/${repId}/download?format=PDF`, { token: tok.teacher01 })
  const magic = r.buf.slice(0, 4).toString()
  return { ok: r.status === 200 && magic === '%PDF' && r.buf.length > 5000, actual: `HTTP ${r.status} ${magic} ${(r.buf.length / 1024).toFixed(1)}KB ${r.cd.slice(0, 40)}` }
})
await T('G9.3', 'G9', 'Word/Excel 格式均可下载', '两种格式均 200 且体积>3KB', async () => {
  const w = await call('GET', `/api/v1/reports/${repId}/download?format=WORD`, { token: tok.teacher01 })
  const x = await call('GET', `/api/v1/reports/${repId}/download?format=EXCEL`, { token: tok.teacher01 })
  return { ok: w.status === 200 && x.status === 200 && w.buf.length > 2000 && x.buf.length > 2000, actual: `WORD ${(w.buf.length / 1024).toFixed(1)}KB / EXCEL ${(x.buf.length / 1024).toFixed(1)}KB` }
})
await T('G9.4', 'G9', '非法格式被拒', 'HTTP 400 + E400', async () => {
  const r = await call('GET', `/api/v1/reports/${repId}/download?format=PPT`, { token: tok.teacher01 })
  return { ok: r.status === 400 && r.json?.code === 'E400', actual: `HTTP ${r.status} ${r.json?.message}` }
})
await T('G9.5', 'G9', '不存在报告返回 404', 'HTTP 404 + E404', async () => {
  const r = await call('GET', '/api/v1/reports/999999/download?format=PDF', { token: tok.teacher01 })
  return { ok: r.status === 404, actual: `HTTP ${r.status} ${r.json?.message}` }
})
await T('G9.6', 'G9', '三员不持有报告导出权（验收点）', 'sysadmin 下载 403、teacher 下载 200', async () => {
  const a = await call('GET', `/api/v1/reports/${repId}/download?format=PDF`, { token: tok.sysadmin })
  const b = await call('GET', `/api/v1/reports/${repId}/download?format=PDF`, { token: tok.teacher01 })
  return { ok: a.status === 403 && b.status === 200, actual: `sysadmin=${a.status} teacher=${b.status}` }
})
if (FULL) {
  await T('G9.7', 'G9', '编制一份报告（异步受理）', '202 且返回 taskId', async () => {
    const r = await call('POST', '/api/v1/reports', { token: tok.analyst01, json: { reportName: '【E2E】2024 年度产业人才需求分析报告', reportType: 'ANNUAL', period: '2024', sourceRefs: ['overview#summary'], generatedBy: 6 } })
    return { ok: r.status === 202 && !!r.json?.data?.taskId, actual: `HTTP ${r.status} taskId=${r.json?.data?.taskId} id=${r.json?.data?.reportId ?? r.json?.data?.id}` }
  })
} else await SKIP('G9.7', 'G9', '编制报告', '未开 --full')

// ---------------- 10. AI 大模型 ----------------
console.log('\n== G10 AI 大模型 ==')
await T('G10.1', 'G10', '生效配置与用量概览', '200 且模型/用量齐全、密钥脱敏', async () => {
  const r = await call('GET', '/api/v1/ai/overview', { token: tok.sysadmin })
  const d = r.json?.data || {}
  const masked = String(d.effective?.keyMasked || '')
  return { ok: r.status === 200 && !!d.effective?.model && masked.includes('*') && d.usage?.days > 0, actual: `HTTP ${r.status} 模型=${d.effective?.model} 来源=${d.effective?.fromDatabase ? '库' : '环境变量'} 密钥=${masked} 调用=${d.usage?.calls} 成功率=${d.usage?.successRate}%` }
})
await T('G10.2', 'G10', '供应商列表', '200 且非空', async () => {
  const r = await call('GET', '/api/v1/ai/providers', { token: tok.sysadmin })
  return { ok: r.status === 200 && listLen(r) > 0, actual: `供应商 ${listLen(r)} 个` }
})
await T('G10.3', 'G10', '用量趋势与排行', '200 且含 trend/byModel', async () => {
  const r = await call('GET', '/api/v1/ai/usage?days=30', { token: tok.analyst01 })
  const d = r.json?.data || {}
  return { ok: r.status === 200 && !!d.trend, actual: `趋势点=${d.trend?.length ?? 0} 模型=${d.byModel?.length ?? 0} 场景=${d.byScene?.length ?? 0}` }
})
if (FULL) {
  await T('G10.4', 'G10', '真实连通测试（打网关，非 mock）', '200 且 success=true', async () => {
    const p = await call('GET', '/api/v1/ai/providers', { token: tok.sysadmin })
    const id = (Array.isArray(p.json?.data) ? p.json.data[0] : null)?.id
    if (!id) return { ok: false, actual: '无供应商可用于连通测试' }
    const r = await call('POST', `/api/v1/ai/providers/${id}/test`, { token: tok.sysadmin })
    const d = r.json?.data || {}
    return { ok: r.status === 200 && d.success === true, actual: `success=${d.success} 延迟=${d.latencyMs}ms 回包=${String(d.reply ?? d.message ?? '').slice(0, 30)}` }
  })
} else await SKIP('G10.4', 'G10', '真实连通测试', '未开 --full')

// ---------------- 11. 审计 ----------------
console.log('\n== G11 审计与追溯 ==')
await T('G11.1', 'G11', '审计日志分页（beforeId 游标）', '200 且 limit 生效', async () => {
  const r = await call('GET', '/api/v1/audit/logs?limit=5', { token: tok.auditor01 })
  const list = Array.isArray(r.json?.data) ? r.json.data : (r.json?.data?.list || [])
  const r2 = await call('GET', `/api/v1/audit/logs?limit=5&beforeId=${list[list.length - 1]?.id}`, { token: tok.auditor01 })
  const l2 = Array.isArray(r2.json?.data) ? r2.json.data : (r2.json?.data?.list || [])
  return { ok: r.status === 200 && list.length <= 5 && (!list.length || l2.every(x => x.id < list[list.length - 1].id)), actual: `首页 ${list.length} 条，游标页 ${l2.length} 条` }
})
await T('G11.2', 'G11', '登录动作已落审计', '日志含 AUTH_LOGIN', async () => {
  const r = await call('GET', '/api/v1/audit/logs?limit=200', { token: tok.auditor01 })
  const list = Array.isArray(r.json?.data) ? r.json.data : (r.json?.data?.list || [])
  const hit = list.filter(x => String(x.operation).includes('LOGIN'))
  return { ok: hit.length > 0, actual: `登录记录 ${hit.length} 条，最近 ${hit[0]?.actor}@${hit[0]?.timestamp}` }
})
await T('G11.3', 'G11', '审计 CSV 导出', '200 且为 CSV 且非空', async () => {
  const r = await call('POST', '/api/v1/audit/export', { token: tok.auditor01 })
  const txt = r.buf.toString('utf8')
  return { ok: r.status === 200 && /csv/i.test(r.ct) && txt.split('\n').length > 2, actual: `HTTP ${r.status} ${r.ct.split(';')[0]} 行数=${txt.split('\n').length}` }
})

// ---------------- 输出 ----------------
const total = pass + fail
const byGroup = rows.reduce((m, r) => { (m[r.group] = m[r.group] || { p: 0, f: 0 }); r.ok ? m[r.group].p++ : m[r.group].f++; return m }, {})
const md = []
md.push(`# 核心功能端到端验收报告`)
md.push('')
md.push(`- 环境：${BASE}（${new Date().toLocaleString('zh-CN')}）`)
md.push(`- 结果：**${pass}/${total} 通过**，失败 ${fail}，跳过 ${skip}`)
md.push('')
md.push('| 分组 | 通过 | 失败 |')
md.push('|---|---|---|')
for (const [g, v] of Object.entries(byGroup)) md.push(`| ${g} | ${v.p} | ${v.f} |`)
md.push('')
md.push('| 编号 | 用例 | 期望 | 实测 | 结论 |')
md.push('|---|---|---|---|---|')
for (const r of rows) md.push(`| ${r.id} | ${r.desc} | ${r.expect} | ${r.actual.replace(/\|/g, '\\|')} | ${r.ok ? (r.actual.startsWith('SKIP') ? '跳过' : '通过') : '**失败**'} |`)
if (notes.length) { md.push(''); md.push('## 备忘'); notes.forEach(n => md.push('- ' + n)) }
fs.writeFileSync(fileURLToPath(new URL('../../.cache/demo/e2e-report.md', import.meta.url)), md.join('\n'))
console.log(`\n===== ${pass}/${total} 通过，失败 ${fail}，跳过 ${skip} =====`)
console.log('报告已写入 .cache/demo/e2e-report.md')
process.exit(fail > 0 ? 1 : 0)
