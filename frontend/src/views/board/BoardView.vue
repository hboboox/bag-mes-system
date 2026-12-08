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

    <el-card class="page-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="生产工单" name="orders">
          <div class="toolbar">
            <el-radio-group v-model="orderFilter" size="small">
              <el-radio-button value="ALL">全部</el-radio-button>
              <el-radio-button value="RELEASED">已下达</el-radio-button>
              <el-radio-button value="DRAFT">草稿</el-radio-button>
            </el-radio-group>
            <el-button icon="Refresh" size="small" @click="loadOrders">刷新</el-button>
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
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" :disabled="!row.productCode" @click="openBom(row)">BOM / 物料需求</el-button>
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
            <el-table-column prop="specification" label="规格" min-width="160" show-overflow-tooltip />
            <el-table-column prop="requiredQty" label="需求数量" width="120" align="right" />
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
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { listWorkOrders, getResources } from '@/api/scheduling'
import { bomTree, bomRequirements } from '@/api/masterData'
import { EQUIPMENT_STATUS, WORKER_STATUS, WORK_ORDER_STATUS, fmtTime, tagOf } from '@/utils/dict'

const tab = ref('orders')
const orderFilter = ref('ALL')
const orders = ref([])
const resources = reactive({ equipment: [], workers: [], shifts: [] })
const loading = reactive({ orders: false })
const bom = reactive({ visible: false, loading: false, tab: 'req', order: null, tree: [], requirements: [] })

const filteredOrders = computed(() =>
  orderFilter.value === 'ALL' ? orders.value : orders.value.filter((o) => o.status === orderFilter.value)
)

const cards = computed(() => [
  { title: '工单总数', value: orders.value.length },
  { title: '已下达且齐套', value: orders.value.filter((o) => o.status === 'RELEASED' && o.materialReady).length },
  { title: '可用设备 / 总数', value: `${resources.equipment.filter((e) => e.status === 'AVAILABLE').length} / ${resources.equipment.length}` },
  { title: '在岗人员 / 总数', value: `${resources.workers.filter((w) => w.status === 'AVAILABLE').length} / ${resources.workers.length}` }
])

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
  Object.assign(bom, { visible: true, loading: true, order, tree: [], requirements: [] })
  try {
    const [tree, req] = await Promise.all([bomTree(order.productCode), bomRequirements(order.productCode, order.quantity)])
    bom.tree = [withKeys(tree)]
    bom.requirements = req
  } finally {
    bom.loading = false
  }
}

onMounted(() => {
  loadOrders()
  loadResources()
})
</script>

<style scoped>
.stat-title { color: #909399; font-size: 14px; }
.stat-value { margin-top: 8px; font-size: 26px; font-weight: 600; }
.toolbar { display: flex; gap: 12px; margin-bottom: 12px; align-items: center; }
.muted { color: #909399; font-size: 12px; }
.res-card { margin-bottom: 12px; }
.res-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 4px; }
.res-tags { margin-top: 8px; display: flex; flex-wrap: wrap; gap: 6px; }
.gap { margin-right: 6px; }
</style>
