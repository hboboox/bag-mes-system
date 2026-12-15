<template>
  <el-card>
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="编码 / 名称 / 规格" clearable style="width: 220px" @keyup.enter="search" />
      <el-select v-model="query.materialGroup" placeholder="类别码" clearable style="width: 140px">
        <el-option v-for="g in groups" :key="g" :label="g" :value="g" />
      </el-select>
      <el-select v-model="query.procurementType" placeholder="供应方式" clearable style="width: 120px">
        <el-option label="外购" value="外购" />
        <el-option label="自制" value="自制" />
      </el-select>
      <el-button type="primary" icon="Search" @click="search">查询</el-button>
      <el-button v-perm="'material:edit'" icon="Plus" @click="openCreate">新增物料</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="materialCode" label="物料编码" width="110" />
      <el-table-column prop="materialGroup" label="类别码" width="80" />
      <el-table-column prop="groupName" label="物料类别" width="100" />
      <el-table-column prop="materialName" label="物料名称" min-width="140" />
      <el-table-column prop="specification" label="规格型号" min-width="180" show-overflow-tooltip />
      <el-table-column prop="baseUom" label="单位" width="70" />
      <el-table-column prop="procurementType" label="供应方式" width="90" />
      <el-table-column label="默认损耗率" width="100">
        <template #default="{ row }">{{ (Number(row.lossRate) * 100).toFixed(1) }}%</template>
      </el-table-column>
      <el-table-column label="当前库存" width="120" align="right">
        <template #default="{ row }">
          <span v-if="row.procurementType === '外购'" :class="{ zero: !Number(stocks[row.materialCode]?.stockQty) }">
            {{ Number(stocks[row.materialCode]?.stockQty ?? 0) }} {{ row.baseUom }}
          </span>
          <span v-else class="muted">自制件</span>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
      <el-table-column label="操作" width="210" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'material:edit'" link type="success" @click="openStock(row)">入库/调整</el-button>
          <el-button v-perm="'material:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-popconfirm title="确认删除该物料？" @confirm="remove(row)">
            <template #reference>
              <el-button v-perm="'material:edit'" link type="danger">删除</el-button>
            </template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next"
      style="margin-top: 12px; justify-content: flex-end"
      @current-change="load"
      @size-change="search"
    />

    <el-dialog v-model="dialog.visible" :title="dialog.editing ? '编辑物料' : '新增物料'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="物料编码" prop="materialCode">
          <el-input v-model="form.materialCode" :disabled="dialog.editing" placeholder="如 M01-009" />
        </el-form-item>
        <el-form-item label="类别码" prop="materialGroup"><el-input v-model="form.materialGroup" /></el-form-item>
        <el-form-item label="物料类别" prop="groupName"><el-input v-model="form.groupName" /></el-form-item>
        <el-form-item label="物料名称" prop="materialName"><el-input v-model="form.materialName" /></el-form-item>
        <el-form-item label="规格型号" prop="specification"><el-input v-model="form.specification" /></el-form-item>
        <el-form-item label="计量单位" prop="baseUom"><el-input v-model="form.baseUom" /></el-form-item>
        <el-form-item label="供应方式" prop="procurementType">
          <el-radio-group v-model="form.procurementType">
            <el-radio value="外购">外购</el-radio>
            <el-radio value="自制">自制</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="损耗率" prop="lossRate">
          <el-input-number v-model="form.lossRate" :min="0" :max="0.99" :step="0.01" :precision="4" />
          <span style="margin-left: 8px; color: #909399">0.08 = 8%</span>
        </el-form-item>
        <el-form-item label="备注" prop="remark"><el-input v-model="form.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
    <el-dialog v-model="stockDlg.visible" :title="`库存变动 · ${stockDlg.row?.materialCode || ''} ${stockDlg.row?.materialName || ''}`" width="480px">
      <el-form label-width="96px">
        <el-form-item label="当前库存">
          <b>{{ Number(stocks[stockDlg.row?.materialCode]?.stockQty ?? 0) }}</b>&nbsp;{{ stockDlg.row?.baseUom }}
          <span v-if="stocks[stockDlg.row?.materialCode]?.lastRemark" class="muted">（最近：{{ stocks[stockDlg.row?.materialCode].lastRemark }}）</span>
        </el-form-item>
        <el-form-item label="变动类型">
          <el-radio-group v-model="stockDlg.mode">
            <el-radio-button value="IN">采购入库（累加）</el-radio-button>
            <el-radio-button value="SET">盘点调整（覆盖）</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="stockDlg.mode === 'IN' ? '入库数量' : '调整后库存'">
          <el-input-number v-model="stockDlg.qty" :min="stockDlg.mode === 'IN' ? 0.001 : 0" :precision="3" :step="1" />
          <span style="margin-left: 8px">{{ stockDlg.row?.baseUom }}</span>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="stockDlg.remark" maxlength="255" :placeholder="stockDlg.mode === 'IN' ? '如：采购入库单 PO-20261209-01' : '如：月末盘点'" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="stockDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="stockDlg.saving" @click="saveStock">确认</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { pageMaterials, createMaterial, updateMaterial, deleteMaterial, listStocks, adjustStock } from '@/api/masterData'

