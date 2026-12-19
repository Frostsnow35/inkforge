<script setup lang="ts">
import { onMounted, watch, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { MenuOption } from 'naive-ui'
import { themeOverrides } from './theme'
import { useEventStore } from './stores/event'
import BudgetBanner from './components/common/BudgetBanner.vue'

const router = useRouter()
const route = useRoute()
const activeKey = ref(route.path)

// 应用启动即建立全局事件连接（幂等；多页面切换仅此一条连接，任务 M0-11）
onMounted(() => useEventStore().ensureConnected())

watch(
  () => route.path,
  (path) => {
    activeKey.value = path
  },
)

const menuOptions: MenuOption[] = [
  { label: '稿件工作台', key: '/' },
  { label: '流水线看板', key: '/pipeline' },
  { label: '选题库', key: '/topics' },
  { label: '风格库', key: '/style' },
  { label: '记忆管理', key: '/memory' },
  { label: '数据看板', key: '/dashboard' },
  { label: '设置', key: '/settings' },
]

function onMenuUpdate(key: string) {
  activeKey.value = key
  router.push(key)
}
</script>

<template>
  <n-config-provider :theme-overrides="themeOverrides">
    <n-message-provider>
      <BudgetBanner />
      <n-layout has-sider class="app-layout">
        <n-layout-sider bordered :width="220" content-style="padding: 16px 12px;">
          <div class="brand">墨坊 InkForge</div>
          <n-menu :options="menuOptions" :value="activeKey" @update:value="onMenuUpdate" />
        </n-layout-sider>
        <n-layout-content content-style="padding: 24px 32px;">
          <router-view />
        </n-layout-content>
      </n-layout>
    </n-message-provider>
  </n-config-provider>
</template>
