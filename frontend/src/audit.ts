/** 当前后端 audit_log 中实际写入的动作；新增动作时同步补充并更新测试。 */
export const AUDIT_ACTION_LABELS: Record<string, string> = {
  ROLE_CHANGED: '角色变更',
  SYSTEM_LOGIN_LOCKED: '登录锁定',
  SYSTEM_AUTH_UNAVAILABLE: '身份源不可用',
  LOST_POST_UPDATED: '寻物信息更新',
  EVIDENCE_READ: '材料读取',
  EVIDENCE_LIST: '材料访问记录',
}

export function auditActionLabel(code: string): string {
  return AUDIT_ACTION_LABELS[code] ?? code
}
