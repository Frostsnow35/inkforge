<script setup lang="ts">
import { computed, ref } from 'vue'
import { useMessage } from 'naive-ui'
import { agentApi } from '../../api/modules/agent'
import { openTaskStream } from '../../api/sse'
import InkIcon from '../icons/InkIcon.vue'

const props = defineProps<{ manuscriptId: number; sourceText: string }>()
const emit = defineEmits<{ applied: [] }>()
const message = useMessage()

type Phase = 'idle' | 'thinking' | 'generating' | 'done' | 'applied' | 'error'

/**
 * 五套预设写作模板（来源：高星公开提示词库，已按「作者主体性」改写）：
 * 模板只负责组织与表达，不得替作者虚构经历、数据或结论。
 */
const templates = [
  {
    id: 'continue',
    name: '文章续写',
    level: '作者先写',
    prompt:
      '在作者提供的开头、观点与素材基础上续写。不得虚构作者未提供的经历、数据、案例或结论；'
      + '保持作者的语气、立场与个人细节，只补足结构与表达。',
  },
  {
    id: 'polish',
    name: '写作助理',
    level: '润色',
    prompt:
      '只做语言编辑：修正语法、拆分长句、减少重复、提升清晰度与可读性。'
      + '不改变作者观点，不添加新事实，不把作者的个人经历改写成泛泛而谈的结论。',
  },
  {
    id: 'xiaohongshu',
    name: '小红书表达',
    level: '平台改写',
    prompt:
      '在不改变作者原意与事实的前提下，把作者素材组织成小红书表达：钩子开头、短句、适量 emoji、'
      + '结尾互动。不得编造数据、经历或效果；没有素材支撑的结论必须删掉。',
  },
  {
    id: 'professional',
    name: '专业严谨',
    level: '技术润色',
    prompt:
      '以技术审阅者的标准提升逻辑、术语准确性与论证完整性。不确定的内容标注为不确定，'
      + '不得编造来源或数据；保留作者的个人判断与经验。',
  },
  {
    id: 'script',
    name: '口播脚本',
    level: '口语化',
    prompt:
      '把作者素材改写为可朗读的口播脚本：短句、自然过渡、口语化。保留作者的观点与个人经历，'
      + '不添加未提供的案例，不夸大效果。',
  },
]

const templateId = ref('continue')
const activeTemplate = computed(
  () => templates.find(t => t.id === templateId.value) ?? templates[0],
)

const instruction = ref('')
const phase = ref<Phase>('idle')
const notice = ref('')
const paragraphs = ref<{ idx: number; text: string }[]>([])
const applying = ref(false)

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
    message.warning('写一句选题与角度')
    return
  }
  const composed = [
    `【写作模板】${activeTemplate.value.prompt}`,
    props.sourceText ? `【作者原稿，仅作为素材】\n${props.sourceText}` : '',
    `【本轮写作要求，返回完整稿件】\n${instruction.value.trim()}`,
  ].join('\n\n')
  paragraphs.value = []
  notice.value = ''
  phase.value = 'thinking'

  openTaskStream(
    '/api/agents/writer/run',
    { instruction: composed, manuscriptId: props.manuscriptId },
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
      } else if (event === 'ERROR') {
        phase.value = 'error'
        message.error(String(payload.msg ?? '生成失败'))
      }
    },
  )
}

async function applyToManuscript() {
  if (applying.value || phase.value !== 'done') return
  if (props.sourceText && !window.confirm('将用这版替换当前稿件的标题、正文和标签，确定采用？')) return
  applying.value = true
  try {
    await agentApi.writerApply({ manuscriptId: props.manuscriptId, content: fullText.value })
    phase.value = 'applied'
    emit('applied')
  } catch { /* 保留候选稿，允许重试 */ }
  finally { applying.value = false }
}
</script>

