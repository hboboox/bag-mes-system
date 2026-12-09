<template>
  <div class="gantt">
    <div v-if="!rows.length" class="empty">暂无已排产的工序</div>
    <EChart v-else :option="option" :height="`${Math.max(laneList.length, 1) * 46 + 120}px`" />
  </div>
</template>

<script setup>
import { computed } from 'vue'
import * as echarts from 'echarts/core'
import EChart from './EChart.vue'

/**
 * 设备资源甘特图（ECharts custom series）：纵轴设备、横轴时间，颜色按工单区分，
 * 悬停显示工单号 / 工序 / 操作工 / 起止时间 / 分配理由，红色虚线为各工单交期。
 *
 * rows:     [{ id, laneKey, laneName, orderNo, operationName, workerName, start, end, colorKey, reason }]
 * lanes:    [{ key, name }]  可选：全部设备（没有分到任务的设备也显示一行）
 * dueLines: [{ label, time }] 可选：交期红线
 */
const props = defineProps({
  rows: { type: Array, default: () => [] },
  lanes: { type: Array, default: () => [] },
  dueLines: { type: Array, default: () => [] }
})

const PALETTE = ['#409eff', '#67c23a', '#e6a23c', '#9b59b6', '#16a085', '#d35400', '#2c3e50', '#c0392b', '#1abc9c', '#8e44ad']
const ts = (v) => new Date(v).getTime()

const laneList = computed(() => {
  const map = new Map(props.lanes.map((l) => [String(l.key), l.name]))
  props.rows.forEach((r) => { if (!map.has(String(r.laneKey))) map.set(String(r.laneKey), r.laneName) })
  return [...map.entries()]
    .map(([key, name]) => ({ key, name: String(name) }))
    .sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))
})

function fmt(t) {
  const d = new Date(t)
  const p = (n) => String(n).padStart(2, '0')
  return `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

function renderItem(params, api) {
  const lane = api.value(0)
  const start = api.coord([api.value(1), lane])
  const end = api.coord([api.value(2), lane])
  const height = api.size([0, 1])[1] * 0.62
  const rect = echarts.graphic.clipRectByRect(
    { x: start[0], y: start[1] - height / 2, width: Math.max(end[0] - start[0], 2), height },
    { x: params.coordSys.x, y: params.coordSys.y, width: params.coordSys.width, height: params.coordSys.height }
  )
  if (!rect) return null
  const label = api.value(3)
  return {
    type: 'group',
    children: [
      { type: 'rect', transition: ['shape'], shape: { ...rect, r: 3 }, style: { fill: api.visual('color'), stroke: '#fff', lineWidth: 1 } },
      rect.width > 36
        ? {
            type: 'text',
            style: {
              x: rect.x + 4, y: rect.y + rect.height / 2, text: label, fill: '#fff', fontSize: 11,
              verticalAlign: 'middle', width: rect.width - 8, overflow: 'truncate'
            }
          }
        : null
    ].filter(Boolean)
  }
}

const option = computed(() => {
  const laneIndex = new Map(laneList.value.map((l, i) => [l.key, i]))
  const byOrder = new Map()
  for (const r of props.rows) {
    const key = String(r.colorKey)
    if (!byOrder.has(key)) byOrder.set(key, { name: r.orderNo, items: [] })
    byOrder.get(key).items.push({
      value: [laneIndex.get(String(r.laneKey)), ts(r.start), ts(r.end), r.operationName],
      raw: r
    })
  }
  const times = props.rows.flatMap((r) => [ts(r.start), ts(r.end)])
  const dues = props.dueLines.map((d) => ts(d.time)).filter((t) => !Number.isNaN(t))
  const min = Math.min(...times)
  const max = Math.max(...times, ...dues)
  const pad = Math.max((max - min) * 0.02, 30 * 60000)

  const series = [...byOrder.values()].map((o, i) => ({
    type: 'custom',
    name: o.name,
    renderItem,
    encode: { x: [1, 2], y: 0 },
    itemStyle: { color: PALETTE[i % PALETTE.length] },
    data: o.items,
    ...(i === 0 && props.dueLines.length
      ? {
          markLine: {
            symbol: 'none',
            silent: false,
            lineStyle: { color: '#f56c6c', type: 'dashed', width: 1.5 },
            label: { formatter: '{b}', color: '#f56c6c', fontSize: 11, position: 'insideEndTop' },
            tooltip: { formatter: (p) => `${p.name}<br/>${fmt(p.value)}` },
            data: props.dueLines.map((d) => ({ name: d.label, xAxis: ts(d.time) }))
          }
        }
      : {})
  }))

  return {
    tooltip: {
      confine: true,
      formatter: (p) => {
        const r = p.data?.raw
        if (!r) return p.name
        const reason = r.reason ? `<div style="max-width:360px;white-space:normal;color:#606266;margin-top:4px">理由：${r.reason}</div>` : ''
        return `<b>${r.orderNo}</b> · ${r.operationName}<br/>设备：${r.laneName}<br/>操作工：${r.workerName}<br/>`
          + `时间：${fmt(r.start)} ~ ${fmt(r.end)}${reason}`
      }
    },
    legend: { top: 0, type: 'scroll' },
    grid: { left: 110, right: 40, top: 36, bottom: 58 },
    xAxis: {
      type: 'time',
      min: min - pad,
      max: max + pad,
      axisLabel: { formatter: (v) => fmt(v).replace(' ', '\n'), fontSize: 11 },
      splitLine: { show: true, lineStyle: { type: 'dotted' } }
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: laneList.value.map((l) => l.name),
      axisLabel: { width: 100, overflow: 'truncate' },
      splitLine: { show: true }
    },
    dataZoom: [
      { type: 'inside', xAxisIndex: 0, filterMode: 'weakFilter' },
      { type: 'slider', xAxisIndex: 0, height: 18, bottom: 8, filterMode: 'weakFilter' }
    ],
    series
  }
})
</script>

<style scoped>
.gantt { border: 1px solid #ebeef5; border-radius: 4px; padding: 8px; background: #fff; }
.empty { color: #909399; font-size: 13px; padding: 12px; }
</style>
