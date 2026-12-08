import { get, post, idempotencyKey } from './request'

// ---------- 实验三：工单 / 工序 / 设备（ApiResponse） ----------
export const listWorkOrders = (params = { limit: 200, offset: 0 }) => get('/api/work-orders', params)
export const listOperations = (params = { limit: 200, offset: 0 }) => get('/api/operations', params)
export const listEquipment = (params = { limit: 200, offset: 0 }) => get('/api/equipment', params)

// ---------- 资源看板（设备能力 + 人员技能 + 班次） ----------
export const getResources = () => get('/api/resources')

// ---------- 排产任务 ----------
export const listTasks = (params = { limit: 50, offset: 0 }) => get('/api/scheduling-tasks', params)
export const getTask = (id) => get(`/api/scheduling-tasks/${id}`)
export const getTaskInputs = (id) => get(`/api/scheduling-tasks/${id}/inputs`)
export const createTask = (data) =>
  post('/api/scheduling-tasks', data, { headers: { 'Idempotency-Key': idempotencyKey('task') } })
export const cancelTask = (id) => post(`/api/scheduling-tasks/${id}/cancel`)

// ---------- 排产执行（实验三算法） ----------
export const compareStrategies = (id) => post(`/api/scheduling-tasks/${id}/compare`)
export const executeTask = (id) => post(`/api/scheduling-tasks/${id}/execute`)
export const listResults = (id, params = { limit: 200, offset: 0 }) => get(`/api/scheduling-tasks/${id}/results`, params)

// ---------- 发布派工 ----------
export const publishTask = (id) => post(`/api/scheduling-tasks/${id}/publish`)
