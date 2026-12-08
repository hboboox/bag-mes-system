<template>
  <div class="gantt">
    <div v-if="!lanes.length" class="empty">暂无已排产的工序</div>
    <div v-for="lane in lanes" :key="lane.key" class="lane">
      <div class="lane-name" :title="lane.name">{{ lane.name }}</div>
      <div class="lane-track">
        <el-tooltip v-for="bar in lane.bars" :key="bar.id" placement="top" :show-after="100">
          <template #content>
            <div>{{ bar.title }}</div>
            <div>{{ bar.time }}</div>
            <div v-if="bar.reason">{{ bar.reason }}</div>
          </template>
          <div class="bar" :style="bar.style">{{ bar.label }}</div>
        </el-tooltip>
      </div>
    </div>
    <div v-if="lanes.length" class="axis">
      <span>{{ fmt(range.start) }}</span>
      <span>{{ fmt(range.end) }}</span>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

/**
 * 轻量甘特图：按设备分泳道，条块宽度与时间成比例，颜色按工单区分。
 * rows: [{ id, laneKey, laneName, label, title, start, end, colorKey, reason }]
 */
const props = defineProps({
  rows: { type: Array, default: () => [] }
})

const PALETTE = ['#409eff', '#67c23a', '#e6a23c', '#f56c6c', '#909399', '#9b59b6', '#16a085', '#d35400']

const range = computed(() => {
  const times = props.rows.flatMap((r) => [new Date(r.start).getTime(), new Date(r.end).getTime()])
  if (!times.length) return { start: 0, end: 1 }
  return { start: Math.min(...times), end: Math.max(...times) }
})

const lanes = computed(() => {
  const span = Math.max(range.value.end - range.value.start, 1)
  const colors = new Map()
  const map = new Map()
  for (const r of props.rows) {
    if (!colors.has(r.colorKey)) colors.set(r.colorKey, PALETTE[colors.size % PALETTE.length])
    if (!map.has(r.laneKey)) map.set(r.laneKey, { key: r.laneKey, name: r.laneName, bars: [] })
    const s = new Date(r.start).getTime()
    const e = new Date(r.end).getTime()
    map.get(r.laneKey).bars.push({
      id: r.id,
      label: r.label,
      title: r.title,
      reason: r.reason,
      time: `${fmt(s)} ~ ${fmt(e)}`,
      style: {
        left: `${((s - range.value.start) / span) * 100}%`,
        width: `${Math.max(((e - s) / span) * 100, 0.8)}%`,
        background: colors.get(r.colorKey)
      }
    })
  }
  return [...map.values()].sort((a, b) => String(a.name).localeCompare(String(b.name)))
})

function fmt(t) {
  const d = new Date(t)
  const p = (n) => String(n).padStart(2, '0')
  return `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}
</script>

<style scoped>
.gantt { border: 1px solid #ebeef5; border-radius: 4px; padding: 8px; background: #fff; }
.lane { display: flex; align-items: center; height: 30px; border-bottom: 1px dashed #f0f0f0; }
.lane-name { width: 120px; flex: none; font-size: 12px; color: #606266; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.lane-track { position: relative; flex: 1; height: 22px; background: #fafafa; }
.bar {
  position: absolute; top: 2px; height: 18px; border-radius: 3px; color: #fff; font-size: 11px;
  line-height: 18px; padding: 0 4px; overflow: hidden; white-space: nowrap; cursor: default;
}
.axis { display: flex; justify-content: space-between; margin-left: 120px; font-size: 11px; color: #909399; margin-top: 4px; }
.empty { color: #909399; font-size: 13px; padding: 12px; }
</style>
