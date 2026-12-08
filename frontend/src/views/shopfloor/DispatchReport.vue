<template>
  <el-card>
    <el-tabs v-model="tab" @tab-change="onTab">
      <!-- 派工单 -->
      <el-tab-pane label="车间派工单" name="dispatch">
        <div class="toolbar">
          <el-select v-model="query.status" placeholder="派工状态" clearable style="width: 130px" @change="loadDispatches">
            <el-option v-for="(v, k) in DISPATCH_STATUS" :key="k" :label="v.label" :value="k" />
          </el-select>
          <el-select v-model="query.workerId" placeholder="操作工" clearable filterable style="width: 160px" @change="loadDispatches">
            <el-option v-for="w in workers" :key="w.id" :label="`${w.workerName}（${w.workerCode}）`" :value="w.id" />
          </el-select>
          <el-input v-model.number="query.taskId" placeholder="排产任务 ID" clearable style="width: 140px" @change="loadDispatches" />
          <el-button icon="Refresh" @click="loadDispatches">刷新</el-button>
        </div>
        <el-table v-loading="loading" :data="dispatches" border stripe size="small">
          <el-table-column prop="dispatchNo" label="派工单号" width="120" />
          <el-table-column prop="orderNo" label="工单" width="140" />
          <el-table-column prop="productName" label="产品" min-width="110" />
          <el-table-column label="工序" width="100">
            <template #default="{ row }">{{ row.sequenceNo }}. {{ row.operationName }}</template>
          </el-table-column>
          <el-table-column prop="equipmentName" label="设备" width="110" />
          <el-table-column prop="workerName" label="操作工" width="100" />
          <el-table-column prop="dispatchQty" label="数量" width="70" align="right" />
          <el-table-column label="计划时间" width="200">
            <template #default="{ row }">{{ fmtTime(row.planStartTime) }} ~ {{ fmtTime(row.planEndTime).slice(11) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="tagOf(DISPATCH_STATUS, row.status).type">{{ tagOf(DISPATCH_STATUS, row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="100" show-overflow-tooltip />
          <el-table-column label="操作" width="230" fixed="right">
            <template #default="{ row }">
              <el-button
                v-for="next in DISPATCH_NEXT[row.status]"
                :key="next"
                link
                :type="next === 'CANCELLED' ? 'danger' : 'primary'"
                @click="move(row, next)"
              >{{ ACTION_LABEL[next] }}</el-button>
              <el-button link type="success" :disabled="!['DISPATCHED', 'IN_PROGRESS'].includes(row.status)" @click="openReport(row)">报工</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- 报工审核 -->
      <el-tab-pane label="报工记录与审核" name="report">
        <el-alert
          v-if="reportApiMissing"
          type="warning"
          show-icon
          :closable="false"
          title="报工后端接口尚未上线"
          description="页面已按 docs/接口约定-报工与薪资.md 开发，后端合并后自动可用。"
          style="margin-bottom: 12px"
        />
        <div class="toolbar">
          <el-radio-group v-model="reportQuery.auditStatus" size="small" @change="loadReports">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button v-for="(v, k) in AUDIT_STATUS" :key="k" :value="k">{{ v.label }}</el-radio-button>
          </el-radio-group>
          <el-button icon="Refresh" size="small" @click="loadReports">刷新</el-button>
        </div>
        <el-table v-loading="loading" :data="reports" border stripe size="small">
          <el-table-column prop="reportNo" label="报工单号" width="120" />
          <el-table-column prop="dispatchNo" label="派工单" width="110" />
          <el-table-column prop="orderNo" label="工单" width="130" />
          <el-table-column prop="operationName" label="工序" width="80" />
          <el-table-column prop="workerName" label="操作工" width="100" />
          <el-table-column label="实际时间" width="200">
            <template #default="{ row }">{{ fmtTime(row.actualStartTime) }} ~ {{ fmtTime(row.actualEndTime).slice(11) }}</template>
          </el-table-column>
          <el-table-column prop="actualWorkHours" label="工时" width="70" align="right" />
          <el-table-column label="总数/合格/次品" width="130" align="center">
            <template #default="{ row }">{{ row.reportQty }} / {{ row.qualifiedQty }} / <span class="danger">{{ row.defectQty }}</span></template>
          </el-table-column>
          <el-table-column label="异常" width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tag v-if="row.abnormalFlag" type="danger" size="small">异常</el-tag>
              {{ row.abnormalDesc || '' }}
            </template>
          </el-table-column>
          <el-table-column label="审核" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="tagOf(AUDIT_STATUS, row.auditStatus).type">{{ tagOf(AUDIT_STATUS, row.auditStatus).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="审核人 / 意见" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">{{ row.auditedBy || '' }} {{ row.auditComment || '' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" :disabled="row.auditStatus !== 'PENDING'" @click="openAudit(row)">审核</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 报工表单 -->
    <el-dialog v-model="reportDlg.visible" title="操作工报工" width="560px">
      <el-descriptions v-if="reportDlg.dispatch" :column="2" size="small" border style="margin-bottom: 12px">
        <el-descriptions-item label="派工单">{{ reportDlg.dispatch.dispatchNo }}</el-descriptions-item>
        <el-descriptions-item label="操作工">{{ reportDlg.dispatch.workerName }}</el-descriptions-item>
        <el-descriptions-item label="工单">{{ reportDlg.dispatch.orderNo }}</el-descriptions-item>
        <el-descriptions-item label="工序">{{ reportDlg.dispatch.operationName }}</el-descriptions-item>
      </el-descriptions>
      <el-form ref="reportForm" :model="reportDlg.form" :rules="reportRules" label-width="110px">
        <el-form-item label="开工时间" prop="start">
          <el-date-picker v-model="reportDlg.form.start" type="datetime" @change="autoHours" />
        </el-form-item>
        <el-form-item label="完工时间" prop="end">
          <el-date-picker v-model="reportDlg.form.end" type="datetime" @change="autoHours" />
        </el-form-item>
        <el-form-item label="实际工时(小时)" prop="hours">
          <el-input-number v-model="reportDlg.form.hours" :min="0.01" :step="0.5" :precision="2" />
        </el-form-item>
        <el-form-item label="报工总数" prop="reportQty">
          <el-input-number v-model="reportDlg.form.reportQty" :min="1" @change="syncDefect" />
        </el-form-item>
        <el-form-item label="合格数" prop="qualifiedQty">
          <el-input-number v-model="reportDlg.form.qualifiedQty" :min="0" :max="reportDlg.form.reportQty" @change="syncDefect" />
        </el-form-item>
        <el-form-item label="次品数">
          <el-input-number :model-value="reportDlg.form.reportQty - reportDlg.form.qualifiedQty" disabled />
          <span class="muted">&nbsp;= 总数 − 合格数</span>
        </el-form-item>
        <el-form-item label="异常">
          <el-switch v-model="reportDlg.form.abnormalFlag" active-text="有异常" />
        </el-form-item>
        <el-form-item v-if="reportDlg.form.abnormalFlag" label="异常说明" prop="abnormalDesc">
          <el-input v-model="reportDlg.form.abnormalDesc" type="textarea" maxlength="500" placeholder="例如：设备停机 20 分钟、来料不良" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reportDlg.visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveReport">提交报工</el-button>
      </template>
    </el-dialog>

    <!-- 审核弹窗 -->
    <el-dialog v-model="auditDlg.visible" title="班组长审核" width="480px">
      <el-descriptions v-if="auditDlg.report" :column="2" size="small" border style="margin-bottom: 12px">
        <el-descriptions-item label="报工单">{{ auditDlg.report.reportNo }}</el-descriptions-item>
        <el-descriptions-item label="操作工">{{ auditDlg.report.workerName }}</el-descriptions-item>
        <el-descriptions-item label="合格/次品">{{ auditDlg.report.qualifiedQty }} / {{ auditDlg.report.defectQty }}</el-descriptions-item>
        <el-descriptions-item label="工时">{{ auditDlg.report.actualWorkHours }} 小时</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="80px">
        <el-form-item label="审核人"><el-input v-model="auditDlg.auditedBy" maxlength="100" /></el-form-item>
        <el-form-item label="意见"><el-input v-model="auditDlg.comment" type="textarea" maxlength="500" placeholder="驳回时必填" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button type="danger" :loading="saving" @click="audit('REJECTED')">驳回</el-button>
        <el-button type="success" :loading="saving" @click="audit('APPROVED')">通过</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listDispatches, changeDispatchStatus, listReports, submitReport, auditReport } from '@/api/closedLoop'
import { getResources } from '@/api/scheduling'
import { AUDIT_STATUS, DISPATCH_NEXT, DISPATCH_STATUS, fmtTime, hoursBetween, tagOf, toLocalIso } from '@/utils/dict'

const ACTION_LABEL = { DISPATCHED: '下发', IN_PROGRESS: '开工', COMPLETED: '完工', CANCELLED: '取消' }

const tab = ref('dispatch')
const loading = ref(false)
const saving = ref(false)
const workers = ref([])
const dispatches = ref([])
const reports = ref([])
const reportApiMissing = ref(false)
const query = reactive({ status: '', workerId: null, taskId: null })
const reportQuery = reactive({ auditStatus: 'PENDING' })
const reportForm = ref()

const reportDlg = reactive({ visible: false, dispatch: null, form: {} })
const auditDlg = reactive({ visible: false, report: null, auditedBy: '班组长', comment: '' })

const reportRules = {
  start: [{ required: true, message: '请选择开工时间' }],
  end: [
    { required: true, message: '请选择完工时间' },
    { validator: (_, v, cb) => (v && reportDlg.form.start && v <= reportDlg.form.start ? cb(new Error('完工须晚于开工')) : cb()) }
  ],
  hours: [{ required: true, message: '请填写实际工时' }],
  abnormalDesc: [{ required: true, message: '有异常时必须填写说明' }]
}

const clean = (o) => Object.fromEntries(Object.entries(o).filter(([, v]) => v !== '' && v !== null && v !== undefined))

async function loadDispatches() {
  loading.value = true
  try {
    dispatches.value = await listDispatches(clean({ ...query, limit: 200, offset: 0 }))
  } finally {
    loading.value = false
  }
}

async function loadReports() {
  loading.value = true
  try {
    reports.value = await listReports(clean({ ...reportQuery, limit: 200, offset: 0 }), { silent: true })
    reportApiMissing.value = false
  } catch (e) {
    if (e.httpStatus === 404) reportApiMissing.value = true
    else ElMessage.error(e.message)
    reports.value = []
  } finally {
    loading.value = false
  }
}

function onTab(name) {
  if (name === 'report') loadReports()
  else loadDispatches()
}

async function move(row, next) {
  let remark
  if (next === 'CANCELLED') {
    const res = await ElMessageBox.prompt(`取消派工单 ${row.dispatchNo}，请填写原因`, '取消派工', {
      inputPlaceholder: '例如：设备故障'
    }).catch(() => null)
    if (!res) return
    remark = res.value
  }
  await changeDispatchStatus(row.id, next, remark)
  ElMessage.success(`${row.dispatchNo} → ${DISPATCH_STATUS[next].label}`)
  loadDispatches()
}

function openReport(row) {
  reportDlg.dispatch = row
  reportDlg.form = {
    start: new Date(row.planStartTime),
    end: new Date(row.planEndTime),
    hours: hoursBetween(row.planStartTime, row.planEndTime),
    reportQty: row.dispatchQty,
    qualifiedQty: row.dispatchQty,
    abnormalFlag: false,
    abnormalDesc: ''
  }
  reportDlg.visible = true
}

function autoHours() {
  const f = reportDlg.form
  if (f.start && f.end && f.end > f.start) f.hours = hoursBetween(f.start, f.end)
}

function syncDefect() {
  const f = reportDlg.form
  if (f.qualifiedQty > f.reportQty) f.qualifiedQty = f.reportQty
}

async function saveReport() {
  await reportForm.value.validate()
  const f = reportDlg.form
  saving.value = true
  try {
    await submitReport({
      workDispatchId: reportDlg.dispatch.id,
      actualStartTime: toLocalIso(f.start),
      actualEndTime: toLocalIso(f.end),
      actualWorkHours: f.hours,
      reportQty: f.reportQty,
      qualifiedQty: f.qualifiedQty,
      defectQty: f.reportQty - f.qualifiedQty,
      abnormalFlag: f.abnormalFlag,
      abnormalDesc: f.abnormalFlag ? f.abnormalDesc : null
    })
    ElMessage.success('报工已提交，等待班组长审核')
    reportDlg.visible = false
    loadDispatches()
  } finally {
    saving.value = false
  }
}

function openAudit(row) {
  Object.assign(auditDlg, { visible: true, report: row, comment: '' })
}

async function audit(result) {
  if (result === 'REJECTED' && !auditDlg.comment.trim()) {
    ElMessage.warning('驳回时请填写审核意见')
    return
  }
  saving.value = true
  try {
    await auditReport(auditDlg.report.id, {
      auditStatus: result,
      auditedBy: auditDlg.auditedBy,
      auditComment: auditDlg.comment || null
    })
    ElMessage.success(result === 'APPROVED' ? '已通过' : '已驳回')
    auditDlg.visible = false
    loadReports()
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  loadDispatches()
  workers.value = (await getResources()).workers
})
</script>

<style scoped>
.muted { color: #909399; font-size: 12px; }
.danger { color: #f56c6c; }
</style>
