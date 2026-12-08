<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus/es/components/message/index.mjs'
import { ElMessageBox } from 'element-plus/es/components/message-box/index.mjs'
import {
  queryAiOverview, createAiProvider, updateAiProvider, deleteAiProvider, setDefaultAiProvider,
  testAiProvider, type AiProviderView, type AiProviderPayload, type AiUsageSummary, type AiEffective,
  type AiTestResult
} from '@/api/ai'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import SectionCard from '@/components/SectionCard.vue'
import TrendChart from '@/components/TrendChart.vue'
import RankBars from '@/components/RankBars.vue'
import AppIcon from '@/components/AppIcon.vue'

/**
 * AI 大模型（M9）。
 * - 配置：多套供应商并存，一套为当前生效；密钥只回显掩码，留空表示不修改；
 * - 用量：全部来自网关响应里的 usage 字段（prompt/completion/total），不按字符估算；
 * - 权限：配置读写需要系统管理员的 AI_CONFIG，只读用量允许数据分析员查看。
 */
const days = ref(30)
const loading = ref(false)
const error = ref<string | null>(null)
const usage = ref<AiUsageSummary | null>(null)
const effective = ref<AiEffective | null>(null)
const providers = ref<AiProviderView[]>([])
const canConfig = ref(false)

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const testingId = ref<number | null>(null)
const testResult = ref<AiTestResult | null>(null)
const testVisible = ref(false)

const form = reactive<AiProviderPayload & { name: string; baseUrl: string; chatModel: string }>({
  name: '',
  baseUrl: '',
  apiKey: '',
  chatModel: '',
  embedModel: '',
  authHeader: 'Authorization',
  authPrefix: 'Bearer ',
  temperature: 0.3,
  maxTokens: 800,
  timeoutMs: 30000,
  maxRetries: 2,
  enabled: true,
  remark: ''
})

const isEditing = computed(() => editingId.value !== null)

const trendCategories = computed(() => (usage.value?.trend ?? []).map(p => p.date.slice(5)))
const trendSeries = computed(() => [
  { name: 'Tokens', data: (usage.value?.trend ?? []).map(p => p.tokens), type: 'bar' as const, color: '#1f5fd4' },
  { name: '调用次数', data: (usage.value?.trend ?? []).map(p => p.calls), type: 'line' as const, color: '#0f9d68', axis: 1 as const }
])

const modelRanks = computed(() =>
  (usage.value?.byModel ?? []).map(m => ({ name: m.name ?? '未知', count: m.tokens, share: undefined })))
const sceneRanks = computed(() =>
  (usage.value?.byScene ?? []).map(s => ({ name: sceneLabel(s.name), count: s.tokens })))

const tokenTotal = computed(() => usage.value?.totalTokens ?? 0)
const successRate = computed(() => usage.value?.successRate ?? null)
const avgLatency = computed(() => usage.value?.avgLatencyMs ?? 0)

function sceneLabel(scene: string | null): string {
  if (!scene) return '未标注'
  const map: Record<string, string> = {
    PREDICTION: '需求预测',
    TEST: '连通性测试',
    EMBED: '向量化',
    OTHER: '其他'
  }
  return map[scene] ?? scene
}

function fmt(v: number | null | undefined): string {
  if (v === null || v === undefined) return '—'
  return v.toLocaleString('zh-CN')
}

function fmtDuration(ms: number): string {
  if (!ms) return '—'
  return ms >= 1000 ? `${(ms / 1000).toFixed(1)}s` : `${ms}ms`
}

