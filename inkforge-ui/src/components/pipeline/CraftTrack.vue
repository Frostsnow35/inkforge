<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useMessage } from 'naive-ui'
import WorkshopLamp from './WorkshopLamp.vue'
const props = defineProps<{
  steps: Array<{ type: string; name: string; status: string }>
  running: boolean
  active: boolean
  locked: boolean
  saved: boolean
}>()
const emit = defineEmits<{ choose: [type: string] }>()
const roles = ['策划','策划','执笔','校阅','我','我']
const labels: Record<string,string> = { DONE:'完成', FAILED:'失败', INTERRUPTED:'暂停', RUNNING:'进行中', PENDING:'候场', SKIPPED:'跳过' }
const message = useMessage()
const lamps = computed(() => [...props.steps, { type: 'RETRO', name: '复盘', status: props.saved ? 'DONE' : 'PENDING' }])
function available(step: typeof lamps.value[number]) {
  return step.status === 'DONE' || (step.type === 'RETRO' && props.steps.at(-1)?.status === 'DONE')
}
function inspect(step: typeof lamps.value[number]) {
  if (!available(step)) return message.info('本次尚未完成此环节')
  emit('choose', step.type)
}

const track = ref<HTMLElement>()
const target = computed(() => props.running ? props.steps.findIndex(s => s.status === 'RUNNING') : -1)
const source = computed(() => props.steps.slice(0, Math.max(0, target.value)).map(s => s.status).lastIndexOf('DONE'))
const path = ref('')
// Use the untransformed button boxes so hovering cannot steer the embers.
function measure() {
  const buttons = track.value?.querySelectorAll('button')
  const a = buttons?.[source.value], b = buttons?.[target.value]
  if (!a || !b) { path.value = ''; return }
  const height = (el: HTMLElement) => el.offsetTop + el.querySelector<HTMLElement>('.silk')!.offsetTop + el.children[0].clientHeight * .4
  const x = a.offsetLeft + a.offsetWidth * .86, y = height(a)
  const end = b.offsetLeft + b.offsetWidth * .14, dy = height(b) - y
  const span = end - x, bend = Math.min(46, span * .32)
  path.value = `M ${x} ${y} c ${span*.38} ${bend} ${span*.65} ${dy-bend*.7} ${span} ${dy}`
}
let observer: ResizeObserver
onMounted(() => {
  observer = new ResizeObserver(measure)
  observer.observe(track.value!)
  track.value!.querySelectorAll('button').forEach(el => observer.observe(el))
  measure()
})
onUnmounted(() => observer.disconnect())
watch([source, target], measure, { flush: 'post' })
</script>

<template>
  <div ref="track" class="track" aria-label="创作工序" role="group">
    <button v-for="(step,i) in lamps" :key="step.type" :class="active && step.status"
      :title="roles[i] + ' · ' + step.name + (step.type === 'RETRO' && available(step) ? ' · 自愿复盘' : step.status === 'DONE' ? ' · 查看成果' : ' · 本次尚未完成此环节')"
      :aria-disabled="locked || !available(step)" :disabled="locked" @click="inspect(step)">
      <WorkshopLamp :status="step.status" :order="i+1" :label="step.name" />
      <small v-if="active">{{ step.type === 'RETRO' && !saved ? '可选' : step.status === 'RUNNING' && !running ? '待续' : labels[step.status] }}</small>
    </button>
    <div v-if="path" :key="path" class="embers" aria-hidden="true" :style="{ '--flight': `path('${path}')` }">
      <i v-for="n in 9" :key="n" :style="{ animationDelay: `${-n * .21}s` }" />
    </div>
  </div>
</template>

<style scoped>
.track{position:relative;display:grid;grid-template-columns:repeat(3,1fr) 1.45fr repeat(3,1fr);width:100%;align-items:start;isolation:isolate}
button{--cord:clamp(18px,3vh,42px);border:none;position:relative;display:grid;justify-items:center;padding:var(--cord) 0 0;margin:0 auto;background:none;cursor:pointer;min-width:0;width:min(7.1vw,11vh,115px);transform-origin:50% 0;align-self:start;color:#fff0ce}
button:nth-child(4){grid-column:5}
button:nth-child(2),button:nth-child(5){--cord:clamp(32px,5.2vh,67px)}
button:nth-child(3),button:nth-child(4){--cord:clamp(12px,1.6vh,24px)}
button::before{content:'';position:absolute;inset:0 auto auto 50%;width:3px;height:calc(var(--cord) + 4px);background:linear-gradient(90deg,#421c0e,#c9854a,#5a2d12)}
small{font:600 15px/1.65 sans-serif;white-space:nowrap;text-shadow:0 1px 3px #080f15,0 0 6px #000;background:radial-gradient(ellipse,#081828db,transparent 70%);width:100%}
.RUNNING small{color:#ffdb80}.FAILED small{color:#ffac93}
button:focus-visible{outline-offset:1px;outline:2px solid #ffdc97}
@media(prefers-reduced-motion:no-preference){button{transition:transform .35s}button.DONE:hover{transform:rotate(3deg)}button.DONE:nth-child(even):hover{transform:rotate(-3deg)}}
@media(max-width:1000px){.track{grid-template-columns:repeat(3,1fr) .8fr repeat(3,1fr)}button{width:min(10vw,12vh)}}
@media(max-width:680px){.track{grid-template-columns:repeat(6,1fr)}button:nth-child(4){grid-column:auto}button{width:14vw}small{font-size:14px}}
button[aria-disabled=true]{cursor:default}
.embers{position:absolute;inset:0;pointer-events:none}
.embers i{position:absolute;top:0;left:0;offset-path:var(--flight);width:5px;height:4px;border-radius:50%;background:#fff7bd;box-shadow:0 0 5px 2px #ffb63d,0 0 12px 4px #ff671f99;animation:drift 1.89s linear infinite}
.embers i:nth-child(3n){offset-anchor:50% -5px;width:3px;height:3px}
.embers i:nth-child(3n+1){offset-anchor:50% 8px;width:2px;height:2px}
.embers i:nth-child(3n+2)::before{content:'';position:absolute;inset:1px 2px 1px -19px;background:linear-gradient(90deg,transparent,#ffae36,#fff7bd)}
@keyframes drift{0%{offset-distance:0%;opacity:0}16%,78%{opacity:1}100%{offset-distance:100%;opacity:0}}
@media(prefers-reduced-motion:reduce){.embers i{animation:none;offset-distance:65%}.embers i:not(:nth-child(2)){display:none}}
</style>
