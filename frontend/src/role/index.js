// 演示版角色切换（不是真正的登录，后端不做拦截）
// 开关：frontend/.env 中 VITE_ROLE_DEMO=false 即可整体关闭，关闭后所有菜单和按钮恢复原样。
import { reactive } from 'vue'

export const ROLE_DEMO = import.meta.env.VITE_ROLE_DEMO !== 'false'

export const ROLES = {
  ADMIN: '管理员',
  PLANNER: '计划员',
  LEADER: '班组长',
  WORKER: '工人'
}

/** 角色可见菜单（路由 name）。首页所有角色可见。 */
const MENUS = {
  ADMIN: '*',
  PLANNER: ['Board', 'Materials', 'Bom', 'Import', 'ScheduleWorkbench', 'DispatchReport'],
  LEADER: ['Board', 'Materials', 'Bom', 'ScheduleWorkbench', 'DispatchReport', 'SalaryCenter'],
  WORKER: ['Board', 'DispatchReport', 'SalaryCenter']
}

/** 角色可用操作（按钮权限码）。 */
const ACTIONS = {
  ADMIN: '*',
  PLANNER: ['workorder:create', 'material:edit', 'bom:kitting', 'schedule:run'],
  LEADER: ['dispatch:dispatch', 'dispatch:start', 'dispatch:complete', 'dispatch:cancel', 'report:submit', 'report:audit'],
  WORKER: ['dispatch:start', 'report:submit']
}

const STORAGE_KEY = 'mes-demo-role'
const saved = (() => {
  try { return JSON.parse(localStorage.getItem(STORAGE_KEY)) || {} } catch { return {} }
})()

export const roleState = reactive({
  role: ROLES[saved.role] ? saved.role : 'ADMIN',
  workerId: saved.workerId ?? null,
  workerName: saved.workerName ?? ''
})

export function setRole(role, worker) {
  roleState.role = role
  roleState.workerId = role === 'WORKER' ? worker?.id ?? null : null
  roleState.workerName = role === 'WORKER' ? worker?.workerName ?? '' : ''
  localStorage.setItem(STORAGE_KEY, JSON.stringify(roleState))
}

const allowed = (table, key) => {
  const list = table[roleState.role]
  return list === '*' || list.includes(key)
}

export const canMenu = (name) => !ROLE_DEMO || !name || name === 'Dashboard' || allowed(MENUS, name)
export const can = (action) => !ROLE_DEMO || allowed(ACTIONS, action)
/** 工人角色时返回其员工 id，页面据此只显示自己的数据；其他情况返回 null。 */
export const ownWorkerId = () => (ROLE_DEMO && roleState.role === 'WORKER' ? roleState.workerId : null)
export const isRole = (role) => ROLE_DEMO && roleState.role === role

const STATUS_ACTION = { DISPATCHED: 'dispatch:dispatch', IN_PROGRESS: 'dispatch:start', COMPLETED: 'dispatch:complete', CANCELLED: 'dispatch:cancel' }
export const canMoveDispatch = (next) => can(STATUS_ACTION[next])

/** v-perm="'code'"：无权限时隐藏元素。切换角色会重建页面，mounted 足够。 */
export const permDirective = {
  mounted(el, binding) {
    if (!can(binding.value)) el.style.display = 'none'
  }
}
