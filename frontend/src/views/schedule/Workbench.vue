<template>
  <div>
    <el-card class="page-card">
      <el-steps :active="step" finish-status="success" align-center>
        <el-step title="选择工单" description="已下达且齐套" />
        <el-step title="策略参数" description="创建排产任务" />
        <el-step title="策略对照" description="HYBRID_EDD_SPT vs FIFO" />
        <el-step title="正式排产" description="资源分配与解释" />
        <el-step title="发布派工" description="生成车间派工单" />
      </el-steps>
    </el-card>

    <!-- 已有任务 -->
    <el-card class="page-card">
      <template #header>
        <div class="card-head">
          <span>排产任务</span>
          <div>
            <el-button size="small" icon="Refresh" @click="loadTasks">刷新</el-button>
            <el-button v-perm="'schedule:run'" size="small" type="primary" icon="Plus" @click="resetFlow">新建任务</el-button>
          </div>
        </div>
      </template>
      <el-table :data="tasks" size="small" border max-height="220" highlight-current-row @row-click="pickTask">
        <el-table-column prop="taskNo" label="任务号" min-width="200" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="tagOf(TASK_STATUS, row.status).type">{{ tagOf(TASK_STATUS, row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="工单" width="120">
          <template #default="{ row }">{{ row.workOrderIds?.length || 0 }} 张</template>
        </el-table-column>
        <el-table-column label="计划窗口" min-width="260">
          <template #default="{ row }">{{ fmtTime(row.planStartTime) }} ~ {{ fmtTime(row.planEndTime) }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
      </el-table>
      <div class="muted">点击一行可继续该任务：待执行任务可做策略对照和正式排产，已排产任务可查看结果并发布派工。</div>
    </el-card>

    <!-- 1 + 2：选工单、配参数 -->
    <el-card v-if="!task" class="page-card">
      <template #header>① 选择工单 &nbsp;② 配置策略参数</template>
      <el-table
        ref="orderTable"
        :data="orders"
        border
        stripe
        size="small"
        max-height="420"
        row-key="id"
        @selection-change="(rows) => (selected = rows)"
        @expand-change="(row) => loadRoute(row.id)"
      >
        <el-table-column type="selection" width="45" :selectable="(r) => r.schedulable === true" />
        <el-table-column type="expand" width="36">
          <template #default="{ row }">
            <div class="route-box" v-loading="!routes[row.id]">
              <template v-if="routes[row.id]">
                <el-empty v-if="!routes[row.id].steps.length" description="该工单尚未维护工序" :image-size="60" />
                <template v-else>
                  <el-steps :active="routes[row.id].steps.filter((s) => s.status === 'COMPLETED').length" finish-status="success" simple class="route-steps">
                    <el-step v-for="st in routes[row.id].steps" :key="st.id" :title="`${st.sequenceNo}. ${st.operationName}`" />
                  </el-steps>
                  <el-table :data="routes[row.id].steps" size="small" border class="route-table">
                    <el-table-column prop="sequenceNo" label="序号" width="60" align="center" />
                    <el-table-column label="工序" width="170">
                      <template #default="{ row: st }">{{ st.operationName }}（{{ st.operationCode }}）</template>
                    </el-table-column>
                    <el-table-column label="单件工时(分)" width="110" align="right">
                      <template #default="{ row: st }">{{ Number(st.unitMinutes) }}</template>
                    </el-table-column>
                    <el-table-column label="整批工时(分)" width="110" align="right">
                      <template #default="{ row: st }">{{ Number(st.batchMinutes) }}</template>
                    </el-table-column>
                    <el-table-column label="前驱工序" width="120">
                      <template #default="{ row: st }">{{ st.predecessorName || '—（首道）' }}</template>
                    </el-table-column>
                    <el-table-column label="排产/派工状态" min-width="150">
                      <template #default="{ row: st }">
                        <el-tag :type="tagOf(OPERATION_STATUS, st.status).type" size="small">{{ tagOf(OPERATION_STATUS, st.status).label }}</el-tag>
                        <span v-if="st.dispatchNo" class="muted-inline">{{ st.dispatchNo }}</span>
                      </template>
                    </el-table-column>
                  </el-table>
                </template>
              </template>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="orderNo" label="工单号" width="150" />
        <el-table-column prop="productName" label="产品" min-width="120" />
        <el-table-column label="工艺路线摘要" width="170">
          <template #default="{ row }">
            <span v-if="routes[row.id]">{{ routeSummary(routes[row.id]) }}</span>
            <span v-else class="muted-inline">加载中…</span>
          </template>
        </el-table-column>
        <el-table-column prop="quantity" label="数量" width="70" align="right" />
        <el-table-column prop="priority" label="优先级" width="70" align="center" />
        <el-table-column label="交期" width="150">
          <template #default="{ row }">{{ fmtTime(row.dueDate) }}</template>
        </el-table-column>
        <el-table-column label="可排产" width="140">
          <template #default="{ row }">
            <el-tag v-if="row.schedulable" type="success" size="small">可选</el-tag>
            <el-tooltip v-else :disabled="!row.reservedTaskNo" :content="`占用任务：${row.reservedTaskNo}`" placement="top">
              <el-tag :type="tagOf(UNSCHEDULABLE_REASON, row.unschedulableReason).type" size="small">
                {{ tagOf(UNSCHEDULABLE_REASON, row.unschedulableReason).label }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>

      <el-form :model="form" label-width="130px" class="param-form">
        <el-form-item label="计划窗口" required>
          <el-date-picker v-model="form.window" type="datetimerange" start-placeholder="开始" end-placeholder="结束" />
        </el-form-item>
        <el-form-item label="策略">
          <el-tag>HYBRID_EDD_SPT</el-tag>
          <span class="muted">&nbsp;优先级优先 → 交期最早（EDD）→ 工时最短（SPT）；对照基线为 FIFO</span>
        </el-form-item>
        <el-form-item label="换型惩罚（分钟）">
          <el-input-number v-model="form.setupPenaltyMinutes" :min="0" :max="480" />
        </el-form-item>
        <el-form-item label="均衡负载">
          <el-switch v-model="form.balanceLoad" />
        </el-form-item>
        <el-form-item label="减少空闲">
          <el-switch v-model="form.minimizeIdle" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="500" style="width: 420px" placeholder="例如：答辩演示 12 月第一周排产" />
        </el-form-item>
        <el-form-item>
          <el-button v-perm="'schedule:run'" type="primary" :loading="busy" :disabled="!selected.length" @click="submitTask">创建排产任务（{{ selected.length }} 张工单）</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 3 + 4 + 5 -->
    <template v-if="task">
      <el-card class="page-card">
        <template #header>
          <div class="card-head">
            <span>当前任务 {{ task.taskNo }} <el-tag size="small" :type="tagOf(TASK_STATUS, task.status).type">{{ tagOf(TASK_STATUS, task.status).label }}</el-tag></span>
            <div>
              <el-button v-perm="'schedule:run'" :disabled="task.status !== 'PENDING'" :loading="busy" @click="runCompare">③ 策略对照</el-button>
              <el-button v-perm="'schedule:run'" type="primary" :disabled="task.status !== 'PENDING'" :loading="busy" @click="runExecute">④ 正式排产</el-button>
              <el-button v-perm="'schedule:run'" type="success" :disabled="task.status !== 'COMPLETED' || published" :loading="busy" @click="runPublish">⑤ 发布派工</el-button>
            </div>
          </div>
        </template>
        <div class="muted">
          工单：{{ (task.workOrderIds || []).map((id) => names.orders[id]?.orderNo || id).join('、') }}；
          窗口 {{ fmtTime(task.planStartTime) }} ~ {{ fmtTime(task.planEndTime) }}
        </div>

        <el-row v-if="comparison" :gutter="16" style="margin-top: 12px">
          <el-col v-for="m in comparison" :key="m.strategy" :md="12">
            <el-card shadow="never" :class="['metric-card', { winner: m.winner }]">
              <div class="metric-title">
                {{ m.strategy }} <el-tag v-if="m.winner" type="success" size="small">推荐</el-tag>
                <el-tag size="small" :type="m.status === 'FEASIBLE' ? 'success' : 'danger'">{{ m.status }}</el-tag>
              </div>
              <el-row>
                <el-col :span="8"><el-statistic title="已排产工序" :value="m.scheduled" :suffix="`/ ${m.total}`" /></el-col>
                <el-col :span="8"><el-statistic title="完工跨度(小时)" :value="m.makespanH" :precision="1" /></el-col>
                <el-col :span="8"><el-statistic title="拖期工单" :value="m.tardyOrders" /></el-col>
              </el-row>
              <el-row style="margin-top: 8px">
                <el-col :span="8"><el-statistic title="总拖期(小时)" :value="m.tardinessH" :precision="1" /></el-col>
                <el-col :span="8"><el-statistic title="平均流程时间(小时)" :value="m.avgFlowH" :precision="1" /></el-col>
                <el-col :span="8"><el-statistic title="计算耗时(ms)" :value="m.computeMs" :precision="2" /></el-col>
              </el-row>
            </el-card>
          </el-col>
        </el-row>
      </el-card>

      <el-card v-if="detailRows.length" class="page-card">
        <template #header>
          <div class="card-head">
            <span>资源分配明细 {{ resultInfo ? `（结果 #${resultInfo.resultId}，${resultInfo.status}）` : '' }}</span>
            <el-radio-group v-model="view" size="small">
              <el-radio-button value="gantt">甘特图</el-radio-button>
              <el-radio-button value="table">明细表</el-radio-button>
            </el-radio-group>
          </div>
        </template>
        <div v-if="view === 'gantt'" class="muted gantt-hint">纵轴为全部设备，色块按工单区分；悬停查看操作工、起止时间与分配理由；红色虚线为工单交期；滚轮/底部滑块可缩放时间轴。</div>
        <GanttChart v-if="view === 'gantt'" :rows="ganttRows" :lanes="ganttLanes" :due-lines="dueLines" />
        <el-table v-else :data="detailRows" border stripe size="small" max-height="460">
          <el-table-column prop="orderNo" label="工单" width="140" />
          <el-table-column prop="operationName" label="工序" width="100" />
          <el-table-column prop="equipmentName" label="设备" width="120" />
          <el-table-column prop="workerName" label="操作工" width="110" />
          <el-table-column label="开始" width="140"><template #default="{ row }">{{ fmtTime(row.startTime) }}</template></el-table-column>
          <el-table-column label="结束" width="140"><template #default="{ row }">{{ fmtTime(row.endTime) }}</template></el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="tagOf(DETAIL_STATUS, row.schedulingStatus).type">{{ tagOf(DETAIL_STATUS, row.schedulingStatus).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="分配理由 / 冲突原因" min-width="300" show-overflow-tooltip>
            <template #default="{ row }">{{ row.allocationReason || row.conflictReason || '-' }}</template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-result
        v-if="published"
        icon="success"
        :title="`已发布，生成 ${published.dispatchCount} 张派工单`"
        :sub-title="`结果 #${published.resultId} 状态 ${published.schedulingStatus}`"
      >
        <template #extra>
          <el-button type="primary" @click="router.push('/shopfloor/dispatch')">前往车间派工与报工台</el-button>
        </template>
      </el-result>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import GanttChart from '@/components/GanttChart.vue'
import {
  listWorkOrders, listTasks, createTask, getTaskInputs, compareStrategies, executeTask, listResults, publishTask
} from '@/api/scheduling'
import { getWorkOrderRouting } from '@/api/closedLoop'
import { DETAIL_STATUS, OPERATION_STATUS, TASK_STATUS, UNSCHEDULABLE_REASON, fmtTime, tagOf, toLocalIso } from '@/utils/dict'

const router = useRouter()
const orders = ref([])
const tasks = ref([])
const selected = ref([])
const task = ref(null)
const busy = ref(false)
const comparison = ref(null)
const details = ref([])
const resultInfo = ref(null)
const published = ref(null)
const view = ref('gantt')
const names = reactive({ orders: {}, operations: {}, equipment: {}, workers: {} })

// 默认窗口与演示班次一致：2026-12-01 08:00 ~ 2026-12-05 17:00
const form = reactive({
  window: [new Date(2026, 11, 1, 8, 0, 0), new Date(2026, 11, 5, 17, 0, 0)],
  setupPenaltyMinutes: 10,
  balanceLoad: true,
  minimizeIdle: true,
  remark: ''
})

const step = computed(() => {
  if (published.value) return 5
  if (resultInfo.value || task.value?.status === 'COMPLETED') return 4
  if (comparison.value) return 3
  if (task.value) return 2
  return selected.value.length ? 1 : 0
})

const index = (list) => Object.fromEntries((list || []).map((x) => [x.id, x]))

const detailRows = computed(() =>
  details.value.map((d) => ({
    ...d,
    orderNo: names.orders[d.workOrderId]?.orderNo || d.workOrderId,
    operationName: names.operations[d.operationId]?.operationName || d.operationId,
    equipmentName: d.equipmentId ? names.equipment[d.equipmentId]?.equipmentName || d.equipmentId : '-',
    workerName: d.workerId ? names.workers[d.workerId]?.workerName || d.workerId : '-'
  }))
)

const ganttRows = computed(() =>
  detailRows.value
    .filter((d) => d.schedulingStatus === 'SCHEDULED' && d.startTime && d.endTime)
    .map((d) => ({
      id: d.id ?? `${d.workOrderId}-${d.operationId}`,
      laneKey: d.equipmentId,
      laneName: d.equipmentName,
      orderNo: d.orderNo,
      operationName: d.operationName,
      workerName: d.workerName,
      start: d.startTime,
      end: d.endTime,
      colorKey: d.workOrderId,
      reason: d.allocationReason
    }))
)

// 纵轴显示任务输入快照中的全部设备（未分到工序的设备也占一行，便于看负载均衡）
const ganttLanes = computed(() =>
  Object.values(names.equipment).map((e) => ({ key: e.id, name: e.equipmentName || e.equipmentCode }))
)

// 本次排产涉及工单的交期红线
const dueLines = computed(() => {
  const ids = new Set(details.value.map((d) => d.workOrderId))
  return [...ids]
    .map((id) => names.orders[id])
    .filter((o) => o?.dueDate)
    .map((o) => ({ label: `${o.orderNo} 交期`, time: o.dueDate }))
})

function metrics(run, orderList, planStart) {
  const rows = run.details || []
  const scheduled = rows.filter((r) => r.schedulingStatus === 'SCHEDULED' && r.endTime)
  const start = new Date(planStart).getTime()
  const h = (ms) => Math.max(ms, 0) / 3600000
  const ends = scheduled.map((r) => new Date(r.endTime).getTime())
  let tardyOrders = 0
  let tardiness = 0
  let flow = 0
  let finished = 0
  for (const o of orderList) {
    const own = rows.filter((r) => r.workOrderId === o.id)
    if (!own.length || own.some((r) => r.schedulingStatus !== 'SCHEDULED')) {
      tardyOrders++
      continue
    }
    const done = Math.max(...own.map((r) => new Date(r.endTime).getTime()))
    const due = new Date(o.dueDate).getTime()
    if (done > due) {
      tardyOrders++
      tardiness += h(done - due)
    }
    flow += h(done - start)
    finished++
  }
  return {
    strategy: run.strategy,
    status: run.schedulingStatus,
    total: rows.length,
    scheduled: scheduled.length,
    makespanH: ends.length ? h(Math.max(...ends) - start) : 0,
    tardyOrders,
    tardinessH: tardiness,
    avgFlowH: finished ? flow / finished : 0,
    computeMs: (run.computeNanos || 0) / 1e6
  }
}

// 工艺路线：工单表格的「工艺路线摘要」列与行展开明细（展开时刷新排产/派工状态）
const routes = reactive({})
async function loadRoute(id) {
  try {
    routes[id] = await getWorkOrderRouting(id)
  } catch {
    routes[id] = { steps: [] }
  }
}
const routeSummary = (r) => r.steps.length
  ? `${r.steps.length}道工序 · 共${Number(r.steps.reduce((sum, s) => sum + Number(s.batchMinutes), 0).toFixed(1))}分钟`
  : '未维护工序'

async function loadOrders() {
  orders.value = await listWorkOrders()
  await Promise.all(orders.value.map((o) => loadRoute(o.id)))
}

async function loadTasks() {
  tasks.value = await listTasks({ limit: 50, offset: 0 })
}

async function loadNames(taskId) {
  const input = await getTaskInputs(taskId)
  names.orders = index(input.workOrders)
  names.operations = index(input.operations)
  names.equipment = index(input.equipment)
  names.workers = index(input.workers)
  task.value = input.task
}

function resetFlow() {
  task.value = null
  comparison.value = null
  details.value = []
  resultInfo.value = null
  published.value = null
  selected.value = []
  loadOrders()
}

async function pickTask(row) {
  resetFlow()
  busy.value = true
  try {
    await loadNames(row.id)
    if (row.status === 'COMPLETED') {
      details.value = await listResults(row.id)
    }
  } finally {
    busy.value = false
  }
}

async function submitTask() {
  if (!form.window?.[0] || !form.window?.[1]) {
    ElMessage.warning('请选择计划窗口')
    return
  }
  busy.value = true
  try {
    const created = await createTask({
      workOrderIds: selected.value.map((o) => o.id),
      planStartTime: toLocalIso(form.window[0]),
      planEndTime: toLocalIso(form.window[1]),
      strategyType: 'HYBRID_EDD_SPT',
      strategyParams: {
        priorityFirst: true,
        dueDateToleranceMinutes: 0,
        setupPenaltyMinutes: form.setupPenaltyMinutes,
        balanceLoad: form.balanceLoad,
        minimizeIdle: form.minimizeIdle
      },
      remark: form.remark || null
    })
    ElMessage.success(`已创建任务 ${created.taskNo}`)
    await loadNames(created.id)
    loadTasks()
  } finally {
    busy.value = false
  }
}

async function runCompare() {
  busy.value = true
  try {
    const res = await compareStrategies(task.value.id)
    const orderList = res.input?.orders || Object.values(names.orders)
    const a = metrics(res.recommended, orderList, task.value.planStartTime)
    const b = metrics(res.baseline, orderList, task.value.planStartTime)
    // 先比可排工序数，再比拖期，再比完工跨度
    const score = (m) => [-m.scheduled, m.tardyOrders, m.tardinessH, m.makespanH]
    a.winner = cmp(score(a), score(b)) <= 0
    b.winner = !a.winner
    comparison.value = [a, b]
    details.value = res.recommended.details
  } finally {
    busy.value = false
  }
}

function cmp(x, y) {
  for (let i = 0; i < x.length; i++) {
    if (Math.abs(x[i] - y[i]) > 1e-9) return x[i] < y[i] ? -1 : 1
  }
  return 0
}

async function runExecute() {
  busy.value = true
  try {
    const res = await executeTask(task.value.id)
    resultInfo.value = { resultId: res.resultId, status: res.result.schedulingStatus }
    details.value = res.result.details
    task.value = { ...task.value, status: res.taskStatus }
    if (res.result.schedulingStatus === 'FEASIBLE') ElMessage.success('排产完成：方案可行，可以发布派工')
    else ElMessage.warning('排产完成，但存在未排产工序（INFEASIBLE），不能发布')
    loadTasks()
  } finally {
    busy.value = false
  }
}

async function runPublish() {
  busy.value = true
  try {
    published.value = await publishTask(task.value.id)
    ElMessage.success(`发布成功，生成 ${published.value.dispatchCount} 张派工单`)
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  loadOrders()
  loadTasks()
})
</script>

<style scoped>
.card-head { display: flex; justify-content: space-between; align-items: center; }
.muted { color: #909399; font-size: 12px; margin-top: 8px; }
.param-form { margin-top: 16px; }
.metric-card { border: 1px solid #ebeef5; }
.metric-card.winner { border-color: #67c23a; box-shadow: 0 0 0 1px #67c23a inset; }
.gantt-hint { margin: 0 0 8px; }
.route-box { padding: 8px 16px 12px 56px; min-height: 60px; }
.route-steps { margin-bottom: 10px; }
.route-table { max-width: 900px; }
.muted-inline { color: #909399; font-size: 12px; margin-left: 6px; }
.metric-title { font-weight: 600; margin-bottom: 12px; display: flex; gap: 8px; align-items: center; }
</style>