<template>
  <div class="panel">
    <div class="panel-head">
      <span class="panel-badge"><InkIcon name="style" :size="16" /></span>
      <div class="panel-title">
        <span class="panel-name">写稿台</span>

      </div>
    </div>

    <div class="templates">
      <button
        v-for="t in templates"
        :key="t.id"
        class="template"
        :class="{ on: templateId === t.id }"
        :disabled="generating || applying || phase === 'applied'"
        @click="templateId = t.id"
      >
        <span class="template-name">{{ t.name }}</span>
        <span class="template-level">{{ t.level }}</span>
      </button>
    </div>

    <label class="field">
      <span class="field-label">{{ sourceText ? '想怎么调整这篇稿子？' : '想写什么？' }}</span>
      <textarea
        v-model="instruction"
        class="prompt-input"
        rows="3"
        placeholder="告诉砚生写给谁、想说什么，或哪些话不要改。"
        :disabled="generating || applying || phase === 'applied'"
      />
    </label>

    <div class="actions">
      <span v-if="phaseLabel" class="phase" :class="phase">{{ phaseLabel }}</span>
      <span class="spacer" />
      <button
        class="btn primary"
        :disabled="generating || applying || phase === 'applied' || !instruction.trim()"
        @click="start"
      >
        <InkIcon name="spark" :size="15" />
        {{ generating ? '生成中' : phase === 'done' ? '重新生成' : '生成' }}
      </button>
    </div>

    <div v-if="notice" class="notice">
      <InkIcon name="alert" :size="14" />
      本次未注入个人风格
    </div>

    <p v-if="phase === 'done'">这是试写稿，还没有改动原文。可以直接编辑，再决定要不要采用。</p>
    <div v-if="paragraphs.length" class="stream-area">
      <div v-for="p in paragraphs" :key="p.idx" class="stream-para">
        <template v-if="phase === 'done' || phase === 'applied'">
          <textarea
            v-model="p.text"
            class="para-edit"
            rows="3"
            :readonly="applying || phase === 'applied'"
          />
        </template>
        <template v-else>
          {{ p.text }}<span v-if="generating && p === paragraphs[paragraphs.length - 1]" class="cursor">▍</span>
        </template>
      </div>
    </div>

    <button
      v-if="phase === 'done' || phase === 'applied'"
      class="btn apply"
      :disabled="applying || phase === 'applied'"
      @click="applyToManuscript"
    >{{ phase === 'applied' ? '已采用' : applying ? '正在写入…' : '采用这版写入稿件' }}</button>
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.panel-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.panel-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 11px;
  color: #356a72;
  background: linear-gradient(140deg, #eef3ff, #f7faff);
  border: 1px solid #e3ebfb;
}

