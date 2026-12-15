import { createRouter, createWebHashHistory } from 'vue-router'
import AppLayout from '@/layout/AppLayout.vue'
import { menuRoutes } from './menu'
import { canMenu } from '@/role'

const routes = [
  {
    path: '/',
    component: AppLayout,
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', name: 'Dashboard', component: () => import('@/views/Dashboard.vue'), meta: { title: '首页' } },
      ...menuRoutes.flatMap((group) =>
        group.children.map((c) => ({ ...c, path: `${group.path.slice(1)}/${c.path}`, meta: { ...c.meta, group: group.meta.title } }))
      )
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

// 演示版角色：无权限的页面跳回首页
router.beforeEach((to) => (canMenu(to.name) ? true : '/dashboard'))

router.afterEach((to) => {
  document.title = to.meta?.title ? `${to.meta.title} - 箱包 MES` : '箱包 MES'
})

export default router
