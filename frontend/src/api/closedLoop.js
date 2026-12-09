import { get, post, patch } from './request'

/**
 * 业务闭环接口（ApiResponse），与 docs/接口约定-报工与薪资.md 及 com.example.mes.closedloop.controller 逐项对齐。
 */

// ---------- 工单物料需求与齐套 ----------
export const workOrderRequirements = (id) => get(`/api/work-orders/${id}/bom-requirements`)
/** availableStocks 省略时后端读取物料库存台账；传数组则按手工快照核对 */
export const kittingCheck = (id, availableStocks) =>
  post(`/api/work-orders/${id}/kitting-check`, availableStocks ? { availableStocks } : {})

// ---------- 新建工单（自动生成 6 道标准工序）与工艺路线 ----------
export const createWorkOrderWithRouting = (data) => post('/api/work-orders/with-routing', data)
export const getWorkOrderRouting = (id) => get(`/api/work-orders/${id}/routing`)

// ---------- 派工 ----------
export const listDispatches = (params) => get('/api/dispatches', params)
export const getDispatch = (id) => get(`/api/dispatches/${id}`)
export const changeDispatchStatus = (id, status, remark) => patch(`/api/dispatches/${id}/status`, { status, remark })

// ---------- 报工 ----------
export const listReports = (params, config) => get('/api/production-reports', params, config)
export const submitReport = (data) => post('/api/production-reports', data)
export const auditReport = (id, data) => post(`/api/production-reports/${id}/audit`, data)

// ---------- 薪资规则 ----------
export const listSalaryRules = (params, config) => get('/api/salary-rules', params, config)
export const createSalaryRule = (data) => post('/api/salary-rules', data)
export const enableSalaryRule = (id) => post(`/api/salary-rules/${id}/enable`)
export const disableSalaryRule = (id) => post(`/api/salary-rules/${id}/disable`)

// ---------- 薪资结算 ----------
export const calculateSalary = (settlePeriod) => post('/api/salary-settlements/calculate', { settlePeriod })
/** 明细 + 按员工汇总（includeTotals=true 时 data={details, workerTotals}，汇总覆盖全部匹配记录而非当前页）。 */
export const listSettlements = (params, config) =>
  get('/api/salary-settlements', { ...params, includeTotals: true }, config)
