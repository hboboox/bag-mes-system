<template>
  <div>
    <el-row :gutter="16">
      <el-col v-for="card in cards" :key="card.title" :xs="24" :sm="12" :md="6">
        <el-card shadow="hover" class="page-card">
          <div class="stat-title">{{ card.title }}</div>
          <div class="stat-value">{{ card.value }}</div>
        </el-card>
      </el-col>
    </el-row>
    <el-card class="page-card">
      <template #header>答辩演示主线（约 10 分钟）</template>
      <el-steps direction="vertical" :active="5" finish-status="success">
        <el-step v-for="s in demo" :key="s.path" :title="s.title" :description="s.desc" @click="router.push(s.path)" style="cursor: pointer" />
      </el-steps>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { pageMaterials, listBom } from '@/api/masterData'

const router = useRouter()
const demo = [
  { title: '① 工单与资源看板', path: '/master-data/board', desc: '工单关联产品编码 → 查看 BOM 树与按工单数量计算的物料需求；设备能力与人员技能状态' },
  { title: '② 智能排产工作台', path: '/schedule/workbench', desc: '选择已下达且齐套的工单 → 配置策略参数 → HYBRID_EDD_SPT 与 FIFO 指标对照 → 正式排产（甘特图 + 分配理由）→ 发布派工' },
  { title: '③ 车间派工与报工台', path: '/shopfloor/dispatch', desc: '派工单开工/完工/取消 → 操作工报工（工时、合格/次品、异常）→ 班组长审核' },
  { title: '④ 薪资规则与核算中心', path: '/salary/center', desc: '计件/计时/混合规则版本管理 → 选择月份一键核算 → 按员工汇总与明细' },
  { title: '⑤ 接口耗时与审计日志', path: '/monitor/operation-logs', desc: '每个请求的耗时、结果与 traceId，可按 traceId 追踪一次请求' }
]

const cards = reactive([
  { title: '物料总数', value: '-' },
  { title: '外购物料', value: '-' },
  { title: '自制件（半成品+成品）', value: '-' },
  { title: 'BOM 行数', value: '-' }
])

onMounted(async () => {
  try {
    const [all, bought, made, boms] = await Promise.all([
      pageMaterials({ page: 1, size: 1 }),
      pageMaterials({ page: 1, size: 1, procurementType: '外购' }),
      pageMaterials({ page: 1, size: 1, procurementType: '自制' }),
      listBom()
    ])
    cards[0].value = all.total
    cards[1].value = bought.total
    cards[2].value = made.total
    cards[3].value = boms.length
  } catch {
    // 后端未启动时保持占位，错误提示已由 request.js 统一弹出
  }
})
</script>

<style scoped>
.stat-title {
  color: #909399;
  font-size: 14px;
}
.stat-value {
  margin-top: 8px;
  font-size: 28px;
  font-weight: 600;
}
</style>
