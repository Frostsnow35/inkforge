import { createRouter, createWebHistory } from 'vue-router'

/**
 * 路由表（设计 8.1）：M0-2 建立骨架，页面组件随各里程碑任务填充。
 * 视觉升级：补 404 兜底页 + 路由切换同步页面标题。
 */
const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/manuscripts', name: 'manuscript-list', component: () => import('../views/ManuscriptList.vue') },
    { path: '/manuscripts/:id', name: 'manuscript-editor', component: () => import('../views/ManuscriptEditor.vue') },
    { path: '/', alias: '/pipeline', name: 'pipeline-board', component: () => import('../views/PipelineBoard.vue') },
    { path: '/topics', name: 'topic-library', component: () => import('../views/TopicLibrary.vue') },
    { path: '/style', name: 'style-library', component: () => import('../views/StyleLibrary.vue') },
    { path: '/memory', name: 'memory-manager', component: () => import('../views/MemoryManager.vue') },
    { path: '/dashboard', name: 'dashboard', component: () => import('../views/Dashboard.vue') },
    { path: '/settings', name: 'settings', component: () => import('../views/Settings.vue') },
    { path: '/logo-lab', name: 'logo-lab', component: () => import('../views/LogoLab.vue') },
    { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('../views/NotFound.vue') },
  ],
})

/** 页面标题随路由切换，浏览器标签页更像一个完整产品 */
const PAGE_TITLES: Record<string, string> = {
  'manuscript-list': '我的稿件',
  'manuscript-editor': '编辑稿件',
  'pipeline-board': '创作书案',
  'topic-library': '选题库',
  'style-library': '风格库',
  'memory-manager': '创作记忆',
  dashboard: '数据复盘',
  settings: '设置',
  'logo-lab': 'Logo 草图',
  'not-found': '页面未找到',
}

router.afterEach((to) => {
  const title = PAGE_TITLES[String(to.name)] ?? '墨坊'
  document.title = `${title} · 墨坊 InkForge`
})

export default router