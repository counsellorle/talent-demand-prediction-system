import http, { unwrap } from './client'
import type { ApiResponse } from '@/types/api'

/** 课程体系【REQ-12】【AC-17】 */
export interface Course {
  id: number
  courseName: string
  courseType: string | null
  description: string | null
  status: string
}

/** 知识技能点【REQ-13】【AC-18】 */
export interface KnowledgePoint {
  id: number
  pointName: string
  courseId: number
  tagId: number | null
  mappingStatus: 'MAPPED' | 'UNMAPPED'
  mappingNote: string | null
}

/** 项目案例【REQ-14】【AC-19】 */
export interface ProjectCase {
  id: number
  caseName: string
  phase: string
  description: string | null
  resourceUrl: string | null
}

/** 项目案例覆盖情况（缺环节显式） */
export interface ProjectCaseCoverage {
  cases: ProjectCase[]
  coveredPhases: string[]
  missingPhases: string[]
  fullCoverage: boolean
}

/** 交付检查结果（AC-17/18/19，缺口显式） */
export interface DeliveryCheck {
  passed: boolean
  issues: string[]
}

export async function queryCourses(): Promise<Course[]> {
  const resp = await http.get<ApiResponse<Course[]>>('/courses')
  return unwrap(resp)
}

export async function queryKnowledgePoints(): Promise<KnowledgePoint[]> {
  const resp = await http.get<ApiResponse<KnowledgePoint[]>>('/knowledge-points')
  return unwrap(resp)
}

export async function queryProjectCases(): Promise<ProjectCaseCoverage> {
  const resp = await http.get<ApiResponse<ProjectCaseCoverage>>('/project-cases')
  return unwrap(resp)
}

export async function queryDeliveryCheck(): Promise<DeliveryCheck> {
  const resp = await http.get<ApiResponse<DeliveryCheck>>('/curriculum/delivery-check')
  return unwrap(resp)
}

/** 新增课程（课程体系维护）。 */
export interface CreateCoursePayload {
  courseName: string
  courseType?: string
  description?: string
}

export async function createCourse(payload: CreateCoursePayload): Promise<Course> {
  const resp = await http.post<ApiResponse<Course>>('/courses', payload)
  return unwrap(resp)
}

/** 新增知识技能点（新建即 UNMAPPED，等待对齐）。 */
export async function createKnowledgePoint(pointName: string, courseId: number): Promise<KnowledgePoint> {
  const resp = await http.post<ApiResponse<KnowledgePoint>>('/knowledge-points', { pointName, courseId })
  return unwrap(resp)
}

/** 知识点与技能分析结果对齐结果。 */
export interface MappingDetail {
  pointId: number
  pointName: string
  tagId: number | null
  tagName: string | null
  mappingStatus: 'MAPPED' | 'UNMAPPED'
  note: string
}

export interface MappingReport {
  mappedCount: number
  unmappedCount: number
  totalCount: number
  tagLibrarySize: number
  evidenceTotal: number
  newTags?: number
  details: MappingDetail[]
}

export async function mapKnowledgePoints(): Promise<MappingReport> {
  const resp = await http.post<ApiResponse<MappingReport>>('/curriculum/knowledge-points/map', null)
  return unwrap(resp)
}

/** 课程更新建议【REQ-14】【INV-10】 */
export interface CourseUpdate {
  id: number
  courseId: number
  proposerId: number
  proposal: string
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  approverId: number | null
  approvedAt: string | null
}

export interface SubmitUpdatePayload {
  courseId: number
  proposerId: number
  proposal: string
}

export async function submitCourseUpdate(payload: SubmitUpdatePayload): Promise<CourseUpdate> {
  const resp = await http.post<ApiResponse<CourseUpdate>>('/course-updates', payload)
  return unwrap(resp)
}

export async function approveCourseUpdate(id: number, approverId: number): Promise<CourseUpdate> {
  const resp = await http.post<ApiResponse<CourseUpdate>>(`/course-updates/${id}/approve`, { approverId })
  return unwrap(resp)
}

export async function queryCourseUpdates(): Promise<CourseUpdate[]> {
  const resp = await http.get<ApiResponse<CourseUpdate[]>>('/course-updates')
  return unwrap(resp)
}

/** 年度调整建议【REQ-15】【AC-20/21】 */
export interface Adjustment {
  id: number
  year: number
  /** V12：变更类型 / 优先级 / 影响专业 / 数据依据（派生建议才有值） */
  changeType: 'ADD' | 'MODIFY' | 'SUSPEND' | null
  priority: 'HIGH' | 'MEDIUM' | 'LOW' | null
  targetMajor: string | null
  basis: string | null
  suggestion: string
  projectList: string[]
  sourceRefs: string[]
  status: 'DRAFT' | 'CONFIRMED'
  /** 确认人账号（后端取自令牌 sub） */
  confirmedBy: string | null
  confirmerId: number | null
  confirmedAt: string | null
}

/** 派生结果：新增条数、跳过条数（幂等）与明细 */
export interface DeriveResult {
  year: number
  created: number
  skipped: number
  skillRecords: number
  knowledgePoints: number
  items: Adjustment[]
  note?: string
}

/** 年度检查结果（缺口显式） */
export interface AnnualCheck {
  year: number
  confirmedCount: number
  gap: number
  passed: boolean
  message: string
}

export interface AnnualReport {
  id: number
  year: number
  adviceCount: number
  qualified: boolean
  gapMessage: string | null
  sourceRefs: string[]
  archivedAt: string
}

export async function queryAdjustments(year: number): Promise<Adjustment[]> {
  const resp = await http.get<ApiResponse<Adjustment[]>>('/adjustments', { params: { year } })
  return unwrap(resp)
}

export async function queryAnnualCheck(year: number): Promise<AnnualCheck> {
  const resp = await http.get<ApiResponse<AnnualCheck>>('/adjustments/annual-check', { params: { year } })
  return unwrap(resp)
}

/** 确认建议：确认人由后端从令牌解析，前端不再传可能被伪造的数值 id。 */
export async function confirmAdjustment(id: number): Promise<Adjustment> {
  const resp = await http.post<ApiResponse<Adjustment>>(`/adjustments/${id}/confirm`, {})
  return unwrap(resp)
}

/** 从真实采集数据派生年度调整建议（确定性规则 + 幂等）。
 * 超时放宽：需在 skill / knowledge_point 上做聚合与反连接。 */
export async function deriveAdjustments(year: number, targetMajor?: string): Promise<DeriveResult> {
  const resp = await http.post<ApiResponse<DeriveResult>>('/adjustments/derive', null, {
    params: { year, targetMajor },
    timeout: 60000
  })
  return unwrap(resp)
}

export async function generateAnnualReport(year: number): Promise<AnnualReport> {
  const resp = await http.post<ApiResponse<AnnualReport>>('/reports/annual/generate', { year })
  return unwrap(resp)
}