.panel-title {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.panel-name {
  font-size: 14px;
  font-weight: 700;
  color: #2c3a3f;
}

.panel-sub {
  font-size: 11.5px;
  color: #a6b2c2;
}

/* ---------------- 模板与作者素材 ---------------- */
.templates {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.template {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 1px;
  padding: 6px 12px;
  border: 1px solid #d8c9a8;
  border-radius: 8px;
  background: rgba(255, 253, 247, 0.7);
  cursor: pointer;
  transition: border-color 0.18s ease, background 0.18s ease;
}

.template.on {
  border-color: #b07a2e;
  background: #fff8e9;
  box-shadow: inset 0 0 0 1px rgba(217, 154, 62, 0.35);
}

.template:disabled {
  opacity: 0.5;
  cursor: default;
}

.template-name {
  font-size: 13px;
  font-weight: 600;
  color: #2c3a3f;
}

.template-level {
  font-size: 11px;
  color: #8a7a5f;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.field-label {
  font-size: 12.5px;
  letter-spacing: 0.5px;
  color: #7a878a;
}

.prompt-input {
  width: 100%;
  padding: 8px 4px;
  border: none;
  border-bottom: 1.5px solid #c9b998;
  border-radius: 0;
  background: transparent;
  font-size: 14px;
  font-family: var(--serif);
  letter-spacing: 0.5px;
  color: var(--ink);
  line-height: 1.7;
  resize: none;
  outline: none;
  transition: border-color 0.25s ease, box-shadow 0.25s ease;
}

.prompt-input::placeholder {
  color: #b6aa93;
}

.prompt-input:focus {
  border-bottom-color: #b07a2e;
  background: transparent;
  box-shadow: 0 4px 10px -8px rgba(217, 154, 62, 0.9);
}

.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.phase {
  display: inline-flex;
  align-items: center;
  font-size: 12px;
  color: #356a72;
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

.phase.done,
.phase.applied {
  color: #10b981;
}

.phase.error {
  color: #ef4444;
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
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 18px;
  font-size: 13px;
  font-weight: 600;
  color: #fff6e9;
  background: linear-gradient(180deg, #c96652, #ab4638 58%, #8f3128);
  border: 1px solid #7f2e25;
  border-radius: 8px 11px 7px 12px / 11px 7px 12px 8px;
  box-shadow:
    0 3px 0 #7f2e25,
    0 7px 16px -8px rgba(143, 49, 40, 0.5);
  cursor: pointer;
  transition: transform 0.16s ease, filter 0.16s ease;
}

.btn:hover:not(:disabled) {
  transform: translateY(-1px);
  filter: brightness(1.06);
}

.btn:active:not(:disabled) {
  transform: translateY(2px);
  box-shadow: 0 1px 0 #7f2e25;
}

.btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
  box-shadow: none;
}

.btn.primary {
  color: #fff6e9;
}

.btn.ghost {
  color: #5c6b6f;
  background: transparent;
  border-color: transparent;
  box-shadow: none;
}

.btn.ghost:hover:not(:disabled) {
  background: rgba(53, 106, 114, 0.08);
  color: #356a72;
}

.btn.apply {
  width: 100%;
  justify-content: center;
  background: linear-gradient(180deg, #6fa07a, #5d8a68 58%, #4a7354);
  border-color: #4a7354;
  box-shadow:
    0 3px 0 #3d6046,
    0 7px 16px -8px rgba(93, 138, 104, 0.5);
}

.btn.apply:disabled {
  opacity: 0.55;
  cursor: default;
}

.notice {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  border-radius: 9px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  color: #92400e;
  font-size: 12px;
}

.stream-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 26px 12px;
  border: 1px dashed #dde5f0;
  border-radius: 12px;
  background: #fbfcfe;
  color: #a6b2c2;
  font-size: 12px;
}

.stream-area {
  position: relative;
  padding: 16px 18px;
  border-radius: 12px;
  background: linear-gradient(180deg, #fbfcff, #f8fafc);
  border: 1px solid #eaeff7;
  line-height: 1.85;
  font-size: 13px;
  color: #2c3a3f;
  max-height: 320px;
  overflow-y: auto;
}

.stream-area::before {
  content: '';
  position: absolute;
  left: 0;
  top: 14px;
  bottom: 14px;
  width: 3px;
  border-radius: 3px;
  background: linear-gradient(#dbe6fb, #eef3ff);
}

.stream-para {
  margin-bottom: 10px;
  animation: fade-up 0.35s ease;
}

.para-edit {
  width: 100%;
  padding: 8px 10px;
  border: 1px solid #d8c9a8;
  border-radius: 8px;
  background: #e8dcc5;
  font-family:
    -apple-system, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif;
  font-size: 14px;
  line-height: 1.8;
  color: #2c3a3f;
  resize: vertical;
  outline: none;
}

.para-edit:focus {
  border-color: #b07a2e;
}

.para-edit[readonly] {
  background: rgba(247, 242, 231, 0.6);
  color: #5c6b6f;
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
  color: #356a72;
  animation: blink 0.9s step-end infinite;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

</style>