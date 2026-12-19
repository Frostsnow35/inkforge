import vue from '@vitejs/plugin-vue'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { NaiveUiResolver } from 'unplugin-vue-components/resolvers'
import { defineConfig } from 'vite'

// 墨坊 InkForge 前端工程配置（任务 M0-2 建立，M0-11 完成联调验证）
export default defineConfig({
  plugins: [
    vue(),
    // Naive UI 按需引入（设计 8.5）：组件自动注册 + API 自动导入
    AutoImport({
      imports: ['vue', 'vue-router'],
      resolvers: [NaiveUiResolver()],
      dts: 'src/auto-imports.d.ts',
    }),
    Components({
      resolvers: [NaiveUiResolver()],
      dts: 'src/components.d.ts',
    }),
  ],
  server: {
    // Windows 保留端口段会导致 ::1:5173 EACCES（2026-12-16 实测），故绑定 127.0.0.1:3100
    host: '127.0.0.1',
    port: 3100,
    // 后端联调代理（M0-11 验收：/api/health 经代理可达）
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
