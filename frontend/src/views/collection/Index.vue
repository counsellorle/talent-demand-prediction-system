<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import {
  listCollectionTasks, createCollectionTask,
  type CollectionTask, type CollectionTaskMode, type CreateCollectionTaskPayload
} from '@/api/collection'

/**
 * M1 / T-013 数据采集：任务列表 + 新建任务。
 * OPEN-06：来源类型与合法依据必填，仅合法公开数据源；前端显式提示，后端强校验。
 * 三态显式：加载骨架、空态、错误态。
 */
const loading = ref(false)
const error = ref<string | null>(null)
const tasks = ref<CollectionTask[]>([])

const dialogVisible = ref(false)
const submitting = ref(false)
const formError = ref<string | null>(null)
const form = reactive<CreateCollectionTaskPayload>({
  taskName: '', mode: 'MANUAL', sourceType: '', legalBasis: '', cronExpr: ''
})

async function load() {
  loading.value = true
  error.value = null
  try {
    tasks.value = await listCollectionTasks()
  } catch (e) {
    tasks.value = []
    error.value = e instanceof Error ? e.message : '未知错误'
  } finally {
    loading.value = false
  }
}

function openCreate() {
  formError.value = null
  form.taskName = ''
  form.mode = 'MANUAL'
  form.sourceType = ''
  form.legalBasis = ''
  form.cronExpr = ''
  dialogVisible.value = true
}

async function submitCreate() {
  formError.value = null
  if (!form.taskName.trim() || !form.sourceType.trim() || !form.legalBasis.trim()) {
    formError.value = '任务名称、来源类型与合法依据均为必填项'
    return
  }
  if (form.mode === 'SCHEDULED' && !form.cronExpr?.trim()) {
    formError.value = '定时采集模式须填写 Cron 表达式'
    return
  }
  submitting.value = true
  try {
    await createCollectionTask({ ...form })
    dialogVisible.value = false
    await load()
  } catch (e) {
    formError.value = e instanceof Error ? e.message : '创建失败'
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="collection-page">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>数据采集任务</span>
          <el-button type="primary" size="small" @click="openCreate">新建任务</el-button>
        </div>
      </template>

      <el-alert :closable="false" type="info" style="margin-bottom: 12px"
                title="仅接入合法公开数据源；来源类型与合法依据必填，缺失将被拒绝（OPEN-06 / INV）" />

      <el-skeleton v-if="loading" :rows="6" animated />
      <el-alert v-else-if="error" :title="`加载失败：${error}`" type="error" show-icon />
      <el-empty v-else-if="tasks.length === 0" description="暂无采集任务，点击右上角新建" />
      <el-table v-else :data="tasks" size="small" border>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="taskName" label="任务名称" />
        <el-table-column prop="sourceType" label="来源类型" />
        <el-table-column prop="mode" label="模式" width="100" />
        <el-table-column prop="cronExpr" label="Cron" />
        <el-table-column prop="status" label="状态" width="110" />
        <el-table-column prop="legalBasis" label="合法依据" />
        <el-table-column prop="lastRunAt" label="上次运行" width="160" />
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" title="新建采集任务" width="520px">
      <el-alert v-if="formError" :title="formError" type="error" show-icon :closable="false"
                style="margin-bottom: 12px" />
      <el-form :model="form" label-width="100px">
        <el-form-item label="任务名称" required>
          <el-input v-model="form.taskName" placeholder="如：公开招聘数据采集" />
        </el-form-item>
        <el-form-item label="采集模式" required>
          <el-select v-model="form.mode" style="width: 160px">
            <el-option label="手动" value="MANUAL" />
            <el-option label="定时" value="SCHEDULED" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.mode === 'SCHEDULED'" label="Cron 表达式" required>
          <el-input v-model="form.cronExpr" placeholder="如：0 0 2 * * ?" />
        </el-form-item>
        <el-form-item label="来源类型" required>
          <el-input v-model="form.sourceType" placeholder="如：公开招聘公告" />
        </el-form-item>
        <el-form-item label="合法依据" required>
          <el-input v-model="form.legalBasis" placeholder="如：公开信息，符合 OPEN-06" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.collection-page { padding: 8px; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
</style>
