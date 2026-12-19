import { createRouter, createWebHistory } from 'vue-router'

/**
 * 路由表（设计 8.1）：M0-2 建立骨架，页面组件随各里程碑任务填充。
 */
const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'manuscript-list', component: () => import('../views/ManuscriptList.vue') },
    { path: '/manuscripts/:id', name: 'manuscript-editor', component: () => import('../views/ManuscriptEditor.vue') },
    { path: '/pipeline', name: 'pipeline-board', component: () => import('../views/PipelineBoard.vue') },
    { path: '/topics', name: 'topic-library', component: () => import('../views/TopicLibrary.vue') },
    { path: '/style', name: 'style-library', component: () => import('../views/StyleLibrary.vue') },
    { path: '/memory', name: 'memory-manager', component: () => import('../views/MemoryManager.vue') },
    { path: '/dashboard', name: 'dashboard', component: () => import('../views/Dashboard.vue') },
    { path: '/settings', name: 'settings', component: () => import('../views/Settings.vue') },
  ],
})

export default router