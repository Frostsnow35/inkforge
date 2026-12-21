<script setup lang="ts">
import { useRouter } from 'vue-router'
import EmptyState from '../components/common/EmptyState.vue'

const router = useRouter()
</script>

<template>
  <div class="ink-card not-found">
    <EmptyState title="这一页还没有落笔">
      <n-button type="primary" @click="router.push('/')">回到创作书案</n-button>
    </EmptyState>
  </div>
</template>

<style scoped>
.not-found {
  max-width: 640px;
  margin: 48px auto 0;
  padding: 32px;
}
</style>