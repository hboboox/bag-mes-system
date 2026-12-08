import { get, post, put, del } from './request'

// ---------- 物料主数据 ----------
export const pageMaterials = (params) => get('/api/v1/materials', params)
export const getMaterial = (code) => get(`/api/v1/materials/${encodeURIComponent(code)}`)
export const createMaterial = (data) => post('/api/v1/materials', data)
export const updateMaterial = (code, data) => put(`/api/v1/materials/${encodeURIComponent(code)}`, data)
export const deleteMaterial = (code) => del(`/api/v1/materials/${encodeURIComponent(code)}`)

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
