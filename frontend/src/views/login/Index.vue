<script setup lang="ts">
// M6 / T-053/054：登录页。令牌仅存内存（ADR-04），不落 localStorage、不进 URL。
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { login } from '@/api/auth'
import { errorText } from '@/api/client'
import AppIcon from '@/components/AppIcon.vue'

const router = useRouter()
const username = ref('')
const password = ref('')
const loading = ref(false)
const errorMsg = ref('')

/** 品牌区的三组数字是系统能力事实（不是编造的业务统计），避免登录前展示未授权数据。 */
const facts = [
  { value: '3 类', label: '数据接入适配器' },
  { value: '6 类', label: '角色与数据范围' },
  { value: '3 种', label: '报告导出格式' }
]

async function onSubmit(): Promise<void> {
  errorMsg.value = ''
  if (!username.value || !password.value) {
    ElMessage.warning('请输入账号与口令')
    return
  }
  loading.value = true
  try {
    await login({ username: username.value, password: password.value })
    ElMessage.success('登录成功')
    const redirect = router.currentRoute.value.query.redirect
    await router.push(typeof redirect === 'string' && redirect.startsWith('/') ? redirect : '/dashboard')
  } catch (e: unknown) {
    const code = (e as { message?: string })?.message?.match(/E\d+/)?.[0] ?? 'E401'
    errorMsg.value = errorText(code, '登录失败，请核对账号与口令')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login">
    <section class="brand-panel">
      <header class="brand-head">
        <div class="brand-mark">IT</div>
        <div>
          <div class="brand-name">产业人才智脑</div>
          <div class="brand-en">INDUSTRY TALENT INTELLIGENCE</div>
        </div>
      </header>

      <div class="brand-body">
        <span class="eyebrow"><i />洞察长三角产业脉动 · 赋能精准引才育才</span>
        <h1>产业数据库与<br />人才需求预测系统</h1>
        <p class="brand-desc">
          汇聚区域公开招聘数据集，覆盖岗位、技能、薪资与学历结构，
          以确定性统计与预测模型支撑专业建设、课程调整与人才供需研判。
        </p>

        <div class="facts">
          <div v-for="f in facts" :key="f.label" class="fact">
            <div class="fact-value">{{ f.value }}</div>
            <div class="fact-label">{{ f.label }}</div>
          </div>
        </div>
      </div>

      <footer class="brand-foot">© 2026 产业人才智脑 · 数据来源为合法公开数据集</footer>
    </section>

    <section class="form-panel">
      <div class="form-inner">
        <h2>欢迎登录</h2>
        <p class="form-sub">产业数据库与人才需求预测系统 · 请使用分配的账号登录</p>

        <el-alert v-if="errorMsg" :title="errorMsg" type="error" show-icon :closable="false" class="form-alert" />

        <label class="field-label">账号</label>
        <el-input v-model="username" size="large" placeholder="请输入账号" autocomplete="username" @keyup.enter="onSubmit">
          <template #prefix><AppIcon name="users" :size="15" /></template>
        </el-input>

        <label class="field-label">密码</label>
        <el-input v-model="password" size="large" type="password" placeholder="请输入密码" show-password
                  autocomplete="current-password" @keyup.enter="onSubmit">
          <template #prefix><AppIcon name="shield" :size="15" /></template>
        </el-input>

        <div class="form-row">
          <span class="hint">访问令牌仅保存在本次会话内，刷新页面需重新登录</span>
        </div>

        <el-button type="primary" size="large" class="submit" :loading="loading" @click="onSubmit">
          登 录
        </el-button>

        <div class="form-foot">
          账号由系统管理员分配；如遇登录问题，请联系系统管理员重置口令。<br />
          系统按三员分立授权，登录后仅可见与角色匹配的模块。
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login { height: 100vh; display: flex; background: #fff; overflow: hidden; }

/* ---------- 左侧品牌区 ---------- */
.brand-panel {
  width: 46%; min-width: 480px; flex-shrink: 0;
  background: radial-gradient(120% 80% at 15% 0%, #17427f 0%, #0e2b53 45%, #0a1d38 100%);
  color: #fff; display: flex; flex-direction: column; justify-content: space-between;
  padding: 34px 48px 28px; position: relative; overflow: hidden;
}
.brand-panel::after {
  content: ''; position: absolute; right: -120px; bottom: -140px; width: 420px; height: 420px;
  border-radius: 50%; background: radial-gradient(circle, rgba(59, 130, 246, 0.22), transparent 62%);
}
.brand-head { display: flex; align-items: center; gap: 10px; }
.brand-mark {
  width: 30px; height: 30px; border-radius: 8px;
  background: linear-gradient(140deg, #4f8dfd, #1e40af);
  display: inline-flex; align-items: center; justify-content: center;
  font-size: 12px; font-weight: 700; letter-spacing: 0.5px;
}
.brand-name { font-size: 14.5px; font-weight: 600; letter-spacing: 0.4px; }
.brand-en { font-size: 8px; letter-spacing: 0.8px; color: #7fa3cf; margin-top: 2px; }

.brand-body { position: relative; z-index: 1; margin-top: 8vh; }
.eyebrow {
  display: inline-flex; align-items: center; gap: 7px; font-size: 11.5px; color: #a9c4e6;
  background: rgba(255, 255, 255, 0.07); border: 1px solid rgba(255, 255, 255, 0.1);
  padding: 5px 11px; border-radius: 20px;
}
.eyebrow i { width: 6px; height: 6px; border-radius: 50%; background: #4ade80; }
.brand-body h1 {
  font-size: 34px; line-height: 1.28; font-weight: 600; letter-spacing: -0.5px;
  margin: 20px 0 16px;
}
.brand-desc { font-size: 13px; line-height: 1.85; color: #a9c0dd; max-width: 420px; margin: 0; }

.facts { display: flex; gap: 10px; margin-top: 30px; max-width: 430px; }
.fact {
  flex: 1; padding: 13px 14px; border-radius: 9px;
  background: rgba(255, 255, 255, 0.055); border: 1px solid rgba(255, 255, 255, 0.08);
}
.fact-value { font-size: 20px; font-weight: 600; letter-spacing: -0.4px; }
.fact-label { font-size: 10.5px; color: #93aecd; margin-top: 4px; }
.brand-foot { font-size: 10.5px; color: #6d8bb0; position: relative; z-index: 1; }

/* ---------- 右侧表单 ---------- */
.form-panel { flex: 1; display: flex; align-items: center; justify-content: center; padding: 40px; }
.form-inner { width: 100%; max-width: 358px; }
.form-inner h2 { font-size: 25px; font-weight: 600; letter-spacing: -0.4px; margin: 0 0 8px; color: var(--text); }
.form-sub { font-size: 12.5px; color: var(--text-3); margin: 0 0 26px; line-height: 1.6; }
.form-alert { margin-bottom: 16px; }

.field-label { display: block; font-size: 12.5px; color: var(--text-2); margin: 14px 0 7px; }
.form-inner :deep(.el-input__wrapper) { border-radius: 8px; padding: 2px 12px; }
.form-inner :deep(.el-input__inner) { font-size: 13.5px; }

.form-row { display: flex; align-items: center; justify-content: space-between; margin: 12px 0 18px; }
.hint { font-size: 11px; color: var(--text-3); line-height: 1.5; }

.submit { width: 100%; border-radius: 8px; letter-spacing: 3px; font-size: 14px; }

.form-foot {
  margin-top: 22px; font-size: 11px; color: var(--text-3); line-height: 1.9;
  padding-top: 16px; border-top: 1px dashed var(--border);
}

@media (max-width: 1080px) {
  .brand-panel { display: none; }
}
</style>
