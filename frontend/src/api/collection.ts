import http, { unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/** M1 / T-013 数据采集 API：任务列表与创建（REQ-02 / AC-03）。 */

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
  createdBy?: number
}

/** 查询采集任务列表。 */
export async function listCollectionTasks(): Promise<CollectionTask[]> {
  const resp = await http.get<ApiResponse<CollectionTask[]>>('/collection/tasks')
  return unwrap(resp)
}

/** 创建采集任务（来源类型/合法依据必填，后端校验 OPEN-06 合法公开来源）。 */
export async function createCollectionTask(payload: CreateCollectionTaskPayload): Promise<CollectionTask> {
  const resp = await http.post<ApiResponse<CollectionTask>>('/collection/tasks', payload)
  return unwrap(resp)
}
