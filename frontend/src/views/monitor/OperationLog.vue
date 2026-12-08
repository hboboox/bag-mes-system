<template>
  <el-row :gutter="16" class="page-card">
    <el-col :md="6"><el-card shadow="never"><el-statistic title="本页请求数" :value="rows.length" /></el-card></el-col>
    <el-col :md="6"><el-card shadow="never"><el-statistic title="平均耗时(ms)" :value="avgCost" :precision="1" /></el-card></el-col>
    <el-col :md="6"><el-card shadow="never"><el-statistic title="最大耗时(ms)" :value="maxCost" /></el-card></el-col>
    <el-col :md="6"><el-card shadow="never"><el-statistic title="失败率" :value="failRate" :precision="1" suffix="%" /></el-card></el-col>
  </el-row>
  <el-card>
    <div class="toolbar">
      <el-select v-model="query.success" placeholder="结果状态" clearable style="width: 140px" @change="search">
        <el-option label="成功" :value="true" />
        <el-option label="失败" :value="false" />
      </el-select>
      <el-input v-model="query.traceId" placeholder="traceId（响应头 X-Trace-Id）" clearable style="width: 300px" @change="search" />
      <el-input v-model="query.uri" placeholder="接口路径包含…" clearable style="width: 200px" @change="search" />
      <el-button icon="Refresh" @click="load">刷新</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="createTime" label="时间" width="170" />
      <el-table-column prop="httpMethod" label="方法" width="80" />
      <el-table-column prop="requestUri" label="接口路径" min-width="200" />
      <el-table-column prop="handler" label="处理方法" min-width="200" show-overflow-tooltip />
      <el-table-column label="traceId" width="110">
        <template #default="{ row }">
          <el-tooltip v-if="row.traceId" :content="row.traceId" placement="top">
            <el-link type="primary" @click="filterTrace(row.traceId)">{{ row.traceId.slice(0, 8) }}</el-link>
          </el-tooltip>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="结果" width="80">
        <template #default="{ row }">
          <el-tag :type="row.success ? 'success' : 'danger'">{{ row.resultCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="耗时" width="100">
        <template #default="{ row }">
          <span :style="{ color: row.costMs >= 1000 ? '#f56c6c' : '' }">{{ row.costMs }} ms</span>
        </template>
      </el-table-column>
      <el-table-column prop="requestArgs" label="请求参数" min-width="220" show-overflow-tooltip />
      <el-table-column prop="errorMsg" label="失败原因" min-width="160" show-overflow-tooltip />
    </el-table>
    <el-pagination
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      layout="total, prev, pager, next"
      style="margin-top: 12px; justify-content: flex-end"
      @current-change="load"
    />
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { pageOperationLogs } from '@/api/monitor'

const query = reactive({ page: 1, size: 20, success: null, traceId: '', uri: '' })
const rows = ref([])
const total = ref(0)
const loading = ref(false)
const avgCost = computed(() => (rows.value.length ? rows.value.reduce((a, r) => a + r.costMs, 0) / rows.value.length : 0))
const maxCost = computed(() => rows.value.reduce((a, r) => Math.max(a, r.costMs), 0))
const failRate = computed(() => (rows.value.length ? (rows.value.filter((r) => !r.success).length / rows.value.length) * 100 : 0))

async function load() {
  loading.value = true
  try {
    const params = { page: query.page, size: query.size }
    if (query.success !== null && query.success !== '') params.success = query.success
    if (query.traceId) params.traceId = query.traceId.trim()
    if (query.uri) params.uri = query.uri.trim()
    const page = await pageOperationLogs(params)
    rows.value = page.records
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function filterTrace(id) {
  query.traceId = id
  search()
}

function search() {
  query.page = 1
  load()
}

onMounted(load)
</script>
