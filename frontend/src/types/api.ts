/** 统一响应结构，与后端 ApiResponse 对齐（T-005） */
export interface ApiResponse<T> {
  code: string
  message: string
  data: T | null
  traceId: string
}

/** 异步任务状态（ADR-08） */
export interface TaskStatus {
  taskId: string
  status: 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED'
  progress: number
  message?: string
}

/** 角色（spec.md 6章，安全管理员权限待 OPEN-02 确认） */
export type Role =
  | 'SYSTEM_ADMIN' | 'SECURITY_ADMIN' | 'AUDITOR'
  | 'PROGRAM_LEAD' | 'TEACHER' | 'DATA_ANALYST'
