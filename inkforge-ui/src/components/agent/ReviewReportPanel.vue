<script setup lang="ts">
import { computed, ref } from 'vue'
import { agentApi, type Draft, type ReviewReportItem } from '../../api/modules/agent'

const props = defineProps<{ items: ReviewReportItem[]; draft?: Draft; id?: number; disabled?: boolean }>()
const emit = defineEmits<{ apply: [draft: Draft, instruction: string]; pending: [value: boolean] }>()
const direction = ref('')
const busy = ref(false)
const candidate = ref<Draft>()
const requested = ref('')
const baseline = ref('')
const stale = computed(() => requested.value !== direction.value.trim() || baseline.value !== JSON.stringify(props.draft))
const labels: Record<string, string> = {
  FactualityRule: '核实细节', PlatformKeywordRule: '留意措辞', TitleHookRule: '换个标题',
  ColloquialRule: '润色语气', StyleMatchRule: '调整节奏', TagRelevanceRule: '贴近主题',
}
const creative = ['FactualityRule', 'PlatformKeywordRule', 'ColloquialRule', 'TitleHookRule', 'StyleMatchRule', 'TagRelevanceRule']
const notes = computed(() => {
  const usable = props.items.filter(i => ['WARN', 'FAIL'].includes(i.conclusion) && i.suggestion && i.suggestion !== '-')
  const result = creative.flatMap(key => usable.filter(i => i.ruleId === key).map(i => ({
    label: labels[key], text: i.suggestion, context: i.ruleId === 'TitleHookRule' ? '' : i.problem,
    quote: i.location && i.location !== '-' ? i.location : '',
  })))
  if (usable.some(i => i.ruleId === 'SubstanceRule')) {
    result.push({label: '补一个细节', context: '', quote: '', text: '如果想让读者更靠近你，试着在最想强调的那句话后面，补一个真实的动作、场景或当时的念头。也可以保留现在的留白。'})
  }
  return result
})
function add(text: string) {
  direction.value = [direction.value.trim(), text].filter(Boolean).join('\n')
  emit('pending', true)
}
async function preview() {
  if (!props.id || !props.draft || !direction.value.trim() || busy.value) return
  busy.value = true
  requested.value = direction.value.trim()
  baseline.value = JSON.stringify(props.draft)
  candidate.value = undefined
  try { candidate.value = await agentApi.preview(props.id, props.draft, direction.value.trim()) }
  catch { /* 请求层提示错误，保留作者输入 */ }
  finally { busy.value = false }
}
function clear() {
  candidate.value = undefined
  direction.value = ''
  emit('pending', false)
}
function apply() {
  if (!candidate.value || stale.value) return
  emit('apply', candidate.value, requested.value)
  clear()
}
</script>

<template>
  <div class="reading">
    <strong>读完这一版，像你想说的话吗？</strong>
    <p>建议只供参考。你可以保留原文，也可以只改一处。</p>
    <article v-for="note in notes" :key="note.label">
      <b>{{ note.label }}</b><span v-if="note.quote"> · {{ note.quote }}</span>
      <p v-if="note.context">{{ note.context }}</p>
      <p>{{ note.text }}</p>
      <button v-if="draft" :disabled="disabled || busy" @click="add([note.quote, note.text].filter(Boolean).join('：'))">加入改稿要求</button>
    </article>
    <p v-if="items.some(i => i.conclusion === 'FAILED')">部分试读建议暂时不可用，不影响你继续创作。</p>
    <p v-else-if="!notes.length">这次没有额外建议。</p>
    <template v-if="draft && id">
      <label>你想改哪里？哪些话一定要留下？
        <textarea v-model="direction" rows="3" :disabled="disabled || busy" placeholder="比如：只改结尾。不要总结道理，留下那句‘我还是有点想家’。" @input="emit('pending', true)" />
      </label>
      <button :disabled="disabled || busy || !direction.trim()" @click="preview">{{ busy ? '正在试写…' : '让 AI 试改一版' }}</button>
      <button v-if="candidate || direction" :disabled="busy || disabled" @click="clear">放弃这次试改</button>
      <article v-if="candidate" aria-live="polite">
        <b>候选稿 · 尚未采用</b>
        <h3>{{ candidate.title }}</h3><p>{{ candidate.content }}</p><p>{{ candidate.tags.join(' ') }}</p>
        <p v-if="stale">原稿或改稿要求已变动，请按新稿重新试改。</p>
        <button :disabled="disabled || stale" @click="apply">采用这版，继续编辑</button>
      </article>
    </template>
  </div>
</template>

<style scoped>
.reading { line-height:1.8; overflow-wrap:anywhere; min-width:0 }
p { white-space:pre-wrap; margin:.4em 0 }
article { margin:14px 0; padding:12px 16px; border-left:3px solid #65928b; background:#658b8210 }
label {display:block; font-weight:600; margin-top:18px}
textarea {display:block; box-sizing:border-box; width:100%; padding:12px; border:1px solid #93aba6; border-radius:10px; margin:8px 0; font:inherit; font-weight:400; resize:vertical; color:inherit; background:#e7d8ba}
button {color:#245e56; border:1px solid #aac4be; border-radius:9px; padding:6px 12px; background:#dce1ce; font:inherit; cursor:pointer; margin:4px 8px 4px 0}
button:disabled {opacity:.55;cursor:default}
</style>
