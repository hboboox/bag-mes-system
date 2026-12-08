// 菜单与业务路由定义（独立文件，避免 router 与 AppLayout 循环引用）
/**
 * 路由即菜单：meta.title / meta.icon 供侧边栏渲染，children 为二级菜单。
 * 五个一级模块：基础主数据、智能排产、车间报工、薪资核算、系统监控。
 */
export const menuRoutes = [
  {
    path: '/master-data',
    meta: { title: '基础主数据', icon: 'Box' },
    children: [
      { path: 'materials', name: 'Materials', component: () => import('@/views/master-data/MaterialList.vue'), meta: { title: '物料主数据' } },
      { path: 'bom', name: 'Bom', component: () => import('@/views/master-data/BomView.vue'), meta: { title: 'BOM 清单' } },
      { path: 'import', name: 'Import', component: () => import('@/views/master-data/ExcelImport.vue'), meta: { title: 'Excel 导入' } }
    ]
  },
  {
    path: '/schedule',
    meta: { title: '智能排产', icon: 'Calendar' },
    children: [
      { path: 'orders', name: 'WorkOrders', component: () => import('@/views/Placeholder.vue'), meta: { title: '生产工单' } },
      { path: 'plan', name: 'SchedulePlan', component: () => import('@/views/Placeholder.vue'), meta: { title: '排产计划' } }
    ]
  },
  {
    path: '/report',
    meta: { title: '车间报工', icon: 'EditPen' },
    children: [
      { path: 'work-report', name: 'WorkReport', component: () => import('@/views/Placeholder.vue'), meta: { title: '工序报工' } },
      { path: 'progress', name: 'Progress', component: () => import('@/views/Placeholder.vue'), meta: { title: '生产进度' } }
    ]
  },
  {
    path: '/salary',
    meta: { title: '薪资核算', icon: 'Money' },
    children: [
      { path: 'piece-rate', name: 'PieceRate', component: () => import('@/views/Placeholder.vue'), meta: { title: '计件工价' } },
      { path: 'payroll', name: 'Payroll', component: () => import('@/views/Placeholder.vue'), meta: { title: '薪资结算' } }
    ]
  },
  {
    path: '/monitor',
    meta: { title: '系统监控', icon: 'Monitor' },
    children: [
      { path: 'operation-logs', name: 'OperationLogs', component: () => import('@/views/monitor/OperationLog.vue'), meta: { title: '操作日志' } }
    ]
  }
]
