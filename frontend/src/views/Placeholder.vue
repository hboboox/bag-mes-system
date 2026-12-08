<template>
  <el-card>
    <el-empty :description="`「${route.meta.group} / ${route.meta.title}」模块开发中，见 .context/WBS.md`" />
  </el-card>
</template>

<script setup>
import { useRoute } from 'vue-router'

const route = useRoute()
</script>