async function load(): Promise<void> {
  loading.value = true
  error.value = null
  try {
    const data = await queryAiOverview(days.value)
    effective.value = data.effective
    usage.value = data.usage
    providers.value = data.providers ?? []
    canConfig.value = data.canConfig
  } catch (e) {
    error.value = e instanceof Error ? e.message : 'AI 配置加载失败'
    usage.value = null
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  editingId.value = null
  Object.assign(form, {
    name: '', baseUrl: 'https://api.xiaomimimo.com/v1', apiKey: '', chatModel: 'mimo-v2.6-flash',
    embedModel: '', authHeader: 'api-key', authPrefix: '', temperature: 0.3, maxTokens: 800,
    timeoutMs: 30000, maxRetries: 2, enabled: true, remark: ''
  })
  dialogVisible.value = true
}

function openEdit(p: AiProviderView): void {
  editingId.value = p.id
  Object.assign(form, {
    name: p.name,
    baseUrl: p.baseUrl,
    apiKey: '',
    chatModel: p.chatModel,
    embedModel: p.embedModel ?? '',
    authHeader: p.authHeader,
    authPrefix: p.authPrefix,
    temperature: p.temperature,
    maxTokens: p.maxTokens,
    timeoutMs: p.timeoutMs,
    maxRetries: p.maxRetries,
    enabled: p.enabled,
    remark: p.remark ?? ''
  })
  dialogVisible.value = true
}

async function save(): Promise<void> {
  if (!form.name?.trim()) { ElMessage.warning('请填写配置名称'); return }
  if (!form.baseUrl?.trim()) { ElMessage.warning('请填写网关地址'); return }
  if (!form.chatModel?.trim()) { ElMessage.warning('请填写对话模型'); return }
  if (!isEditing.value && !form.apiKey?.trim()) { ElMessage.warning('新增配置必须填写密钥'); return }
  saving.value = true
  try {
    const payload: AiProviderPayload = { ...form }
    // 编辑时密钥留空 = 不修改（后端同样以空值跳过），避免把掩码写回库
    if (isEditing.value && !payload.apiKey) delete payload.apiKey
    if (isEditing.value) {
      await updateAiProvider(editingId.value as number, payload)
      ElMessage.success('配置已更新')
    } else {
      await createAiProvider(payload)
      ElMessage.success('配置已新增')
    }
    dialogVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
  } finally {
    saving.value = false
  }
}

async function makeDefault(p: AiProviderView): Promise<void> {
  try {
    await setDefaultAiProvider(p.id)
    ElMessage.success(`已切换到「${p.name}」`)
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '切换失败')
  }
}

