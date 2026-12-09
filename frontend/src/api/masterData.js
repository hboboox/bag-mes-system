import { get, post, put, patch, del } from './request'

// ---------- 物料主数据 ----------
export const pageMaterials = (params) => get('/api/v1/materials', params)
export const getMaterial = (code) => get(`/api/v1/materials/${encodeURIComponent(code)}`)
export const createMaterial = (data) => post('/api/v1/materials', data)
export const updateMaterial = (code, data) => put(`/api/v1/materials/${encodeURIComponent(code)}`, data)
export const deleteMaterial = (code) => del(`/api/v1/materials/${encodeURIComponent(code)}`)

// ---------- 物料库存台账 ----------
/** codes 为空返回全部有台账的物料；没有台账行的物料库存视为 0 */
export const listStocks = (codes) => get('/api/v1/materials/stocks', codes?.length ? { codes: codes.join(',') } : {})
/** mode=IN 入库（累加），mode=SET 盘点调整（覆盖） */
export const adjustStock = (code, data) => patch(`/api/v1/materials/${encodeURIComponent(code)}/stock`, data)

// ---------- BOM ----------
export const listBom = (parentCode) => get('/api/v1/boms', { parentCode })
export const bomTree = (productCode) => get(`/api/v1/boms/${encodeURIComponent(productCode)}/tree`)
export const bomRequirements = (productCode, quantity) =>
  get(`/api/v1/boms/${encodeURIComponent(productCode)}/requirements`, { quantity })

// ---------- Excel 导入 ----------
export const importBomMaterial = (file) => {
  const form = new FormData()
  form.append('file', file)
  return post('/api/v1/imports/bom-material', form)
}
