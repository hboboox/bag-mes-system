import { get, post, patch } from './request'

/**
 * 业务闭环接口（ApiResponse）。派工已实现；报工、薪资按 docs/接口约定-报工与薪资.md 约定，
 * 后端上线前页面会显示“接口尚未上线”提示（调用方传 silent 自行处理 404）。
 */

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
export const listSettlements = (params, config) => get('/api/salary-settlements', params, config)