const groups = ['M01', 'M02', 'M03', 'M04', 'M05', 'M06', 'M07', 'M08', 'M09', 'M10', 'M11', 'G', 'F']
const query = reactive({ keyword: '', materialGroup: '', procurementType: '', page: 1, size: 20 })
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const stocks = ref({})
const stockDlg = reactive({ visible: false, saving: false, row: null, mode: 'IN', qty: 1, remark: '' })

const emptyForm = () => ({
  materialCode: '', materialGroup: '', groupName: '', materialName: '', specification: '',
  baseUom: '', procurementType: '外购', lossRate: 0.02, remark: ''
})
const form = reactive(emptyForm())
const formRef = ref()
const dialog = reactive({ visible: false, editing: false, saving: false })
const required = (msg) => [{ required: true, message: msg, trigger: 'blur' }]
const rules = {
  materialCode: [...required('请输入物料编码'), { pattern: /^(M\d{2}|G|F)-\d{3}$/, message: '格式：类别码-3位流水号', trigger: 'blur' }],
  materialGroup: required('请输入类别码'),
  groupName: required('请输入物料类别'),
  materialName: required('请输入物料名称'),
  baseUom: required('请输入计量单位'),
  procurementType: required('请选择供应方式'),
  lossRate: required('请输入损耗率')
}

async function load() {
  loading.value = true
  try {
    const page = await pageMaterials(query)
    rows.value = page.records
    total.value = page.total
    const codes = page.records.map((r) => r.materialCode)
    const list = codes.length ? await listStocks(codes) : []
    stocks.value = Object.fromEntries(list.map((x) => [x.materialCode, x]))
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  load()
}

function openCreate() {
  Object.assign(form, emptyForm())
  dialog.editing = false
  dialog.visible = true
}

function openEdit(row) {
  Object.assign(form, emptyForm(), row, { lossRate: Number(row.lossRate) })
  dialog.editing = true
  dialog.visible = true
}

async function save() {
  await formRef.value.validate()
  dialog.saving = true
  try {
    if (dialog.editing) {
      await updateMaterial(form.materialCode, form)
    } else {
      await createMaterial(form)
    }
    ElMessage.success('保存成功')
    dialog.visible = false
    load()
  } finally {
    dialog.saving = false
  }
}

async function remove(row) {
  await deleteMaterial(row.materialCode)
  ElMessage.success('删除成功')
  load()
}

function openStock(row) {
  Object.assign(stockDlg, { visible: true, saving: false, row, mode: 'IN', qty: 1, remark: '' })
}

async function saveStock() {
  stockDlg.saving = true
  try {
    const res = await adjustStock(stockDlg.row.materialCode, { mode: stockDlg.mode, qty: stockDlg.qty, remark: stockDlg.remark || null })
    stocks.value = { ...stocks.value, [res.materialCode]: res }
    ElMessage.success(`${res.materialCode} 当前库存 ${Number(res.stockQty)} ${stockDlg.row.baseUom}`)
    if (res.downgradedOrders?.length) {
      ElMessage.warning({
        message: `库存不足，以下已齐套工单已自动降级为缺料，需重新入库并齐套校验后才能排产：${res.downgradedOrders.join('、')}`,
        duration: 6000
      })
    }
    stockDlg.visible = false
  } finally {
    stockDlg.saving = false
  }
}

onMounted(load)
</script>

<style scoped>
.zero { color: #f56c6c; }
.muted { color: #909399; font-size: 12px; }
</style>
