// 枚举字典与格式化工具（与后端 CHECK 约束取值一致）

export const WORK_ORDER_STATUS = {
  DRAFT: { label: '草稿', type: 'info' },
  RELEASED: { label: '已下达', type: 'success' },
  CANCELLED: { label: '已取消', type: 'danger' }
}

export const EQUIPMENT_STATUS = {
  AVAILABLE: { label: '可用', type: 'success' },
  MAINTENANCE: { label: '维修中', type: 'warning' },
  DISABLED: { label: '停用', type: 'danger' }
}

export const WORKER_STATUS = {
  AVAILABLE: { label: '在岗', type: 'success' },
  DISABLED: { label: '停用', type: 'danger' }
}

export const TASK_STATUS = {
  PENDING: { label: '待执行', type: 'warning' },
  COMPLETED: { label: '已排产', type: 'success' },
  CANCELLED: { label: '已取消', type: 'info' }
}

export const DETAIL_STATUS = {
  SCHEDULED: { label: '已排产', type: 'success' },
  CONFLICT: { label: '冲突', type: 'danger' },
  UNASSIGNED: { label: '未分配', type: 'warning' }
}

export const DISPATCH_STATUS = {
  PENDING: { label: '待下发', type: 'info' },
  DISPATCHED: { label: '已下发', type: 'primary' },
  IN_PROGRESS: { label: '生产中', type: 'warning' },
  COMPLETED: { label: '已完工', type: 'success' },
  CANCELLED: { label: '已取消', type: 'danger' }
}

/** 与后端 DispatchStatus.next() 一致 */
export const DISPATCH_NEXT = {
  PENDING: ['DISPATCHED', 'CANCELLED'],
  DISPATCHED: ['IN_PROGRESS', 'CANCELLED'],
  IN_PROGRESS: ['COMPLETED', 'CANCELLED'],
  COMPLETED: [],
  CANCELLED: []
}

export const AUDIT_STATUS = {
  PENDING: { label: '待审核', type: 'warning' },
  APPROVED: { label: '已通过', type: 'success' },
  REJECTED: { label: '已驳回', type: 'danger' }
}

export const PAY_MODE = {
  PIECE: { label: '计件', type: 'primary' },
  TIME: { label: '计时', type: 'success' },
  MIXED: { label: '混合', type: 'warning' }
}

export const SETTLEMENT_STATUS = {
  DRAFT: { label: '草稿', type: 'info' },
  CONFIRMED: { label: '已确认', type: 'primary' },
  PAID: { label: '已发放', type: 'success' }
}

/** 工艺路线中工序的当前状态：未排产 / 已排产未发布 / 派工单状态 */
export const OPERATION_STATUS = {
  NOT_SCHEDULED: { label: '待排产', type: 'info' },
  SCHEDULED: { label: '已排产', type: 'primary' },
  PENDING: { label: '待下发', type: 'info' },
  DISPATCHED: { label: '已派工', type: 'primary' },
  IN_PROGRESS: { label: '生产中', type: 'warning' },
  COMPLETED: { label: '已完工', type: 'success' },
  CANCELLED: { label: '已取消', type: 'danger' }
}

/** 工单不可排产原因（后端 WorkOrder.unschedulableReason，与创建排产任务准入校验同口径） */
export const UNSCHEDULABLE_REASON = {
  SCHEDULED: { label: '已排产', type: 'primary' },
  IN_TASK: { label: '排产中', type: 'warning' },
  MATERIAL_SHORT: { label: '缺料', type: 'info' },
  NOT_RELEASED: { label: '未下达', type: 'info' },
  CANCELLED: { label: '已取消', type: 'danger' }
}

export const OPERATION_CODES = ['CUT', 'SEW', 'GLUE', 'ASSEMBLE', 'QC', 'PACK']

export const tagOf = (dict, key) => dict[key] || { label: key ?? '-', type: 'info' }

/** 2026-12-01T08:00:00(.000) → 2026-12-01 08:00 */
export function fmtTime(v) {
  if (!v) return '-'
  return String(v).replace('T', ' ').slice(0, 16)
}

export function fmtMoney(v) {
  if (v === null || v === undefined || v === '') return '-'
  return Number(v).toFixed(2)
}

/** Date → 'YYYY-MM-DDTHH:mm:ss'（本地时间，后端按上海时间解析，不带时区） */
export function toLocalIso(d) {
  if (!d) return null
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

/** 两个时间相差的小时数（保留 2 位） */
export function hoursBetween(a, b) {
  if (!a || !b) return 0
  return Math.round(((new Date(b) - new Date(a)) / 3600000) * 100) / 100
}
