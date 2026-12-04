import http, { unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/**
 * 洞察聚合接口（产业数据库概览 / 岗位需求与技能分析）。
 * 全部数值由后端 SQL 聚合得出；available=false 表示当前无数据源（内存模式），
 * 页面据此显示空态与原因，不自行补数。
 */
export interface NameCount {
  name: string
  count: number
  share: number
}

export interface PeriodPoint {
  period: string
  demand: number
  salary: number | null
}

export interface SalaryStats {
  available: boolean
  note?: string
  min?: number | null
  max?: number | null
  avg?: number | null
  p25?: number | null
  median?: number | null
  p75?: number | null
  samples?: number
}

export interface RecentRun {
  id: number
  taskName: string
  adapter: string
  status: string
  fetched: number
  inserted: number
  duplicated: number
  rejected: number
  finishedAt: string
}

export interface OverviewSummary {
  available: boolean
  note?: string
  generatedAt: string
  dataUpdatedAt?: string | null
  demandTotal?: number
  enterpriseTotal?: number
  positionTotal?: number
  skillTotal?: number
  skillRecordTotal?: number
  cityTotal?: number
  aiPositionCount?: number
  aiShare?: number
  monthOverMonth?: number | null
  salary?: SalaryStats
  monthly?: PeriodPoint[]
  skillTop?: NameCount[]
  cityTop?: NameCount[]
  education?: NameCount[]
  sources?: NameCount[]
  recentRuns?: RecentRun[]
  sourceChannels?: number
}

export interface DemandRow {
  name: string
  city: string
  education: string
  experience: string
  salaryMin: number | null
  salaryMax: number | null
  salaryText: string
  demandDate: string
  skills: string | null
}

export interface DemandInsight {
  available: boolean
  note?: string
  generatedAt: string
  appliedCity: string | null
  appliedEducation: string | null
  appliedKeyword: string | null
  demandTotal: number
  positionTotal: number
  cityTotal: number
  skillTotal: number
  headcountTotal: number
  salary: SalaryStats
  monthly: PeriodPoint[]
  cityTop: NameCount[]
  skillTop: NameCount[]
  education: NameCount[]
  rows: DemandRow[]
  cities: string[]
  educations: string[]
}

export async function queryOverview(months = 12): Promise<OverviewSummary> {
  const resp = await http.get<ApiResponse<OverviewSummary>>('/overview/summary', { params: { months } })
  return unwrap(resp)
}

export interface DemandQuery {
  city?: string
  education?: string
  keyword?: string
  limit?: number
}

export async function queryDemandInsight(q: DemandQuery = {}): Promise<DemandInsight> {
  const resp = await http.get<ApiResponse<DemandInsight>>('/overview/demand', { params: q })
  return unwrap(resp)
}

export interface FilterOptions {
  cities: string[]
  educations: string[]
}

export async function queryOverviewFilters(): Promise<FilterOptions> {
  const resp = await http.get<ApiResponse<FilterOptions>>('/overview/filters')
  return unwrap(resp)
}
