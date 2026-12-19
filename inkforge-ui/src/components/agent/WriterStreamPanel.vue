<script setup lang="ts">
import { computed, ref } from 'vue'
import { useMessage } from 'naive-ui'
import { agentApi, type WriterResult } from '../../api/modules/agent'
import { openTaskStream } from '../../api/sse'

const props = defineProps<{ manuscriptId: number }>()
const emit = defineEmits<{ applied: [] }>()
const message = useMessage()

type Phase = 'idle' | 'thinking' | 'generating' | 'done' | 'applied' | 'error'

const instruction = ref('')
const phase = ref<Phase>('idle')
const notice = ref('')
const paragraphs = ref<{ idx: number; text: string }[]>([])
const donePayload = ref<{ runId: number } | null>(null)
const violations = ref<string[]>([])

const phaseLabel = computed(() => {
  switch (phase.value) {
    case 'thinking':
      return '思考中'
    case 'generating':
      return '写作中'
    case 'done':
      return '已生成'
    case 'applied':
      return '已写入稿件'
    case 'error':
      return '生成失败'
    default:
      return ''
  }
})

const generating = computed(() => phase.value === 'thinking' || phase.value === 'generating')

const fullText = computed(() =>
  paragraphs.value.map(p => p.text).join('\n'),
)

function start() {
  if (!instruction.value.trim()) {
    message.warning('先写一句生成指令')
    return
  }
  paragraphs.value = []
  notice.value = ''
  violations.value = []
  donePayload.value = null
  phase.value = 'thinking'

  openTaskStream(
    '/api/agents/writer/run',
    { instruction: instruction.value, manuscriptId: props.manuscriptId },
    (event, data) => {
      let payload: Record<string, unknown> = {}
      try {
        payload = JSON.parse(data)
      } catch {
        return
      }
      if (event === 'NOTICE') {
        notice.value = String(payload.kind ?? '')
      } else if (event === 'STAGE') {
        phase.value = payload.stage === 'GENERATING' ? 'generating' : 'thinking'
      } else if (event === 'DELTA') {
        const idx = Number(payload.paragraph)
        const text = String(payload.text)
        const last = paragraphs.value[paragraphs.value.length - 1]
        if (last && last.idx === idx) {
          last.text += text
        } else {
          paragraphs.value.push({ idx, text })
        }
      } else if (event === 'DONE') {
        phase.value = 'done'
        donePayload.value = { runId: Number(payload.runId) }
      } else if (event === 'ERROR') {
        phase.value = 'error'
        message.error(String(payload.msg ?? '生成失败'))
      }
    },
  )
}

async function applyToManuscript() {
  try {
    const result: WriterResult = await agentApi.writerApply({
      manuscriptId: props.manuscriptId,
      content: fullText.value,
    })
    violations.value = result.violations
    phase.value = 'applied'
    emit('applied')
  } catch {
    // 拦截器已提示
  }
}
</script>

<template>
  <div class="panel">
    <textarea
      v-model="instruction"
      class="prompt-input"
      rows="2"
      placeholder="写什么？一句话描述选题与角度"
      :disabled="generating || phase === 'applied'"
    />
    <div class="actions">
      <span v-if="phaseLabel" class="phase">{{ phaseLabel }}</span>
      <span class="spacer" />
      <button
        v-if="phase === 'done'"
        class="btn ghost"
        @click="start"
      >重新生成</button>
      <button
        class="btn primary"
        :disabled="generating || phase === 'applied' || !instruction.trim()"
        @click="start"
      >{{ generating ? '生成中' : phase === 'idle' ? '生成' : phase === 'done' ? '重新生成' : '生成' }}</button>
    </div>

    <div v-if="notice" class="notice">本次未注入个人风格</div>

    <div v-if="paragraphs.length" class="stream-area">
      <div
        v-for="p in paragraphs"
        :key="p.idx"
        class="stream-para"
      >{{ p.text }}<span v-if="generating && p === paragraphs[paragraphs.length - 1]" class="cursor">▍</span></div>
    </div>

    <div v-if="violations.length" class="violations">
      <div v-for="v in violations" :key="v" class="violation-item">{{ v }}</div>
    </div>

    <button
      v-if="phase === 'done' || phase === 'applied'"
      class="btn apply"
      :disabled="phase === 'applied'"
      @click="applyToManuscript"
    >{{ phase === 'applied' ? '已写入稿件' : '写入稿件' }}</button>
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.prompt-input {
  width: 100%;
  padding: 10px 14px;
  border: 1px solid #e9edf2;
  border-radius: 8px;
  background: #fff;
  font-size: 13px;
  line-height: 1.6;
  resize: none;
  outline: none;
  transition: border-color 0.2s;
}

.prompt-input:focus {
  border-color: #3370ff;
}

.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.phase {
  font-size: 12px;
  color: #3370ff;
}

.phase::before {
  content: '';
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
  margin-right: 6px;
  animation: pulse 1.2s ease-in-out infinite;
}

@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.3;
  }
}

.spacer {
  flex: 1;
}

.btn {
  border: none;
  border-radius: 8px;
  padding: 7px 18px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}

.btn.primary {
  background: #3370ff;
  color: #fff;
}

.btn.primary:hover:not(:disabled) {
  background: #2657c9;
}

.btn.primary:disabled {
  background: #c3d3f7;
  cursor: not-allowed;
}

.btn.ghost {
  background: transparent;
  color: #64748b;
}

.btn.ghost:hover {
  background: #f1f5f9;
}

.btn.apply {
  width: 100%;
  background: #10b981;
  color: #fff;
  font-weight: 600;
}

.btn.apply:disabled {
  background: #a7e3cd;
  cursor: default;
}

.notice {
  padding: 8px 12px;
  border-radius: 8px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  color: #92400e;
  font-size: 12px;
}

.stream-area {
  padding: 16px;
  border-radius: 12px;
  background: #f8fafc;
  border: 1px solid #e9edf2;
  line-height: 1.85;
  font-size: 13px;
  color: #1f2d3d;
  max-height: 320px;
  overflow-y: auto;
}

.stream-para {
  margin-bottom: 10px;
  animation: fade-up 0.35s ease;
}

@keyframes fade-up {
  from {
    opacity: 0;
    transform: translateY(4px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.cursor {
  color: #3370ff;
  animation: blink 0.9s step-end infinite;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

.violations {
  border-radius: 8px;
  background: #fff7ed;
  border: 1px solid #fed7aa;
  padding: 10px 12px;
}

.violation-item {
  font-size: 12px;
  color: #9a3412;
  line-height: 1.7;
}
</style>