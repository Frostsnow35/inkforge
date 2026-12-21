<script setup lang="ts">
/** 统一空态：手绘墨池插图 + 标题，替换各页面的干巴巴文字占位。 */
withDefaults(
  defineProps<{
    title?: string
    description?: string
  }>(),
  { title: '这里还空着', description: '' },
)
</script>

<template>
  <div class="empty-state">
    <div class="empty-art">
      <svg viewBox="0 0 132 96" fill="none" aria-hidden="true">
        <!-- 淡墨池 -->
        <ellipse cx="66" cy="70" rx="38" ry="12" fill="#f3ecdf" />
        <!-- 墨滴 -->
        <path
          d="M66 20c8.4 10.6 14.6 18 14.6 25.6a14.6 14.6 0 0 1-29.2 0C51.4 38 57.6 30.6 66 20z"
          fill="#efe5d0"
          stroke="#d8c9a8"
          stroke-width="1.5"
          stroke-linejoin="round"
        />
        <path d="M60.4 42.6c-.4 3.4 1.2 6 4 6.7" stroke="#c9b892" stroke-width="1.5" stroke-linecap="round" />
        <!-- 飞溅小墨点 -->
        <circle cx="26" cy="38" r="3.2" fill="#f0e7d4" />
        <circle cx="104" cy="30" r="4" fill="#f0e7d4" />
        <circle cx="114" cy="50" r="2.4" fill="#f6f0e3" />
        <circle cx="18" cy="56" r="2.4" fill="#f6f0e3" />
        <!-- 笔触 -->
        <path d="M34 72c6-2 12-2.4 18-1" stroke="#ddd0b4" stroke-width="2" stroke-linecap="round" />
        <path d="M87 71.4c6-1.4 12-1 17.6 1.2" stroke="#ddd0b4" stroke-width="2" stroke-linecap="round" />
        <!-- 星星点缀 -->
        <path d="M96 14l1.3 3.1 3.2.3-2.5 2.1.8 3.1-2.8-1.6-2.8 1.6.8-3.1-2.5-2.1 3.2-.3z" fill="#ecdfc4" />
      </svg>
    </div>
    <div class="empty-title">{{ title }}</div>
    <div v-if="description" class="empty-desc">{{ description }}</div>
    <div v-if="$slots.default" class="empty-action"><slot /></div>
  </div>
</template>

<style scoped>
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 48px 24px;
  text-align: center;
}

.empty-art {
  width: 132px;
  animation: ink-float 5.5s ease-in-out infinite;
}

.empty-art svg {
  display: block;
  width: 100%;
  height: auto;
}

@keyframes ink-float {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-5px);
  }
}

.empty-title {
  margin-top: 6px;
  font-family: var(--serif);
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 1px;
  color: #8a7e68;
}

.empty-desc {
  max-width: 320px;
  font-size: 12px;
  line-height: 1.7;
  color: #a89c85;
}

.empty-action {
  margin-top: 10px;
}
</style>