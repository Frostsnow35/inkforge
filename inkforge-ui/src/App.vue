<script setup lang="ts">
import { onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { themeOverrides } from './theme'
import { useEventStore } from './stores/event'
import BudgetBanner from './components/common/BudgetBanner.vue'
import InkIcon from './components/icons/InkIcon.vue'

const route = useRoute()
onMounted(() => useEventStore().ensureConnected())
const links = [
  ['/', '创作书案', 'lamp'], ['/manuscripts', '我的稿件', 'manuscript'],
  ['/topics', '选题库', 'topic'], ['/style', '风格库', 'style'],
  ['/memory', '创作记忆', 'memory'], ['/dashboard', '数据复盘', 'dashboard'],
] as const
</script>

<template>
  <n-config-provider :theme-overrides="themeOverrides">
    <n-message-provider>
      <BudgetBanner />
      <header class="mast">
        <RouterLink to="/" class="brand"><img src="/seal.png" alt="" width="54" height="50">墨坊</RouterLink>
        <nav aria-label="工坊导航">
          <RouterLink v-for="[path,label,icon] in links" :key="path" :to="path"
            :class="{ current: path === '/' ? route.name === 'pipeline-board' : route.path.startsWith(path) }">
            <InkIcon :name="icon" :size="21" />{{ label }}
          </RouterLink>
        </nav>
        <RouterLink to="/settings" aria-label="设置" title="设置"><InkIcon name="settings" :size="24"/></RouterLink>
      </header>
      <main :class="{ sheet: route.name !== 'pipeline-board' }"><RouterView /></main>
    </n-message-provider>
  </n-config-provider>
</template>

<style scoped>
.mast,nav,a {display:flex;align-items:center}
.mast {justify-content:space-between;padding:0 4%;background:#101b23fa var(--paper-fiber);box-shadow:0 3px 15px #26180854;border-bottom:3px double #765639;position:relative;z-index:1}
a {color:#e2d5bd;text-decoration:none;gap:7px;font-size:16px;white-space:nowrap;min-height:44px}
.brand {font: bold 30px var(--serif);letter-spacing:4px;gap:12px}
.brand img {object-fit:contain;filter:drop-shadow(0 0 1.5px #ffe2a5)}
nav {gap:clamp(18px,3vw,62px)}
nav a {height:74px;position:relative}
.current,a:hover,.router-link-active {color:#ffc37e}
.current:after {content:'';position:absolute;bottom:0;left:0;right:0;height:4px;background:#ffc37e;border-radius:80% 20%}
.sheet {max-width:1180px;width:86%;box-sizing:border-box;margin:5vh auto;padding:clamp(16px,3vw,44px);background:#efe3cd var(--paper-fiber);box-shadow:0 12px 36px #25190e55;outline:1px solid #d8c6a8;outline-offset:-8px}
@media(max-width:1000px){nav a :deep(svg){display:none}nav{gap:18px}}
@media(max-width:780px){.mast{flex-wrap:wrap;padding:0 14px}.brand{font-size:23px}.brand img{width:42px;height:40px}nav{order:3;width:100%;overflow:auto;justify-content:space-between;gap:14px}nav a{font-size:15px;height:44px}.sheet{width:97%;margin:12px auto;overflow:auto}}
@media(max-width:540px){nav{display:grid;grid-template-columns:repeat(3,1fr);gap:0}nav a{justify-content:center;height:40px;min-height:40px}.current:after{left:24%;right:24%;height:2px}}
</style>
