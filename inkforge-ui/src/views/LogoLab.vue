<script setup lang="ts">
import { onMounted, ref } from 'vue'
import InkIcon from '../components/icons/InkIcon.vue'

/**
 * Logo 草图板：用户手绘想法，下载后交给设计实现。
 * 极简工具：墨/朱砂两色、三档笔粗、撤销、清空、下载。
 */
const W = 640
const H = 440

const canvasRef = ref<HTMLCanvasElement | null>(null)
const color = ref('#2c3a3f')
const lineWidth = ref(6)

type Stroke = { color: string; width: number; points: { x: number; y: number }[] }
const strokes = ref<Stroke[]>([])
let current: Stroke | null = null
let ctx: CanvasRenderingContext2D | null = null

function setup() {
  const canvas = canvasRef.value
  if (!canvas) return
  const dpr = window.devicePixelRatio || 1
  canvas.width = W * dpr
  canvas.height = H * dpr
  ctx = canvas.getContext('2d')
  if (!ctx) return
  ctx.scale(dpr, dpr)
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'
  redraw()
}

function pos(event: PointerEvent) {
  const canvas = canvasRef.value
  if (!canvas) return { x: 0, y: 0 }
  const rect = canvas.getBoundingClientRect()
  return {
    x: ((event.clientX - rect.left) * W) / rect.width,
    y: ((event.clientY - rect.top) * H) / rect.height,
  }
}

function down(event: PointerEvent) {
  current = { color: color.value, width: lineWidth.value, points: [pos(event)] }
  canvasRef.value?.setPointerCapture(event.pointerId)
  redraw()
}

function move(event: PointerEvent) {
  if (!current) return
  current.points.push(pos(event))
  redraw()
}

function up() {
  if (current && current.points.length > 1) strokes.value.push(current)
  current = null
  redraw()
}

function redraw() {
  if (!ctx) return
  ctx.clearRect(0, 0, W, H)
  const all = current ? [...strokes.value, current] : strokes.value
  for (const stroke of all) {
    ctx.strokeStyle = stroke.color
    ctx.lineWidth = stroke.width
    ctx.beginPath()
    stroke.points.forEach((point, index) => {
      if (index === 0) ctx!.moveTo(point.x, point.y)
      else ctx!.lineTo(point.x, point.y)
    })
    ctx.stroke()
  }
}

function undo() {
  strokes.value.pop()
  redraw()
}

function clearAll() {
  strokes.value = []
  current = null
  redraw()
}

function download() {
  const canvas = canvasRef.value
  if (!canvas) return
  const link = document.createElement('a')
  link.download = 'inkforge-logo-sketch.png'
  link.href = canvas.toDataURL('image/png')
  link.click()
}

onMounted(setup)
</script>

<template>
  <div class="page">
    <div class="ink-page-head">
      <span class="ink-page-icon"><InkIcon name="style" :size="24" /></span>
      <span class="ink-page-title">Logo 草图</span>
    </div>

    <section class="ink-card board">
      <div class="toolbar">
        <div class="tools">
          <button class="dot ink" :class="{ on: color === '#2c3a3f' }" @click="color = '#2c3a3f'" />
          <button class="dot red" :class="{ on: color === '#b84a3f' }" @click="color = '#b84a3f'" />
          <button
            v-for="w in [3, 6, 10]"
            :key="w"
            class="width"
            :class="{ on: lineWidth === w }"
            @click="lineWidth = w"
          >
            <span :style="{ width: `${w}px` }" />
          </button>
        </div>
        <div class="tools">
          <button class="btn ghost" @click="undo">撤销</button>
          <button class="btn ghost" @click="clearAll">清空</button>
          <button class="btn primary" @click="download">
            <InkIcon name="plus" :size="15" />
            下载草图
          </button>
        </div>
      </div>

      <canvas
        ref="canvasRef"
        class="canvas"
        @pointerdown.prevent="down"
        @pointermove.prevent="move"
        @pointerup.prevent="up"
        @pointercancel.prevent="up"
      />
    </section>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.board {
  padding: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.tools {
  display: flex;
  align-items: center;
  gap: 8px;
}

.dot {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  border: 2px solid transparent;
  cursor: pointer;
}

.dot.ink {
  background: #2c3a3f;
}

.dot.red {
  background: #b84a3f;
}

.dot.on {
  border-color: #d9a441;
}

.width {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border-radius: 6px;
  border: 1px solid #d8c9a8;
  background: rgba(255, 253, 247, 0.8);
  cursor: pointer;
}

.width span {
  display: block;
  height: 2px;
  border-radius: 2px;
  background: #5c6b6f;
}

.width.on {
  border-color: #b07a2e;
  background: #fff8e9;
}

.canvas {
  display: block;
  width: 100%;
  max-width: 640px;
  height: auto;
  aspect-ratio: 640 / 440;
  margin: 0 auto;
  border-radius: 8px;
  border: 1px solid #d9cdb4;
  background:
    radial-gradient(ellipse at 50% 0%, rgba(217, 154, 62, 0.06), transparent 60%),
    #fdfaf3;
  box-shadow: inset 0 2px 8px rgba(90, 70, 40, 0.08);
  touch-action: none;
  cursor: crosshair;
}

.btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 16px;
  border: none;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.btn.primary {
  color: #fff6e9;
  background: linear-gradient(180deg, #c05a46, #a63a2c 60%, #8f3128);
  border: 1px solid #8f3128;
  box-shadow: 0 2px 0 #7f2e25;
}

.btn.ghost {
  color: #5c6b6f;
  background: transparent;
  border: 1px solid #d8c9a8;
}

.btn.ghost:hover {
  background: rgba(53, 106, 114, 0.06);
}
</style>