// 菜单与业务路由定义（独立文件，避免 router 与 AppLayout 循环引用）
/**
 * 路由即菜单：meta.title / meta.icon 供侧边栏渲染，children 为二级菜单。
 * 五个一级模块对应答辩演示主线：基础数据与 BOM → 智能排产 → 车间派工与报工 → 薪资核算 → 系统监控。
 */
export const menuRoutes = [
  {
    path: '/master-data',
    meta: { title: '基础数据与 BOM', icon: 'Box' },
    children: [
      { path: 'board', name: 'Board', component: () => import('@/views/board/BoardView.vue'), meta: { title: '工单与资源看板' } },
      { path: 'materials', name: 'Materials', component: () => import('@/views/master-data/MaterialList.vue'), meta: { title: '物料主数据' } },
      { path: 'bom', name: 'Bom', component: () => import('@/views/master-data/BomView.vue'), meta: { title: 'BOM 清单' } },
      { path: 'import', name: 'Import', component: () => import('@/views/master-data/ExcelImport.vue'), meta: { title: 'Excel 导入' } }
    ]
  },
  {
    path: '/schedule',
    meta: { title: '智能排产', icon: 'Calendar' },
    children: [
      { path: 'workbench', name: 'ScheduleWorkbench', component: () => import('@/views/schedule/Workbench.vue'), meta: { title: '智能排产工作台' } }
    ]
  },
  {
    path: '/shopfloor',
    meta: { title: '车间执行', icon: 'EditPen' },
    children: [
      { path: 'dispatch', name: 'DispatchReport', component: () => import('@/views/shopfloor/DispatchReport.vue'), meta: { title: '派工与报工台' } }
    ]
  },
  {
    path: '/salary',
    meta: { title: '薪资核算', icon: 'Money' },
    children: [
      { path: 'center', name: 'SalaryCenter', component: () => import('@/views/salary/SalaryCenter.vue'), meta: { title: '薪资规则与核算中心' } }
    ]
  },
  {
    path: '/monitor',
    meta: { title: '系统监控', icon: 'Monitor' },
    children: [
      { path: 'operation-logs', name: 'OperationLogs', component: () => import('@/views/monitor/OperationLog.vue'), meta: { title: '接口耗时与审计日志' } }
    ]
  }
]
