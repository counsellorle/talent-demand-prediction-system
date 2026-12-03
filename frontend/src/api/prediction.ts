import http, { unwrap, unwrapOptional } from './client'
import type { ApiResponse } from '@/types/api'

/** 预测看板查询参数（T-035） */
export interface PredictionQuery {
  job?: string
  region?: string
  dimension?: string
  months?: number
}

export interface TrendPoint {
  period: string
  value: number
}

export interface SkillRank {
  skill: string
  heat: number
  level: '高' | '中' | '低'
}

export interface PredictionSnapshot {
  demandIndex: number
  jobCount: number
  skillCount: number
  alertCount: number
  trend: TrendPoint[]
  ranking: SkillRank[]
  conclusion?: string
  reason?: string
}

/** 查询预测快照；无数据时后端返回 data=null，前端显式空态（不返回空数组占位） */
export async function queryPrediction(q: PredictionQuery): Promise<PredictionSnapshot | null> {
  const resp = await http.get<ApiResponse<PredictionSnapshot | null>>('/analytics/prediction', { params: q })
  return unwrapOptional(resp)
}

/** 预警候选（T-032） */
export interface WarningCandidate {
  item: string
  growth: number | null
  basis: string
}

export interface WarningResult {
  warnings: Array<{ item: string; level: string; growth: number; basis: string }>
  skipped: Array<{ item: string; reason: string }>
  reason: string
}

/** 查询预警（未配置阈值/数据不完整时 warnings 为空并显式 reason） */
export async function queryWarnings(dimension = 'SKILL'): Promise<WarningResult> {
  const resp = await http.get<ApiResponse<WarningResult>>('/predictions/warnings', { params: { dimension } })
  return unwrap(resp)
}

/** 预测输入样本 */
export interface PredictionSample {
  period: string
  dimensionValue: string
  demand: number
  sourceChannel: string
}

export interface RunPredictionPayload {
  dimension: string
  samples: PredictionSample[]
}

export interface TaskView {
  id: number
  taskType: string
  status: 'PENDING' | 'RUNNING' | 'DONE' | 'FAILED' | 'DEAD_LETTER'
  progress: number
  errorContext: string | null
  retryCount: number
}

export interface RunPredictionResponse {
  taskId: number
  task: TaskView
}

/** 触发预测（T-034），返回任务 ID 供轮询 */
export async function runPrediction(payload: RunPredictionPayload): Promise<RunPredictionResponse> {
  const resp = await http.post<ApiResponse<RunPredictionResponse>>('/predictions/run', payload)
  return unwrap(resp)
}

/** 查询异步任务进度（T-036）；失败状态与上下文显式返回 */
export async function getTask(id: number): Promise<TaskView> {
  const resp = await http.get<ApiResponse<TaskView>>(`/tasks/${id}`)
  return unwrap(resp)
}

/** 模型评估记录（T-033） */
export interface EvaluationPayload {
  modelCode: string
  modelVersion: string
  period: string
  resultSummary: string
  evaluatedBy?: number
}

export async function submitEvaluation(payload: EvaluationPayload): Promise<unknown> {
  const resp = await http.post<ApiResponse<unknown>>('/predictions/evaluate', payload)
  return unwrap(resp)
}
