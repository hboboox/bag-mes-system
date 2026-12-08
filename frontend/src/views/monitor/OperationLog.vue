<template>
  <el-card>
    <div class="toolbar">
      <el-select v-model="query.success" placeholder="结果状态" clearable style="width: 140px" @change="search">
        <el-option label="成功" :value="true" />
        <el-option label="失败" :value="false" />
      </el-select>
      <el-button icon="Refresh" @click="load">刷新</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="createTime" label="时间" width="170" />
      <el-table-column prop="httpMethod" label="方法" width="80" />
      <el-table-column prop="requestUri" label="接口路径" min-width="200" />
      <el-table-column prop="handler" label="处理方法" min-width="200" show-overflow-tooltip />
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
import { onMounted, reactive, ref } from 'vue'
import { pageOperationLogs } from '@/api/monitor'

const query = reactive({ page: 1, size: 20, success: null })
const rows = ref([])
const total = ref(0)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const params = { page: query.page, size: query.size }
    if (query.success !== null && query.success !== '') params.success = query.success
    const page = await pageOperationLogs(params)
    rows.value = page.records
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  load()
}

onMounted(load)
</script>