async function remove(p: AiProviderView): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除配置「${p.name}」？删除后不可恢复，若它是当前生效配置，将自动回退到其他配置。`,
      '删除大模型配置', { type: 'warning', confirmButtonText: '删除' })
  } catch {
    return
  }
  try {
    await deleteAiProvider(p.id)
    ElMessage.success('已删除')
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '删除失败')
  }
}

async function test(p: AiProviderView): Promise<void> {
  testingId.value = p.id
  try {
    testResult.value = await testAiProvider(p.id)
    testVisible.value = true
    await load()
  } catch (e) {
    testResult.value = {
      provider: p.name, model: p.chatModel, success: false, latencyMs: 0,
      message: e instanceof Error ? e.message : '测试失败'
    }
    testVisible.value = true
  } finally {
    testingId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <PageHeader title="AI 大模型"
                subtitle="自定义大模型网关与参数，查看每次调用的 token 消耗；数值全部来自网关响应，不做估算">
      <template #actions>
        <el-select v-model="days" style="width: 120px" @change="load">
          <el-option :value="7" label="近 7 天" />
          <el-option :value="30" label="近 30 天" />
          <el-option :value="90" label="近 90 天" />
        </el-select>
        <el-button :loading="loading" @click="load">
          <AppIcon name="refresh" :size="14" style="margin-right: 4px" />刷新
        </el-button>
        <el-button v-if="canConfig" type="primary" @click="openCreate">
          <AppIcon name="plus" :size="14" style="margin-right: 4px" />新增配置
        </el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="alert" />
    <el-alert v-else-if="!canConfig" type="info" show-icon :closable="false" class="alert"
              title="当前账号为只读视图：可查看用量，修改配置需要系统管理员（AI_CONFIG 权限）" />

    <div class="kpi-grid">
      <StatCard label="当前生效模型" :value="effective?.model ?? null" icon="spark" tone="blue"
                :loading="loading"
                :note="effective ? `${effective.name} · ${effective.fromDatabase ? '页面配置' : '环境变量'}` : '未配置'" />
      <StatCard label="今日 Tokens" :value="usage?.todayTokens ?? null" unit="个" icon="analysis" tone="green"
                :loading="loading" :note="`今日调用 ${fmt(usage?.todayCalls)} 次`" />
      <StatCard label="区间 Tokens" :value="tokenTotal" unit="个" icon="database" tone="violet"
                :loading="loading" :note="`近 ${usage?.days ?? days} 天累计`" />
      <StatCard label="调用成功率" :value="successRate" unit="%" icon="check" tone="orange"
                :loading="loading"
                :note="`${fmt(usage?.successCalls)} / ${fmt(usage?.calls)} 次 · 平均 ${fmtDuration(avgLatency)}`" />
    </div>

    <div class="grid-2 row">
      <SectionCard title="当前生效配置" subtitle="解析顺序：页面配置的默认项 → 环境变量">
        <div v-if="effective" class="eff">
          <div class="eff-line"><span>配置名称</span><b>{{ effective.name }}</b></div>
          <div class="eff-line"><span>网关地址</span><b class="mono">{{ effective.baseUrl || '未配置' }}</b></div>
          <div class="eff-line"><span>对话模型</span><b>{{ effective.model || '未配置' }}</b></div>
          <div class="eff-line"><span>密钥</span><b class="mono">{{ effective.keyMasked || '未配置' }}</b></div>
          <div class="eff-line">
            <span>可用状态</span>
            <el-tag size="small" :type="effective.usable ? 'success' : 'danger'" effect="plain">
              {{ effective.usable ? '可调用' : '缺少地址或密钥' }}
            </el-tag>
          </div>
          <p class="note">密钥只在保存时提交，读取一律脱敏；页面上看到的掩码不能反推出真实值。</p>
        </div>
        <el-empty v-else description="暂无生效配置" :image-size="60" />
      </SectionCard>

      <SectionCard title="供应商配置" :subtitle="`共 ${providers.length} 套 · 默认项即时生效，无需重启`" :padded="false">
        <el-table :data="providers" size="small" v-loading="loading">
          <el-table-column prop="name" label="配置名称" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.name }}
              <el-tag v-if="row.default" size="small" type="success" effect="plain" style="margin-left: 6px">生效</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="chatModel" label="对话模型" min-width="130" show-overflow-tooltip />
          <el-table-column prop="apiKey" label="密钥" width="120">
            <template #default="{ row }"><span class="mono muted">{{ row.apiKey }}</span></template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.enabled ? 'success' : 'info'" effect="plain">
                {{ row.enabled ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="canConfig" label="操作" width="196" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" :loading="testingId === row.id" @click="test(row)">测试</el-button>
              <el-button link size="small" :disabled="row.default || !row.enabled" @click="makeDefault(row)">设为生效</el-button>
              <el-button link size="small" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" size="small" :disabled="row.default" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
          <template #empty><el-empty description="暂无配置，可新增一套或在 .env 配置环境变量" :image-size="56" /></template>
        </el-table>
      </SectionCard>
    </div>

    <SectionCard class="row" title="Token 用量趋势" subtitle="柱：tokens · 线：调用次数（数据来自网关 usage 字段）">
      <TrendChart :categories="trendCategories" :series="trendSeries" :height="260" y-name="tokens" :loading="loading" />
    </SectionCard>

    <div class="grid-2 row">
      <SectionCard title="按模型消耗" subtitle="区间内 token 最多的模型">
        <RankBars v-if="modelRanks.length" :items="modelRanks" unit="token" :show-share="false" />
        <el-empty v-else description="暂无调用记录" :image-size="56" />
      </SectionCard>
      <SectionCard title="按场景消耗" subtitle="哪个业务在花 token">
        <RankBars v-if="sceneRanks.length" :items="sceneRanks" unit="token" :show-share="false" color="#0f9d68" />
        <el-empty v-else description="暂无调用记录" :image-size="56" />
      </SectionCard>
    </div>

    <SectionCard class="row" title="最近调用" subtitle="每次调用的 token 明细与耗时（失败也留痕）" :padded="false">
      <el-table :data="usage?.recent ?? []" size="small" v-loading="loading">
        <el-table-column prop="createdAt" label="时间" width="160" />
        <el-table-column label="场景" width="130">
          <template #default="{ row }">{{ sceneLabel(row.scene) }}</template>
        </el-table-column>
        <el-table-column prop="model" label="模型" min-width="140" show-overflow-tooltip />
        <el-table-column label="输入" width="80" align="right">
          <template #default="{ row }">{{ fmt(row.promptTokens) }}</template>
        </el-table-column>
        <el-table-column label="输出" width="80" align="right">
          <template #default="{ row }">{{ fmt(row.completionTokens) }}</template>
        </el-table-column>
        <el-table-column label="合计" width="90" align="right">
          <template #default="{ row }"><b>{{ fmt(row.totalTokens) }}</b></template>
        </el-table-column>
        <el-table-column label="耗时" width="90" align="right">
          <template #default="{ row }">{{ fmtDuration(row.latencyMs) }}</template>
        </el-table-column>
        <el-table-column label="结果" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.success ? 'success' : 'danger'" effect="plain">
              {{ row.success ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <template #empty><el-empty description="暂无调用记录，可在供应商配置里点「测试」产生一次真实调用" :image-size="56" /></template>
      </el-table>
    </SectionCard>

    <el-dialog v-model="dialogVisible" :title="isEditing ? '编辑大模型配置' : '新增大模型配置'" width="620px">
      <el-form label-width="104px" label-position="right">
        <el-form-item label="配置名称" required>
          <el-input v-model="form.name" placeholder="如：小米 MiMo（演示）" maxlength="32" />
        </el-form-item>
        <el-form-item label="网关地址" required>
          <el-input v-model="form.baseUrl" placeholder="https://api.xiaomimimo.com/v1" />
        </el-form-item>
        <el-form-item label="密钥" :required="!isEditing">
          <el-input v-model="form.apiKey" show-password type="password"
                    :placeholder="isEditing ? '留空表示不修改（当前：' + (providers.find(p => p.id === editingId)?.apiKey ?? '') + '）' : 'sk-...'" />
        </el-form-item>
        <el-form-item label="对话模型" required>
          <el-input v-model="form.chatModel" placeholder="mimo-v2.6-flash" />
        </el-form-item>
        <el-form-item label="向量模型">
          <el-input v-model="form.embedModel" placeholder="可空；留空则沿用环境变量" />
        </el-form-item>
        <el-form-item label="鉴权头 / 前缀">
          <div class="inline">
            <el-input v-model="form.authHeader" placeholder="Authorization" style="width: 160px" />
            <el-input v-model="form.authPrefix" placeholder="Bearer " style="width: 140px" />
            <span class="hint">MiMo 用 api-key 且前缀留空</span>
          </div>
        </el-form-item>
        <el-form-item label="temperature">
          <el-input-number v-model="form.temperature" :min="0" :max="2" :step="0.1" :precision="2" />
          <span class="hint">越低越稳定，预测结论建议 0.2~0.4</span>
        </el-form-item>
        <el-form-item label="max_tokens">
          <el-input-number v-model="form.maxTokens" :min="1" :max="32000" :step="100" />
        </el-form-item>
        <el-form-item label="超时 / 重试">
          <div class="inline">
            <el-input-number v-model="form.timeoutMs" :min="1000" :max="120000" :step="1000" />
            <span class="hint">毫秒</span>
            <el-input-number v-model="form.maxRetries" :min="0" :max="5" />
            <span class="hint">次重试</span>
          </div>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="用途说明，如：演示环境默认模型" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="testVisible" title="连通性测试结果" width="480px">
      <div v-if="testResult" class="test">
        <div class="test-line">
          <el-tag :type="testResult.success ? 'success' : 'danger'" effect="plain">
            {{ testResult.success ? '连通正常' : '调用失败' }}
          </el-tag>
          <span class="muted">{{ testResult.provider }} · {{ testResult.model }}</span>
        </div>
        <div class="test-line"><span class="muted">耗时</span><b>{{ fmtDuration(testResult.latencyMs) }}</b></div>
        <div class="test-line"><span class="muted">说明</span><b>{{ testResult.message }}</b></div>
        <div v-if="testResult.reply" class="reply">{{ testResult.reply }}</div>
        <p class="note">测试是真实请求，会消耗少量 token，并计入下方用量统计。</p>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.page { max-width: 1500px; }
.alert { margin-bottom: 14px; }
.grid-2 { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.25fr); gap: 14px; }
@media (max-width: 1080px) { .grid-2 { grid-template-columns: minmax(0, 1fr); } }
.row { margin-top: 14px; }

.eff { display: flex; flex-direction: column; gap: 9px; }
.eff-line { display: flex; align-items: center; gap: 10px; font-size: 12.5px; }
.eff-line span { color: var(--text-3); width: 72px; flex-shrink: 0; }
.eff-line b { color: var(--text); font-weight: 500; word-break: break-all; }
.note { margin: 10px 0 0; font-size: 11px; color: var(--text-3); line-height: 1.7; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 11.5px; }
.muted { color: var(--text-3); font-size: 11.5px; }
.inline { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.hint { font-size: 11px; color: var(--text-3); }
.test { display: flex; flex-direction: column; gap: 10px; }
.test-line { display: flex; align-items: center; gap: 10px; font-size: 12.5px; }
.reply {
  background: #f6f9fe; border: 1px solid var(--border); border-radius: 7px;
  padding: 10px 12px; font-size: 12px; color: var(--text-2); line-height: 1.7; white-space: pre-wrap;
}
</style>
