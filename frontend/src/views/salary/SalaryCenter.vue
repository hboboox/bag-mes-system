<template>
  <el-card>
    <el-tabs v-model="tab" @tab-change="onTab">
      <!-- 规则 -->
      <el-tab-pane v-if="can('salary:rule')" label="薪资规则" name="rules">
        <div class="toolbar">
          <el-select v-model="ruleQuery.enabled" placeholder="启用状态" clearable style="width: 120px" @change="loadRules">
            <el-option label="启用" :value="true" />
            <el-option label="停用" :value="false" />
          </el-select>
          <el-select v-model="ruleQuery.operationCode" placeholder="适用工序" clearable style="width: 130px" @change="loadRules">
            <el-option v-for="c in OPERATION_CODES" :key="c" :label="c" :value="c" />
          </el-select>
          <el-button icon="Refresh" @click="loadRules">刷新</el-button>
          <el-button type="primary" icon="Plus" @click="openRule()">新增规则 / 新版本</el-button>
        </div>
        <el-table v-loading="loading" :data="rules" border stripe size="small">
          <el-table-column prop="ruleCode" label="规则编码" width="120" />
          <el-table-column prop="ruleName" label="名称" min-width="120" />
          <el-table-column prop="versionNo" label="版本" width="60" align="center" />
          <el-table-column label="模式" width="70">
            <template #default="{ row }">
              <el-tag size="small" :type="tagOf(PAY_MODE, row.payMode).type">{{ tagOf(PAY_MODE, row.payMode).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="适用工序" width="90">
            <template #default="{ row }">{{ row.operationCode || '通用' }}</template>
          </el-table-column>
          <el-table-column label="计件单价" width="90" align="right">
            <template #default="{ row }">{{ row.piecePrice ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="计时费率" width="90" align="right">
            <template #default="{ row }">{{ row.hourlyRate ?? '-' }}</template>
          </el-table-column>
          <el-table-column prop="defectDeductPrice" label="次品扣款" width="90" align="right" />
          <el-table-column label="生效时间" width="140">
            <template #default="{ row }">{{ fmtTime(row.effectiveFrom) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button v-if="!row.enabled" link type="success" @click="toggle(row, true)">启用此版本</el-button>
              <el-button v-else link type="warning" @click="toggle(row, false)">停用</el-button>
              <el-button link type="primary" @click="openRule(row)">调价(新版本)</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="muted">规则按版本管理：调价时新增版本并启用，同一编码同时只有一个启用版本（数据库唯一约束），历史结算继续指向旧版本。</div>
      </el-tab-pane>

      <!-- 核算 -->
      <el-tab-pane label="薪资核算与明细" name="settle">
        <div class="toolbar">
          <el-date-picker v-model="period" type="month" value-format="YYYY-MM" placeholder="核算周期" style="width: 140px" />
          <el-button v-perm="'salary:calc'" type="primary" icon="Money" :loading="saving" :disabled="!period" @click="calculate">一键核算</el-button>
          <el-select v-model="settleQuery.workerId" :disabled="!!ownWorkerId()" placeholder="员工" clearable filterable style="width: 160px" @change="loadSettlements">
            <el-option v-for="w in workers" :key="w.id" :label="`${w.workerName}（${w.workerCode}）`" :value="w.id" />
          </el-select>
          <el-button icon="Search" @click="loadSettlements">查询</el-button>
        </div>

        <el-alert
          v-if="lastRun"
          type="success"
          :closable="false"
          show-icon
          :title="`${lastRun.settlePeriod} 核算完成：结算 ${lastRun.settledCount} 张报工单，跳过 ${lastRun.skippedCount} 张，合计 ${fmtMoney(lastRun.totalAmount)} 元`"
          :description="(lastRun.skipped || []).map((s) => `报工 #${s.productionReportId}：${s.reason}`).join('；')"
          style="margin-bottom: 12px"
        />

        <el-row :gutter="12" class="page-card">
          <el-col :md="6"><el-statistic title="结算员工数" :value="summary.length" /></el-col>
          <el-col :md="6"><el-statistic title="计件合计(元)" :value="total('pieceAmount')" :precision="2" /></el-col>
          <el-col :md="6"><el-statistic title="计时合计(元)" :value="total('timeAmount')" :precision="2" /></el-col>
          <el-col :md="6"><el-statistic title="实发合计(元)" :value="total('totalAmount')" :precision="2" /></el-col>
        </el-row>

        <el-divider content-position="left">按员工汇总</el-divider>
        <el-table :data="summary" border size="small" show-summary :summary-method="sumRow">
          <el-table-column prop="workerName" label="员工" width="140" />
          <el-table-column prop="workerCode" label="工号" width="150" />
          <el-table-column prop="count" label="报工单数" width="90" align="right" />
          <el-table-column prop="pieceAmount" label="计件" align="right" :formatter="money" />
          <el-table-column prop="timeAmount" label="计时" align="right" :formatter="money" />
          <el-table-column prop="deductAmount" label="扣款" align="right" :formatter="money" />
          <el-table-column prop="totalAmount" label="实发" align="right" :formatter="money" />
        </el-table>

        <el-divider content-position="left">结算明细</el-divider>
        <el-table v-loading="loading" :data="settlements" border stripe size="small" max-height="420">
          <el-table-column prop="settlePeriod" label="周期" width="80" />
          <el-table-column prop="workerName" label="员工" width="100" />
          <el-table-column prop="reportNo" label="报工单" width="110" show-overflow-tooltip />
          <el-table-column prop="orderNo" label="工单" width="130" />
          <el-table-column prop="operationName" label="工序" width="80" />
          <el-table-column label="规则" width="140">
            <template #default="{ row }">{{ row.ruleCode }} v{{ row.versionNo }} {{ tagOf(PAY_MODE, row.payMode).label }}</template>
          </el-table-column>
          <el-table-column label="合格/次品/工时" width="130" align="center">
            <template #default="{ row }">{{ row.qualifiedQty }} / {{ row.defectQty }} / {{ row.actualWorkHours }}</template>
          </el-table-column>
          <el-table-column prop="pieceAmount" label="计件" width="90" align="right" :formatter="money" />
          <el-table-column prop="timeAmount" label="计时" width="90" align="right" :formatter="money" />
          <el-table-column prop="deductAmount" label="扣款" width="80" align="right" :formatter="money" />
          <el-table-column prop="totalAmount" label="实发" width="90" align="right" :formatter="money" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="tagOf(SETTLEMENT_STATUS, row.status).type">{{ tagOf(SETTLEMENT_STATUS, row.status).label }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 规则表单 -->
    <el-dialog v-model="ruleDlg.visible" :title="ruleDlg.base ? `为 ${ruleDlg.base.ruleCode} 新增版本` : '新增薪资规则'" width="520px">
      <el-form ref="ruleForm" :model="ruleDlg.form" :rules="ruleRules" label-width="110px">
        <el-form-item label="规则编码" prop="ruleCode">
          <el-input v-model="ruleDlg.form.ruleCode" :disabled="!!ruleDlg.base" maxlength="50" placeholder="例如 R-SEW" />
        </el-form-item>
        <el-form-item label="规则名称" prop="ruleName"><el-input v-model="ruleDlg.form.ruleName" maxlength="100" /></el-form-item>
        <el-form-item label="计薪模式" prop="payMode">
          <el-radio-group v-model="ruleDlg.form.payMode">
            <el-radio-button v-for="(v, k) in PAY_MODE" :key="k" :value="k">{{ v.label }}</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="适用工序">
          <el-select v-model="ruleDlg.form.operationCode" clearable placeholder="不选 = 通用" style="width: 160px">
            <el-option v-for="c in OPERATION_CODES" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="ruleDlg.form.payMode !== 'TIME'" label="计件单价(元)" prop="piecePrice">
          <el-input-number v-model="ruleDlg.form.piecePrice" :min="0" :precision="4" :step="0.1" />
        </el-form-item>
        <el-form-item v-if="ruleDlg.form.payMode !== 'PIECE'" label="计时费率(元/h)" prop="hourlyRate">
          <el-input-number v-model="ruleDlg.form.hourlyRate" :min="0" :precision="2" :step="1" />
        </el-form-item>
        <el-form-item label="次品扣款(元/件)">
          <el-input-number v-model="ruleDlg.form.defectDeductPrice" :min="0" :precision="4" :step="0.1" />
        </el-form-item>
        <el-form-item label="生效时间" prop="effectiveFrom">
          <el-date-picker v-model="ruleDlg.form.effectiveFrom" type="datetime" />
        </el-form-item>
        <el-form-item label="保存后启用">
          <el-switch v-model="ruleDlg.enableAfter" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveRule">保存</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { can, ownWorkerId } from '@/role'
import { ElMessage } from 'element-plus'
import {
  listSalaryRules, createSalaryRule, enableSalaryRule, disableSalaryRule, calculateSalary, listSettlements
} from '@/api/closedLoop'
import { getResources } from '@/api/scheduling'
import { OPERATION_CODES, PAY_MODE, SETTLEMENT_STATUS, fmtMoney, fmtTime, tagOf, toLocalIso } from '@/utils/dict'

const tab = ref(can('salary:rule') ? 'rules' : 'settle')
const loading = ref(false)
const saving = ref(false)
const rules = ref([])
const settlements = ref([])
const workerTotals = ref([])
const workers = ref([])
const lastRun = ref(null)
const period = ref(localMonth())
const ruleQuery = reactive({ enabled: null, operationCode: '' })
const settleQuery = reactive({ workerId: ownWorkerId() })
const ruleForm = ref()
const ruleDlg = reactive({ visible: false, base: null, enableAfter: true, form: {} })

const ruleRules = {
  ruleCode: [{ required: true, message: '必填' }, { pattern: /^[A-Za-z0-9_-]{1,50}$/, message: '字母数字下划线短横线' }],
  ruleName: [{ required: true, message: '必填' }],
  payMode: [{ required: true, message: '必选' }],
  piecePrice: [{ required: true, message: '计件/混合模式必填' }],
  hourlyRate: [{ required: true, message: '计时/混合模式必填' }],
  effectiveFrom: [{ required: true, message: '必填' }]
}

const clean = (o) => Object.fromEntries(Object.entries(o).filter(([, v]) => v !== '' && v !== null && v !== undefined))
const money = (_r, _c, v) => fmtMoney(v)

/** 本地时区的当前月份（toISOString 是 UTC，月初 0~8 点会得到上个月）。 */
function localMonth() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

/** 按员工汇总取后端 workerTotals（覆盖全部匹配记录，不受明细分页 limit 影响），姓名工号从资源接口补齐。 */
const summary = computed(() => {
  const byId = new Map(workers.value.map((w) => [w.id, w]))
  return workerTotals.value.map((t) => ({
    workerId: t.workerId,
    workerName: byId.get(t.workerId)?.workerName ?? `#${t.workerId}`,
    workerCode: byId.get(t.workerId)?.workerCode ?? '',
    count: t.reportCount,
    pieceAmount: Number(t.pieceAmount || 0),
    timeAmount: Number(t.timeAmount || 0),
    deductAmount: Number(t.deductAmount || 0),
    totalAmount: Number(t.totalAmount || 0)
  }))
})

const total = (field) => summary.value.reduce((a, s) => a + s[field], 0)

function sumRow({ columns }) {
  return columns.map((c, i) => {
    if (i === 0) return '合计'
    if (c.property === 'count') return summary.value.reduce((a, s) => a + s.count, 0)
    if (['pieceAmount', 'timeAmount', 'deductAmount', 'totalAmount'].includes(c.property)) return fmtMoney(total(c.property))
    return ''
  })
}

async function guarded(fn) {
  loading.value = true
  try {
    await fn()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

const loadRules = () => guarded(async () => {
  rules.value = await listSalaryRules(clean({ ...ruleQuery, limit: 200, offset: 0 }), { silent: true })
})

const loadSettlements = () => guarded(async () => {
  const res = await listSettlements(clean({ settlePeriod: period.value, ...settleQuery, limit: 200, offset: 0 }), { silent: true })
  settlements.value = res.details
  workerTotals.value = res.workerTotals
})

function onTab(name) {
  if (name === 'settle') loadSettlements()
  else loadRules()
}

function openRule(base) {
  ruleDlg.base = base || null
  ruleDlg.enableAfter = true
  ruleDlg.form = base
    ? { ruleCode: base.ruleCode, ruleName: base.ruleName, payMode: base.payMode, operationCode: base.operationCode, piecePrice: base.piecePrice, hourlyRate: base.hourlyRate, defectDeductPrice: base.defectDeductPrice, effectiveFrom: new Date() }
    : { ruleCode: '', ruleName: '', payMode: 'PIECE', operationCode: null, piecePrice: 1, hourlyRate: null, defectDeductPrice: 0, effectiveFrom: new Date() }
  ruleDlg.visible = true
}

async function saveRule() {
  await ruleForm.value.validate()
  const f = ruleDlg.form
  saving.value = true
  try {
    const created = await createSalaryRule({
      ruleCode: f.ruleCode,
      ruleName: f.ruleName,
      payMode: f.payMode,
      operationCode: f.operationCode || null,
      piecePrice: f.payMode === 'TIME' ? null : f.piecePrice,
      hourlyRate: f.payMode === 'PIECE' ? null : f.hourlyRate,
      defectDeductPrice: f.defectDeductPrice || 0,
      effectiveFrom: toLocalIso(f.effectiveFrom)
    })
    if (ruleDlg.enableAfter) await enableSalaryRule(created.id)
    ElMessage.success(`已保存 ${created.ruleCode} v${created.versionNo}${ruleDlg.enableAfter ? '，并已启用' : ''}`)
    ruleDlg.visible = false
    loadRules()
  } finally {
    saving.value = false
  }
}

async function toggle(row, enable) {
  await (enable ? enableSalaryRule(row.id) : disableSalaryRule(row.id))
  ElMessage.success(enable ? `已启用 ${row.ruleCode} v${row.versionNo}，同编码其他版本自动停用` : '已停用')
  loadRules()
}

async function calculate() {
  saving.value = true
  try {
    lastRun.value = await calculateSalary(period.value)
    loadSettlements()
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  if (tab.value === 'rules') loadRules()
  else loadSettlements()
  workers.value = (await getResources()).workers
})
</script>

<style scoped>
.muted { color: #909399; font-size: 12px; margin-top: 8px; }
</style>
