import http, { unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/** M5 报告中心 API（REQ-16 / AC-22 / T-045~T049） */

export type ReportFormat = 'WORD' | 'EXCEL' | 'PDF'
export type ReportStatus = 'GENERATING' | 'DONE' | 'FAILED'

export interface ReportRecord {
  id: number
  reportName: string
  reportType: string | null
  period: string | null
  fileUrls: Record<string, string> | null
  sourceRef: string | null
  status: ReportStatus
  generatedBy: number | null
  generatedAt: string | null
  failMessage: string | null
}

export interface SubmitResult {
  taskId: number
  reportId: number
  status: string
}

export interface GenerateReportRequest {
  reportName: string
  reportType?: string
  period?: string
  summary?: string
  sourceRefs?: string[]
  tableHeaders?: string[]
  tableRows?: string[][]
  generatedBy?: number
}

/** 触发报告生成（202 Accepted，taskId 用于进度轮询）。 */
export async function generateReport(req: GenerateReportRequest): Promise<SubmitResult> {
  const resp = await http.post<ApiResponse<SubmitResult>>('/reports', req)
  return unwrap(resp)
}

/** 查询报告列表（含生成状态与来源链路）。 */
export async function queryReports(period?: string): Promise<ReportRecord[]> {
  const resp = await http.get<ApiResponse<ReportRecord[]>>('/reports', {
    params: period ? { period } : undefined
  })
  return unwrap(resp)
}

/** 下载报告（blob，文件名从 Content-Disposition 解析）。 */
export async function downloadReport(id: number, format: ReportFormat): Promise<Blob> {
  const resp = await http.get<Blob>(`/reports/${id}/download`, {
    params: { format },
    responseType: 'blob'
  })
  return resp.data
}
