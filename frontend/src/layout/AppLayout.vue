<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? '64px' : '220px'" class="aside">
      <div class="logo">{{ collapsed ? 'MES' : '箱包 MES 制造执行系统' }}</div>
      <el-menu
        :default-active="route.path"
        :collapse="collapsed"
        router
        background-color="#001529"
        text-color="#bfcbd9"
        active-text-color="#409eff"
      >
        <el-menu-item index="/dashboard">
          <el-icon><HomeFilled /></el-icon>
          <template #title>首页</template>
        </el-menu-item>
        <el-sub-menu v-for="group in visibleMenus" :key="group.path" :index="group.path">
          <template #title>
            <el-icon><component :is="group.meta.icon" /></el-icon>
            <span>{{ group.meta.title }}</span>
          </template>
          <el-menu-item v-for="item in group.children" :key="item.path" :index="`${group.path}/${item.path}`">
            {{ item.meta.title }}
          </el-menu-item>
        </el-sub-menu>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <el-icon class="toggle" @click="collapsed = !collapsed">
          <component :is="collapsed ? 'Expand' : 'Fold'" />
        </el-icon>
        <el-breadcrumb separator="/">
          <el-breadcrumb-item v-if="route.meta.group">{{ route.meta.group }}</el-breadcrumb-item>
          <el-breadcrumb-item>{{ route.meta.title }}</el-breadcrumb-item>
        </el-breadcrumb>
        <RoleSwitcher v-if="ROLE_DEMO" class="role-switcher" />
      </el-header>
      <el-main class="main">
        <router-view :key="ROLE_DEMO ? `${roleState.role}-${roleState.workerId}` : undefined" />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { menuRoutes } from '@/router/menu'
import { ROLE_DEMO, roleState, canMenu } from '@/role'
import RoleSwitcher from '@/role/RoleSwitcher.vue'

const route = useRoute()
const collapsed = ref(false)
const visibleMenus = computed(() => {
  void roleState.role
  return menuRoutes
    .map((g) => ({ ...g, children: g.children.filter((c) => canMenu(c.name)) }))
    .filter((g) => g.children.length)
})
</script>

<style scoped>
.layout {
  height: 100vh;
}
.aside {
  background: #001529;
  transition: width 0.2s;
  overflow-x: hidden;
}
.aside .el-menu {
  border-right: none;
}
.logo {
  height: 56px;
  line-height: 56px;
  color: #fff;
  font-weight: 600;
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
}
.header {
  display: flex;
  align-items: center;
  gap: 16px;
  border-bottom: 1px solid #e6e6e6;
  background: #fff;
}
.toggle {
  cursor: pointer;
  font-size: 20px;
}
.role-switcher {
  margin-left: auto;
}
.main {
  background: #f5f7fa;
}
</style>
