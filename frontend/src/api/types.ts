export interface RoleOption { id: string; name: string }
export interface Role { id: string; name: string; description: string | null; version: string; createdAt: string; updatedAt: string; permissionCodes: string[] }
export interface User { id: string; username: string; displayName: string; phone: string | null; email: string | null; status: number; superAdmin: boolean; version: string; createdAt: string; updatedAt: string; roles: RoleOption[] }
export interface Menu { code: string; name: string; routePath: string | null; children: Menu[] }
export interface Identity { user: User; roleIds: string[]; permissionCodes: string[]; menus: Menu[]; expiresAt: string }
export interface Login { user: User; token: string; tokenType: 'Bearer'; expiresAt: string }
export interface Page<T> { items: T[]; total: number; page: number; size: number }
/** 统一问题项：只含公共数字码、受约束提示与安全定位。 */
export interface Issue { code: number; message: string; field: string | null; rowNo: number | null }
/** 统一错误负载，用于关联追踪与安全明细。 */
export interface ErrorData { traceId: string; issues: Issue[] }
/** 普通接口统一响应；成功码固定为整型 0。 */
export interface ApiResponse<T> { code: number; message: string; data: T }
/** 批量单条结果：外层成功不代表每条成功。 */
export interface BatchItemResult<T> { itemId: string; outcome: number; code: number; message: string; data: T | null; issues: Issue[] }
/** 批量结果计数与逐项结果。 */
export interface BatchResult<T> {
  counts: { total: number; succeeded: number; failed: number; unprocessed: number }
  items: BatchItemResult<T>[]
}
export interface UserRoles { userId: string; version: string; roleIds: string[] }
export interface RolePermissions { roleId: string; version: string; permissionIds: string[] }
export interface PermissionNode { id: string; code: string; name: string; type: number; parentId: string | null; routePath: string | null; sortOrder: number; children: PermissionNode[] }
export interface AuditLog { id: string; requestId: string; occurredAt: string; result: number; errorCode: number; failureReason: string | null; clientIp: string | null; durationMs: number }
export interface OperationLog extends AuditLog { operatorId: string | null; operatorUsername: string | null; operatorDisplayName: string | null; module: string; feature: string; operationType: number; targetType: number | null; targetId: string | null }
export interface OperationLogDetail extends OperationLog { requestMethod: string; requestPath: string; summary: Record<string, string | number | string[]>; userAgent: string | null; createdAt: string }
export interface LoginLog extends AuditLog { userId: string | null; attemptedUsername: string | null }
export interface LoginLogDetail extends LoginLog { userAgent: string | null; createdAt: string }
