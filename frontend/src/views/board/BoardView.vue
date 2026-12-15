<template>
  <div>
    <el-row :gutter="16">
      <el-col v-for="card in cards" :key="card.title" :xs="12" :md="6">
        <el-card shadow="hover" class="page-card">
          <div class="stat-title">{{ card.title }}</div>
          <div class="stat-value">{{ card.value }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :xs="24" :md="14">
        <el-card shadow="never" class="page-card">
          <template #header>
            <div class="card-head">
              <span>设备负载均衡</span>
              <span class="muted">{{ load.taskNo ? `最近一次正式排产 ${load.taskNo}，按已排产工序时长汇总` : '暂无正式排产结果' }}</span>
            </div>
          </template>
          <EChart :option="loadOption" height="260px" />
        </el-card>
      </el-col>
      <el-col :xs="24" :md="10">
        <el-card shadow="never" class="page-card">
          <template #header>
            <div class="card-head">
              <span>工单齐套与状态分布</span>
              <span class="muted">只有「已下达·齐套」可进入智能排产</span>
            </div>
          </template>
          <EChart :option="statusOption" height="260px" />
        </el-card>
      </el-col>
    </el-row>

    <el-card class="page-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="生产工单" name="orders">
          <div class="toolbar">
            <el-radio-group v-model="orderFilter" size="small">
              <el-radio-button value="ALL">全部</el-radio-button>
              <el-radio-button value="RELEASED">已下达</el-radio-button>
              <el-radio-button value="DRAFT">草稿</el-radio-button>
            </el-radio-group>
            <el-button icon="Refresh" size="small" @click="refreshAll">刷新</el-button>
            <span class="spacer" />
            <el-button v-perm="'workorder:create'" type="primary" icon="Plus" @click="openCreate">新建工单</el-button>
          </div>
          <el-table v-loading="loading.orders" :data="filteredOrders" border stripe>
            <el-table-column prop="orderNo" label="工单号" width="150" />
            <el-table-column prop="productName" label="产品" min-width="120" />
            <el-table-column label="产品编码" width="110">
              <template #default="{ row }">
                <el-tag v-if="row.productCode" type="primary">{{ row.productCode }}</el-tag>
                <span v-else class="muted">未关联</span>
              </template>
            </el-table-column>
            <el-table-column prop="quantity" label="数量" width="80" align="right" />
            <el-table-column prop="priority" label="优先级" width="80" align="center" />
            <el-table-column label="交期" width="150">
              <template #default="{ row }">{{ fmtTime(row.dueDate) }}</template>
            </el-table-column>
            <el-table-column label="齐料" width="80" align="center">
              <template #default="{ row }">
                <el-tag :type="row.materialReady ? 'success' : 'danger'">{{ row.materialReady ? '齐套' : '缺料' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="tagOf(WORK_ORDER_STATUS, row.status).type">{{ tagOf(WORK_ORDER_STATUS, row.status).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" icon="Share" @click="openRouting(row)">工艺路线</el-button>
                <el-button link type="primary" :disabled="!row.productCode" @click="openBom(row)">BOM / 齐套</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="设备资源" name="equipment">
          <el-row :gutter="12">
            <el-col v-for="e in resources.equipment" :key="e.id" :xs="24" :sm="12" :md="8" :lg="6">
              <el-card shadow="never" class="res-card">
                <div class="res-head">
                  <b>{{ e.equipmentName }}</b>
                  <el-tag size="small" :type="tagOf(EQUIPMENT_STATUS, e.status).type">{{ tagOf(EQUIPMENT_STATUS, e.status).label }}</el-tag>
                </div>
                <div class="muted">{{ e.equipmentCode }} · 类型 {{ e.equipmentType }}</div>
                <div class="res-tags">
                  <el-tag v-for="c in e.capabilities" :key="c.operationCode" size="small" effect="plain">
                    {{ c.operationCode }} ×{{ c.speedFactor }}
                  </el-tag>
                  <span v-if="!e.capabilities.length" class="muted">无工序能力</span>
                </div>
              </el-card>
            </el-col>
          </el-row>
        </el-tab-pane>

        <el-tab-pane label="人员资源" name="workers">
          <el-table :data="resources.workers" border stripe>
            <el-table-column prop="workerCode" label="工号" width="160" />
            <el-table-column prop="workerName" label="姓名" width="140" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="tagOf(WORKER_STATUS, row.status).type">{{ tagOf(WORKER_STATUS, row.status).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="技能（有效期）">
              <template #default="{ row }">
                <el-tag v-for="s in row.skills" :key="s.skillCode" size="small" effect="plain" class="gap">
                  {{ s.skillCode }}（至 {{ fmtTime(s.validUntil).slice(0, 10) }}）
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
          <div class="muted" style="margin-top: 8px">班次：{{ resources.shifts.map((s) => `${s.shiftCode} ${fmtTime(s.startTime)}~${fmtTime(s.endTime).slice(11)}`).join('；') }}</div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-drawer v-model="bom.visible" :title="`${bom.order?.orderNo || ''} · ${bom.order?.productCode || ''} BOM 与物料需求`" size="65%">
      <el-alert
        v-if="bom.order"
        :type="bom.order.materialReady ? 'success' : 'warning'"
        :closable="false"
        show-icon
        :title="bom.order.materialReady ? '工单标记为齐套，可参与排产' : '工单标记为缺料，排产时会被拒绝（实验三规则）'"
        :description="`按工单数量 ${bom.order.quantity} 件展开，用量已含各级损耗（ROUND(用量×(1+损耗率), 3) 逐级相乘）`"
      />
      <el-tabs v-model="bom.tab" style="margin-top: 12px">
        <el-tab-pane label="物料需求（叶子物料汇总）" name="req">
          <el-table v-loading="bom.loading" :data="bom.requirements" border stripe max-height="520">
            <el-table-column prop="materialCode" label="物料编码" width="120" />
            <el-table-column prop="materialName" label="物料名称" min-width="160" />
            <el-table-column prop="specification" label="规格" min-width="140" show-overflow-tooltip />
            <el-table-column prop="procurementType" label="来源" width="70" />
            <el-table-column prop="netQty" label="净用量" width="110" align="right" />
            <el-table-column prop="requiredQty" label="含损耗需求" width="110" align="right" />
            <el-table-column prop="baseUom" label="单位" width="70" />
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="齐套校验" name="kitting">
          <div class="toolbar">
            <el-radio-group v-model="bom.mode" size="small" @change="bom.kitting = null">
              <el-radio-button value="ledger">按物料库存台账</el-radio-button>
              <el-radio-button value="manual">手工录入快照</el-radio-button>
            </el-radio-group>
            <template v-if="bom.mode === 'manual'">
              <el-button v-perm="'bom:kitting'" size="small" @click="fillStock(1)">按需求量填充</el-button>
              <el-button v-perm="'bom:kitting'" size="small" @click="fillStock(0)">清零</el-button>
            </template>
            <el-button v-else v-perm="'material:edit'" size="small" icon="Box" @click="goStock">去物料库入库</el-button>
            <el-button v-perm="'bom:kitting'" size="small" type="primary" icon="Finished" :loading="bom.checking" @click="runKitting">执行齐套校验</el-button>
          </div>
          <div class="muted" style="margin-bottom: 8px">
            {{ bom.mode === 'ledger'
              ? '读取「物料主数据 → 入库/调整库存」维护的实际库存（无台账按 0），只核对外购叶子物料；结果回写工单齐套标记，不扣减库存。'
              : '录入外购物料可用库存快照（未填按 0），校验结果会回写工单齐套标记。' }}
          </div>
          <el-alert
            v-if="bom.kitting"
            :type="bom.kitting.kittingPassed ? 'success' : 'error'"
            :closable="false"
            show-icon
            :title="bom.kitting.kittingPassed ? '齐套通过，工单已标记为齐套' : `缺料 ${shortCount} 项，工单已标记为缺料`"
            style="margin-bottom: 8px"
          />
          <el-table v-loading="bom.loading" :data="kittingRows" border stripe max-height="480">
            <el-table-column prop="materialCode" label="物料编码" width="120" />
            <el-table-column prop="materialName" label="物料名称" min-width="160" />
            <el-table-column prop="requiredQty" label="含损耗需求" width="110" align="right" />
            <el-table-column label="可用库存" width="170" align="right">
              <template #default="{ row }">
                <el-input-number v-if="bom.mode === 'manual'" v-model="bom.stock[row.materialCode]" :min="0" :precision="3" size="small" controls-position="right" />
                <span v-else>{{ row.availableQty ?? bom.ledger[row.materialCode] ?? 0 }}</span>
              </template>
            </el-table-column>
            <el-table-column label="缺口" width="110" align="right">
              <template #default="{ row }">
                <span :class="{ danger: Number(row.shortageQty) > 0 }">{{ row.shortageQty ?? '-' }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="baseUom" label="单位" width="70" />
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="BOM 结构树" name="tree">
          <el-table
            v-loading="bom.loading"
            :data="bom.tree"
            row-key="_key"
            :tree-props="{ children: 'children' }"
            default-expand-all
            border
            max-height="520"
          >
            <el-table-column prop="materialCode" label="物料编码" width="200" />
            <el-table-column prop="materialName" label="名称" min-width="160" />
            <el-table-column prop="bomLevel" label="层级" width="70" align="center" />
            <el-table-column prop="qtyPer" label="单位用量" width="100" align="right" />
            <el-table-column prop="lossRate" label="损耗率" width="90" align="right" />
            <el-table-column prop="qtyWithLoss" label="含损耗" width="100" align="right" />
            <el-table-column prop="baseUom" label="单位" width="70" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-drawer>

    <!-- 新建工单 -->
    <el-dialog v-model="create.visible" title="新建生产工单" width="560px">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="提交后自动生成 6 道串行工序（裁剪 → 缝纫 → 粘合 → 装配 → 质检 → 包装），并自动核验当前库存判定齐套状态。"
        style="margin-bottom: 16px"
      />
      <el-form ref="createRef" :model="create.form" :rules="createRules" label-width="96px">
        <el-form-item label="工单号" prop="orderNo">
          <el-input v-model="create.form.orderNo" maxlength="50" placeholder="字母、数字、- 或 _" />
        </el-form-item>
        <el-form-item label="产品编码" prop="productCode">
          <el-select v-model="create.form.productCode" filterable placeholder="选择已维护 BOM 的成品" style="width: 100%" @change="pickProduct">
            <el-option v-for="p in create.products" :key="p.materialCode" :value="p.materialCode" :label="`${p.materialCode} ${p.materialName}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="产品名称" prop="productName">
          <el-input v-model="create.form.productName" maxlength="100" />
        </el-form-item>
        <el-form-item label="数量" prop="quantity">
          <el-input-number v-model="create.form.quantity" :min="1" :max="1000000" />
          <span class="muted" style="margin-left: 8px">件</span>
        </el-form-item>
        <el-form-item label="优先级" prop="priority">
          <el-rate v-model="create.form.priority" :max="5" show-score score-template="{value} 级" />
          <span class="muted" style="margin-left: 8px">5 最高</span>
        </el-form-item>
        <el-form-item label="交期" prop="dueDate">
          <el-date-picker v-model="create.form.dueDate" type="datetime" placeholder="选择交期" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="create.visible = false">取消</el-button>
        <el-button type="primary" :loading="create.saving" @click="submitCreate">创建工单</el-button>
      </template>
    </el-dialog>

    <!-- 工艺路线 -->
    <el-dialog v-model="route.visible" :title="`工艺路线 · ${route.order?.orderNo || ''}`" width="900px">
      <div v-loading="route.loading">
        <div v-if="route.order" class="muted" style="margin-bottom: 12px">
          {{ route.order.productName }}（{{ route.order.productCode || '未关联产品编码' }}）· {{ route.order.quantity }} 件 ·
          串行约束：每道工序必须在前驱工序完成后才能开工，排产时同样按此顺序安排。
        </div>
        <el-alert
          v-if="route.kitting"
          :type="route.kitting.kittingPassed ? 'success' : 'warning'"
          :closable="false"
          show-icon
          style="margin-bottom: 12px"
          :title="route.kitting.kittingPassed ? '建单时已按当前库存自动齐套校验：齐套，可直接进入智能排产' : `建单时已按当前库存自动齐套校验：缺料 ${routeShort.length} 项，入库后重新齐套校验才能排产`"
        >
          <div v-if="!route.kitting.kittingPassed">
            <span v-for="i in routeShort" :key="i.materialCode" style="margin-right: 12px">
              {{ i.materialCode }} {{ i.materialName }} 缺 {{ Number(i.shortageQty) }}
            </span>
          </div>
        </el-alert>
        <el-empty v-if="!route.loading && !route.steps.length" description="该工单尚未维护工序" />
        <el-steps v-else :active="routeActive" finish-status="success" align-center>
          <el-step v-for="st in route.steps" :key="st.id" :status="stepStatus(st.status)">
            <template #title>{{ st.sequenceNo }}. {{ st.operationName }}</template>
            <template #description>
              <div>单件 {{ Number(st.unitMinutes) }} 分</div>
              <div>整批 {{ Number(st.batchMinutes) }} 分</div>
              <el-tag size="small" :type="tagOf(OPERATION_STATUS, st.status).type">{{ tagOf(OPERATION_STATUS, st.status).label }}</el-tag>
            </template>
          </el-step>
        </el-steps>
        <el-table v-if="route.steps.length" :data="route.steps" border size="small" style="margin-top: 16px">
          <el-table-column prop="sequenceNo" label="序号" width="60" align="center" />
          <el-table-column label="工序" width="130">
            <template #default="{ row }">{{ row.operationName }} <span class="muted">{{ row.operationCode }}</span></template>
          </el-table-column>
          <el-table-column label="单件工时(分)" width="110" align="right">
            <template #default="{ row }">{{ Number(row.unitMinutes) }}</template>
          </el-table-column>
          <el-table-column label="整批工时(分)" width="110" align="right">
            <template #default="{ row }">{{ Number(row.batchMinutes) }}</template>
          </el-table-column>
          <el-table-column label="前驱工序" width="110">
            <template #default="{ row }">{{ row.predecessorName || '无（首道）' }}</template>
          </el-table-column>
          <el-table-column prop="requiredSkillCode" label="所需技能" width="100" />
          <el-table-column label="当前状态" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="tagOf(OPERATION_STATUS, row.status).type">{{ tagOf(OPERATION_STATUS, row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="dispatchNo" label="派工单" min-width="120">
            <template #default="{ row }">{{ row.dispatchNo || '-' }}</template>
          </el-table-column>
        </el-table>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listWorkOrders, getResources, listTasks, listResults } from '@/api/scheduling'
import { bomTree, listStocks, pageMaterials } from '@/api/masterData'
import { createWorkOrderWithRouting, getWorkOrderRouting, kittingCheck, workOrderRequirements } from '@/api/closedLoop'
import { ElMessage } from 'element-plus'
import EChart from '@/components/EChart.vue'
import { EQUIPMENT_STATUS, OPERATION_STATUS, WORKER_STATUS, WORK_ORDER_STATUS, fmtTime, tagOf, toLocalIso } from '@/utils/dict'

const router = useRouter()

const tab = ref('orders')
const orderFilter = ref('ALL')
const orders = ref([])
const resources = reactive({ equipment: [], workers: [], shifts: [] })
const loading = reactive({ orders: false })
const bom = reactive({ visible: false, loading: false, checking: false, tab: 'req', mode: 'ledger', order: null, tree: [], requirements: [], stock: {}, ledger: {}, kitting: null })
const load = reactive({ taskNo: '', rows: [] })

// 齐套只核对外购叶子物料（与后端 WorkOrderMaterialsService 一致）
const purchased = computed(() => bom.requirements.filter((r) => r.procurementType === '外购'))
const kittingRows = computed(() => {
  const result = new Map((bom.kitting?.items || []).map((i) => [i.materialCode, i]))
  return purchased.value.map((r) => ({
    ...r,
    availableQty: result.get(r.materialCode)?.availableQty,
    shortageQty: result.get(r.materialCode)?.shortageQty
  }))
})
const shortCount = computed(() => (bom.kitting?.items || []).filter((i) => Number(i.shortageQty) > 0).length)

const filteredOrders = computed(() =>
  orderFilter.value === 'ALL' ? orders.value : orders.value.filter((o) => o.status === orderFilter.value)
)

const cards = computed(() => [
  { title: '工单总数', value: orders.value.length },
  { title: '已下达且齐套', value: orders.value.filter((o) => o.status === 'RELEASED' && o.materialReady).length },
  { title: '可用设备 / 总数', value: `${resources.equipment.filter((e) => e.status === 'AVAILABLE').length} / ${resources.equipment.length}` },
  { title: '在岗人员 / 总数', value: `${resources.workers.filter((w) => w.status === 'AVAILABLE').length} / ${resources.workers.length}` }
])

// ---------- 图表 ----------
const loadOption = computed(() => {
  const names = load.rows.map((r) => r.name)
  const hours = load.rows.map((r) => r.hours)
  const avg = hours.length ? hours.reduce((a, b) => a + b, 0) / hours.length : 0
  return {
    tooltip: { trigger: 'axis', formatter: (p) => `${p[0].name}<br/>负载 ${p[0].value} 小时（${load.rows[p[0].dataIndex]?.count || 0} 道工序）` },
    grid: { left: 48, right: 24, top: 24, bottom: 40 },
    xAxis: { type: 'category', data: names, axisLabel: { interval: 0, fontSize: 11 } },
    yAxis: { type: 'value', name: '小时' },
    graphic: names.length ? [] : [{ type: 'text', left: 'center', top: 'middle', style: { text: '暂无排产结果：请先在智能排产工作台执行正式排产', fill: '#909399' } }],
    series: [{
      type: 'bar',
      data: hours,
      barMaxWidth: 36,
      itemStyle: { color: '#409eff', borderRadius: [4, 4, 0, 0] },
      label: { show: true, position: 'top', fontSize: 11 },
      markLine: names.length
        ? { symbol: 'none', lineStyle: { color: '#e6a23c', type: 'dashed' }, label: { formatter: `平均 ${avg.toFixed(1)} h`, position: 'insideEndTop', color: '#e6a23c' }, data: [{ yAxis: Number(avg.toFixed(2)) }] }
        : undefined
    }]
  }
})

const statusOption = computed(() => {
  const list = orders.value
  const data = [
    { name: '已下达·齐套', value: list.filter((o) => o.status === 'RELEASED' && o.materialReady).length, itemStyle: { color: '#67c23a' } },
    { name: '已下达·缺料', value: list.filter((o) => o.status === 'RELEASED' && !o.materialReady).length, itemStyle: { color: '#f56c6c' } },
    { name: '草稿', value: list.filter((o) => o.status === 'DRAFT').length, itemStyle: { color: '#909399' } },
    { name: '已取消', value: list.filter((o) => o.status === 'CANCELLED').length, itemStyle: { color: '#c0c4cc' } }
  ]
  return {
    tooltip: { trigger: 'item', formatter: '{b}：{c} 张（{d}%）' },
    legend: { orient: 'vertical', right: 8, top: 'middle' },
    title: { text: String(list.length), subtext: '工单总数', left: '34%', top: '38%', textAlign: 'center', textStyle: { fontSize: 24 } },
    series: [{
      type: 'pie',
      radius: ['48%', '72%'],
      center: ['35%', '50%'],
      avoidLabelOverlap: true,
      label: { formatter: '{c}', fontSize: 12 },
      data
    }]
  }
})

async function loadEquipmentLoad() {
  const tasks = await listTasks({ limit: 50, offset: 0 })
  const latest = tasks.filter((t) => t.status === 'COMPLETED').sort((a, b) => b.id - a.id)[0]
  if (!latest) {
    Object.assign(load, { taskNo: '', rows: [] })
    return
  }
  const details = await listResults(latest.id)
  const agg = new Map(resources.equipment.map((e) => [e.id, { name: e.equipmentName, hours: 0, count: 0 }]))
  for (const d of details) {
    if (d.schedulingStatus !== 'SCHEDULED' || !d.equipmentId || !d.startTime || !d.endTime) continue
    if (!agg.has(d.equipmentId)) agg.set(d.equipmentId, { name: `设备${d.equipmentId}`, hours: 0, count: 0 })
    const a = agg.get(d.equipmentId)
    a.hours += (new Date(d.endTime) - new Date(d.startTime)) / 3600000
    a.count++
  }
  load.taskNo = latest.taskNo
  load.rows = [...agg.values()].map((a) => ({ ...a, hours: Math.round(a.hours * 10) / 10 }))
}

async function refreshAll() {
  await Promise.all([loadOrders(), loadResources()])
  loadEquipmentLoad()
}

// ---------- 新建工单 ----------
const createRef = ref()
const create = reactive({ visible: false, saving: false, products: [], form: {} })
const createRules = {
  orderNo: [
    { required: true, message: '请输入工单号', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_-]{1,50}$/, message: '只能包含字母、数字、- 或 _', trigger: 'blur' }
  ],
  productCode: [{ required: true, message: '请选择产品编码', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入数量', trigger: 'blur' }],
  priority: [{ type: 'number', min: 1, message: '请选择优先级', trigger: 'change' }],
  dueDate: [{ required: true, message: '请选择交期', trigger: 'change' }]
}

function nextOrderNo() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return `WO-${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}-${p(d.getHours())}${p(d.getMinutes())}${p(d.getSeconds())}`
}

async function openCreate() {
  const due = new Date()
  due.setDate(due.getDate() + 7)
  due.setHours(17, 0, 0, 0)
  create.form = { orderNo: nextOrderNo(), productCode: '', productName: '', quantity: 100, priority: 3, dueDate: due }
  create.visible = true
  createRef.value?.clearValidate()
  if (!create.products.length) {
    const page = await pageMaterials({ materialGroup: 'F', page: 1, size: 100 })
    create.products = page.records
  }
  if (create.products.length === 1) pickProduct(create.products[0].materialCode)
}

function pickProduct(code) {
  create.form.productCode = code
  const p = create.products.find((x) => x.materialCode === code)
  if (p) create.form.productName = p.materialName
}

async function submitCreate() {
  await createRef.value.validate()
  create.saving = true
  try {
    const res = await createWorkOrderWithRouting({ ...create.form, dueDate: toLocalIso(create.form.dueDate) })
    const kit = res.kitting
    if (kit?.kittingPassed) {
      ElMessage.success(`工单 ${res.workOrder.orderNo} 已创建，自动生成 ${res.steps.length} 道工序；当前库存足够，已标记齐套，可直接排产`)
    } else {
      const short = (kit?.items || []).filter((i) => Number(i.shortageQty) > 0)
      ElMessage.warning({ message: `工单 ${res.workOrder.orderNo} 已创建，自动生成 ${res.steps.length} 道工序；按当前库存缺料 ${short.length} 项，已标记缺料`, duration: 5000 })
    }
    create.visible = false
    await loadOrders()
    showRouting(res)
  } finally {
    create.saving = false
  }
}

// ---------- 工艺路线 ----------
const route = reactive({ visible: false, loading: false, order: null, steps: [], kitting: null })
const routeShort = computed(() => (route.kitting?.items || []).filter((i) => Number(i.shortageQty) > 0))
const routeActive = computed(() => route.steps.filter((s) => s.status === 'COMPLETED').length)
const stepStatus = (st) => (st === 'COMPLETED' ? 'success' : st === 'IN_PROGRESS' ? 'process' : st === 'CANCELLED' ? 'error' : 'wait')

function showRouting(res) {
  Object.assign(route, { visible: true, loading: false, order: res.workOrder, steps: res.steps, kitting: res.kitting || null })
}

async function openRouting(order) {
  Object.assign(route, { visible: true, loading: true, order, steps: [], kitting: null })
  try {
    showRouting(await getWorkOrderRouting(order.id))
  } finally {
    route.loading = false
  }
}

function goStock() {
  router.push('/master-data/materials')
}

async function loadOrders() {
  loading.orders = true
  try {
    orders.value = await listWorkOrders()
  } finally {
    loading.orders = false
  }
}

async function loadResources() {
  Object.assign(resources, await getResources())
}

function withKeys(node, parent = '') {
  node._key = parent ? `${parent}/${node.materialCode}` : node.materialCode
  node.children?.forEach((c) => withKeys(c, node._key))
  return node
}

async function openBom(order) {
  Object.assign(bom, { visible: true, loading: true, order, tree: [], requirements: [], stock: {}, ledger: {}, kitting: null })
  try {
    const [tree, req] = await Promise.all([bomTree(order.productCode), workOrderRequirements(order.id)])
    bom.tree = [withKeys(tree)]
    bom.requirements = req.requirements
    const codes = purchased.value.map((r) => r.materialCode)
    if (codes.length) {
      const stocks = await listStocks(codes)
      bom.ledger = Object.fromEntries(stocks.map((s) => [s.materialCode, s.stockQty]))
    }
  } finally {
    bom.loading = false
  }
}

function fillStock(factor) {
  bom.stock = Object.fromEntries(purchased.value.map((r) => [r.materialCode, Number(r.requiredQty) * factor]))
  bom.kitting = null
}

async function runKitting() {
  bom.checking = true
  try {
    const stocks = bom.mode === 'manual'
      ? Object.entries(bom.stock)
          .filter(([, v]) => v !== null && v !== undefined)
          .map(([materialCode, availableQty]) => ({ materialCode, availableQty }))
      : undefined
    bom.kitting = await kittingCheck(bom.order.id, stocks)
    bom.order.materialReady = bom.kitting.kittingPassed
    ElMessage[bom.kitting.kittingPassed ? 'success' : 'warning'](bom.kitting.kittingPassed ? '齐套通过' : '存在缺料')
    loadOrders()
  } finally {
    bom.checking = false
  }
}

onMounted(refreshAll)
</script>

<style scoped>
.danger { color: #f56c6c; font-weight: 600; }
.stat-title { color: #909399; font-size: 14px; }
.stat-value { margin-top: 8px; font-size: 26px; font-weight: 600; }
.toolbar { display: flex; gap: 12px; margin-bottom: 12px; align-items: center; flex-wrap: wrap; }
.spacer { flex: 1; }
.card-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.muted { color: #909399; font-size: 12px; }
.res-card { margin-bottom: 12px; }
.res-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 4px; }
.res-tags { margin-top: 8px; display: flex; flex-wrap: wrap; gap: 6px; }
.gap { margin-right: 6px; }
</style>
