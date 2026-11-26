import http, { unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/** 预测看板查询参数（T-035） */
export interface PredictionQuery {
  job?: string
  region?: string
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
}

/** 查询预测快照；空态/错误态由调用方显式处理，本函数不返回空数组占位 */
export async function queryPrediction(q: PredictionQuery): Promise<PredictionSnapshot> {
  const resp = await http.get<ApiResponse<PredictionSnapshot>>('/analytics/prediction', { params: q })
  return unwrap(resp)
}
