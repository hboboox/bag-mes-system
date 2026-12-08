import { get } from './request'

export const pageOperationLogs = (params) => get('/api/v1/monitor/operation-logs', params)
