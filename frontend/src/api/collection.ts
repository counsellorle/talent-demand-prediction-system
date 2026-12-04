import http, { unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/** M1/M7 数据采集 API：任务配置、执行、执行历史与数据概览（REQ-02 / AC-03 / AC-04）。 */

export type CollectionTaskMode = 'MANUAL' | 'SCHEDULED'

export interface CollectionTask {
  id: number
  taskName: string
  sourceId: number | null
  mode: CollectionTaskMode
  cronExpr: string | null
  status: string
  lastRunAt: string | null
  sourceType: string
  legalBasis: string
  sourceConfig: string | null
  lastRunSummary: string | null
  createdBy: number | null
  createdAt: string | null
  updatedAt: string | null
}

export interface CreateCollectionTaskPayload {
  taskName: string
  sourceId?: number
  mode: CollectionTaskMode
  cronExpr?: string
  sourceType: string
  legalBasis: string
  /** 数据源配置 JSON：{"adapter":"EXCEL_DATASET","path":"/opt/talent/data/x.xlsx","limit":20000,"dimension":"POSITION"} */
  sourceConfig?: string
  createdBy?: number
}

export interface CollectionRun {
  id: number
  taskId: number
  sourceId: number | null
  adapter: string
  status: 'RUNNING' | 'SUCCESS' | 'PARTIAL' | 'FAILED' | string
  startedAt: string | null
  finishedAt: string | null
  fetchedCount: number
  insertedCount: number
  duplicateCount: number
  rejectedCount: number
  entityCount: number
  positionCount: number
  errorMessage: string | null
  sourceRef: string | null
  triggeredBy: number | null
}

export interface CollectionSummary {
  persistence: 'jdbc' | 'memory' | string
  note?: string
  adapters: string[]
  fields: string[]
  enterpriseCount?: number
  positionCount?: number
  demandCount?: number
  skillCount?: number
  skillTagCount?: number
  knowledgePointCount?: number
  taskCount?: number
  runCount?: number
  latestRun?: CollectionRun | null
}

/** 查询采集任务列表。 */
export async function listCollectionTasks(): Promise<CollectionTask[]> {
  const resp = await http.get<ApiResponse<CollectionTask[]>>('/collection/tasks')
  return unwrap(resp)
}

/** 创建采集任务（来源类型/合法依据必填，后端校验合法公开来源）。 */
export async function createCollectionTask(payload: CreateCollectionTaskPayload): Promise<CollectionTask> {
  const resp = await http.post<ApiResponse<CollectionTask>>('/collection/tasks', payload)
  return unwrap(resp)
}

/**
 * 执行一次采集（异步，AC-28）。
 * 提交后立即返回 taskId，进度通过 getAsyncTask 轮询；上万行导入不再占用 HTTP 连接。
 */
export interface CollectionJob {
  taskId: number
  taskType: string
  status: string
  progress: number
  pollUrl: string
}

export async function runCollectionTask(id: number, predict = false): Promise<CollectionJob> {
  const resp = await http.post<ApiResponse<CollectionJob>>(`/collection/tasks/${id}/run`, null, {
    params: { predict, async: true },
    timeout: 20000
  })
  return unwrap(resp)
}

/** 异步任务进度（DONE 后 payload 内含 runId 与入库计数）。 */
export interface AsyncTaskView {
  id: number
  taskType: string
  bizKey: string
  status: 'PENDING' | 'RUNNING' | 'DONE' | 'FAILED' | 'DEAD_LETTER' | string
  progress: number
  errorContext: string | null
  retryCount: number
  payload: string | null
}

export async function getAsyncTask(taskId: number): Promise<AsyncTaskView> {
  const resp = await http.get<ApiResponse<AsyncTaskView>>(`/tasks/${taskId}`)
  return unwrap(resp)
}

/** 同步执行（脚本/联调用，会一直等到采集结束）。 */
export async function runCollectionTaskSync(id: number, predict = false): Promise<CollectionRun> {
  const resp = await http.post<ApiResponse<CollectionRun>>(`/collection/tasks/${id}/run`, null, {
    params: { predict, async: false },
    timeout: 300000
  })
  return unwrap(resp)
}

/** 查询某任务的执行历史。 */
export async function listCollectionRuns(id: number, limit = 20): Promise<CollectionRun[]> {
  const resp = await http.get<ApiResponse<CollectionRun[]>>(`/collection/tasks/${id}/runs`, {
    params: { limit }
  })
  return unwrap(resp)
}

/** 已入库数据概览：企业/岗位/需求/技能条数，用于确认"采集确实落库了"。 */
export async function getCollectionSummary(): Promise<CollectionSummary> {
  const resp = await http.get<ApiResponse<CollectionSummary>>('/collection/summary')
  return unwrap(resp)
}

/** M9 上传导入：限制信息（格式/大小/行数），前端据此提前拦截并提示。 */
export interface ImportLimits {
  maxFileBytes: number
  maxFileMb: number
  maxRows: number
  accept: string
  dir: string
  async: boolean
}

export interface ImportResult {
  collectionTaskId: number
  taskName: string
  fileName: string
  sizeBytes: number
  rows: number
  adapter: string
  async: boolean
  taskId?: number
  pollUrl?: string
  message: string
}

export async function getImportLimits(): Promise<ImportLimits> {
  const resp = await http.get<ApiResponse<ImportLimits>>('/collection/import/limits')
  return unwrap(resp)
}

/** 上传 CSV/XLSX 并导入；超限时后端显式拒绝，错误信息里带具体数值。 */
export async function uploadDataset(file: File, onProgress?: (percent: number) => void): Promise<ImportResult> {
  const form = new FormData()
  form.append('file', file)
  const resp = await http.post<ApiResponse<ImportResult>>('/collection/import', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 180000,
    onUploadProgress: e => {
      if (onProgress && e.total) onProgress(Math.round((e.loaded / e.total) * 100))
    }
  })
  return unwrap(resp)
}
