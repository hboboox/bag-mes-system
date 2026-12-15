<template>
  <div class="role-switcher">
    <el-tag type="warning" size="small" effect="plain">演示角色</el-tag>
    <el-select :model-value="roleState.role" size="small" style="width: 110px" @change="onRole">
      <el-option v-for="(label, key) in ROLES" :key="key" :label="label" :value="key" />
    </el-select>
    <el-select
      v-if="roleState.role === 'WORKER'"
      :model-value="roleState.workerId"
      size="small"
      placeholder="选择工人"
      filterable
      style="width: 170px"
      @change="onWorker"
    >
      <el-option v-for="w in workers" :key="w.id" :label="`${w.workerName}（${w.workerCode}）`" :value="w.id" />
    </el-select>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getResources } from '@/api/scheduling'
import { ROLES, roleState, setRole, canMenu } from './index'

const workers = ref([])
const route = useRoute()
const router = useRouter()

function afterSwitch() {
  if (!canMenu(route.name)) router.replace('/dashboard')
  const who = roleState.role === 'WORKER' && roleState.workerName ? `（${roleState.workerName}）` : ''
  ElMessage.success(`已切换为：${ROLES[roleState.role]}${who}`)
}

function onRole(role) {
  setRole(role, role === 'WORKER' ? workers.value[0] : null)
  afterSwitch()
}

function onWorker(id) {
  setRole('WORKER', workers.value.find((w) => w.id === id))
  afterSwitch()
}

onMounted(async () => {
  workers.value = (await getResources()).workers || []
  if (roleState.role === 'WORKER' && !roleState.workerId && workers.value.length) {
    setRole('WORKER', workers.value[0])
  }
})
</script>

<style scoped>
.role-switcher {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
