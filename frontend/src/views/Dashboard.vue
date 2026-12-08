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
      <template #header>系统说明</template>
      <p>箱包企业制造执行系统（MES）演示骨架。当前已接通：物料主数据、BOM 清单（多级展开 / 物料需求）、Excel 模板导入、操作日志监控。</p>
      <p>智能排产、车间报工、薪资核算模块为占位页，按 WBS 迭代开发。</p>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import { pageMaterials, listBom } from '@/api/masterData'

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
