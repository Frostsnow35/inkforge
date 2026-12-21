<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { MemoryItem } from '../../api/modules/ops'
import { builtIn, catalog, communitySkills, configured, stages, type Library, type Mode, type Stage } from './skills'

const props = defineProps<{library: Library; memories: MemoryItem[]}>()
const pinned = defineModel<number[]>('pinned', { required: true })
const emit = defineEmits<{change:[value: Library]; close:[]}>()
const dialog = ref<HTMLDialogElement>()
const tab = ref<'modes'|'all'|'installed'|'preferences'>('modes')
const query = ref('')
const modes = computed(() => configured(props.library))
const selectedMode = ref(props.library.current)
const mode = computed(() => modes.value.find(m => m.id === selectedMode.value) ?? builtIn)
const editing = ref(false)
const name = ref('')
const recipe = ref({ ...mode.value.recipe })
const stageOptions = computed(() => catalog.filter(s => !props.library.disabled.includes(s.id)))
function customize(m: Mode) {
  name.value = m.id === 'custom' ? m.name : '我的' + m.name
  recipe.value = { ...m.recipe }
  editing.value = true
}
function insert(stage: Stage, event: Event) {
  const input = event.target as HTMLSelectElement
  if (input.value) recipe.value[stage] = input.value
  input.value = ''
}
function useMode() {
  if (editing.value) {
    const custom: Mode = { id: 'custom', name: name.value.trim(), hint: '我的自定义写作流程', recipe: { ...recipe.value } }
    emit('change', { ...props.library, custom, current: 'custom' })
    selectedMode.value = 'custom'
    editing.value = false
  } else emit('change', { ...props.library, current: mode.value.id })
}

const chosen = ref(props.library.current === builtIn.id ? catalog[0]!.id : props.library.current)
const list = computed(() => [...catalog, builtIn].filter(skill => {
  const installed = props.library.installed.includes(skill.id) || skill.id === builtIn.id
  if (tab.value === 'installed' && !installed) return false
  const author = communitySkills.find(item => item.id === skill.id)?.author ?? '墨坊'
  return `${skill.name} ${skill.id} ${author} ${skill.hint}`.toLowerCase().includes(query.value.trim().toLowerCase())
}))
const current = computed(() => list.value.find(item => item.id === chosen.value) ?? list.value[0])
const source = computed(() => communitySkills.find(item => item.id === current.value?.id))
const base = computed(() => current.value?.id === builtIn.id)
const installed = computed(() => base.value || props.library.installed.includes(current.value?.id ?? ''))
const disabled = computed(() => props.library.disabled.includes(current.value?.id ?? ''))
const applied = computed(() => props.library.current === current.value?.id)
const confirming = ref(false)
watch([current,tab], () => confirming.value = false)
onMounted(() => dialog.value?.showModal())
function change(action: 'install'|'use'|'toggle'|'remove') {
  const id = current.value?.id
  if (!id) return
  const next = {...props.library}
  if (action === 'install' && !installed.value) next.installed = [...next.installed, id]
  if (action === 'use' && installed.value && !disabled.value) next.current = id
  if (action === 'toggle' && !base.value) next.disabled = disabled.value
    ? next.disabled.filter(item => item !== id) : [...next.disabled, id]
  if (action === 'remove' && !base.value) {
    next.installed = next.installed.filter(item => item !== id)
    next.disabled = next.disabled.filter(item => item !== id)
  }
  if (action === 'remove' || next.disabled.includes(id)) {
    if (next.current === id) next.current = builtIn.id
  }
  confirming.value = false
  emit('change', next)
}
</script>

<template>
  <dialog ref="dialog" aria-labelledby="skill-title" @cancel.prevent="emit('close')" @click.self="emit('close')">
    <div class="window">
      <header><h2 id="skill-title">技能中心</h2><button aria-label="关闭技能中心" @click="emit('close')">×</button></header>
      <nav aria-label="技能分类">
        <button :aria-pressed="tab === 'modes'" @click="tab = 'modes'">成套模式</button>
        <button :aria-pressed="tab === 'all'" @click="tab = 'all'">单项技能</button>
        <button :aria-pressed="tab === 'installed'" @click="tab = 'installed'">已安装 · {{ library.installed.length + 1 }}</button>
        <button :aria-pressed="tab === 'preferences'" @click="tab = 'preferences'">本篇偏好 · {{ pinned.length }}</button>
      </nav>
      <div v-if="tab === 'modes'" class="layout">
        <div class="browser"><div class="list">
          <button v-for="m in modes" :key="m.id" :disabled="editing" :aria-pressed="mode.id === m.id" @click="selectedMode = m.id">
            {{ m.name }}<small>{{ library.current === m.id ? '使用中' : m.sources ? 'GitHub 摘编' : m.id === 'custom' ? '自配' : '墨坊' }}</small>
          </button>
        </div></div>
        <article>
          <template v-if="editing">
            <input v-model="name" aria-label="模式名称" maxlength="24" />
            <p>可选用现有笔法，也可粘贴自己的写作提示词。只使用文字，不运行脚本。保存会替换本浏览器的自配模式。</p>
          </template>
          <template v-else><h3>{{ mode.name }}</h3><p class="by">{{ mode.hint }}</p></template>
          <div class="actions">
            <button class="main" :disabled="editing ? !name.trim() || stages.some(stage => !recipe[stage].trim()) : mode.id === library.current" @click="useMode">{{ editing ? '保存并使用' : mode.id === library.current ? '正在使用' : '用这套写' }}</button>
            <button v-if="editing" @click="editing = false">取消</button>
            <button v-else @click="customize(mode)">按环节自配</button>
          </div>
          <div v-for="stage in stages" :key="stage" class="stage">
            <h4>{{ stage }}</h4>
            <template v-if="editing">
              <select :aria-label="stage + '选择笔法'" @change="insert(stage, $event)">
                <option value="">换一种笔法…</option>
                <optgroup label="成套模式"><option v-for="m in modes" :key="m.id" :value="m.recipe[stage]">{{ m.name }}</option></optgroup>
                <optgroup label="单项技能"><option v-for="s in stageOptions" :key="s.id" :value="s.hint">{{ s.name }}</option></optgroup>
              </select>
              <textarea v-model="recipe[stage]" :aria-label="stage + '指令'" rows="3" maxlength="800" />
            </template>
            <p v-else>{{ mode.recipe[stage] }}</p>
          </div>
          <div v-if="mode.sources" class="sources">
            <span v-for="src in communitySkills.filter(s => mode.sources?.includes(s.id))" :key="src.id">
              <a :href="src.source" target="_blank" rel="noopener noreferrer">{{ src.name }} ↗</a> · <a :href="src.license" target="_blank">许可</a>
            </span>
          </div>
        </article>
      </div>
      <div v-else-if="tab === 'preferences'" class="prefs">
        <h3>交给砚生的提醒</h3>
        <p>最多指定三条。未指定时仍保留自动记忆检索。</p>
        <label v-for="m in memories" :key="m.id"><input type="checkbox" v-model="pinned" :value="m.id" :disabled="pinned.length >= 3 && !pinned.includes(m.id)"/> {{ m.content }}</label>
        <RouterLink to="/memory">管理创作记忆 →</RouterLink>
      </div>
      <div v-else class="layout">
        <div class="browser">
          <input v-model="query" type="search" aria-label="搜索技能" placeholder="搜索技能、作者…" />
          <div class="list">
            <button v-for="item in list" :key="item.id" :aria-pressed="current?.id === item.id" @click="chosen = item.id">
              <span>{{ item.name }}</span>
              <small>{{ item.id === library.current ? '使用中' : item.id === builtIn.id ? '内置' : library.disabled.includes(item.id) ? '已停用' : library.installed.includes(item.id) ? '已安装' : '' }}</small>
            </button>
            <p v-if="!list.length">未找到技能</p>
          </div>
        </div>
        <article v-if="current" :key="current.id">
          <h3>{{ current.name }}</h3>
          <p class="by">{{ source ? `${source.author} · GitHub 中文摘编` : '墨坊 · 本地笔法' }}</p>
          <div class="actions" aria-live="polite">
            <button v-if="!installed" class="main" @click="change('install')">安装</button>
            <template v-else-if="confirming">
              <span>卸载「{{ current.name }}」？{{ applied ? '将改用自然分享。' : '' }}</span>
              <button @click="confirming = false">取消</button><button class="remove" @click="change('remove')">确认卸载</button>
            </template>
            <template v-else>
              <button v-if="!disabled" class="main" :disabled="applied" @click="change('use')">{{ applied ? '正在使用' : '在书案使用' }}</button>
              <button v-if="!base" @click="change('toggle')">{{ disabled ? '启用' : '停用' }}</button>
              <button v-if="!base" class="remove" @click="confirming = true">卸载</button>
            </template>
          </div>
          <h4>执笔指令</h4><p>{{ current.hint }}</p>
          <div v-if="source" class="sources"><a :href="source.source" target="_blank" rel="noopener noreferrer">查看来源 ↗</a><a :href="source.license" target="_blank" rel="noopener">MIT 许可</a></div>
        </article>
        <p v-else class="empty">换个关键词，或在「浏览」中查找。</p>
      </div>
      <footer><span>仅保存在此浏览器 · 当前：{{ [...catalog,...modes].find(s => s.id === library.current)?.name }}</span><button class="main" @click="emit('close')">回到书案</button></footer>
    </div>
  </dialog>
</template>

<style scoped>
.stage {margin:12px 0}.stage h4 {margin:0 0 3px;color:#24554b}
article :is(input,textarea,select) {font:inherit;background:#e8dcc5;border:1px solid #bfae93;border-radius:5px;color:inherit;box-sizing:border-box;max-width:100%;padding:5px;margin:4px 0}
article textarea {display:block;width:100%;resize:vertical}
dialog{width:min(880px,95vw);height:min(645px,92dvh);padding:0;border:1px solid #ae9166;border-radius:12px;background:#fcf7ec;color:#283932;box-shadow:0 22px 90px #04080ce0;overflow:hidden;font:16px/1.65 'Microsoft YaHei',sans-serif}
dialog::backdrop{background:#081019a8}
.window{height:100%;display:grid;grid-template-rows:auto auto minmax(0,1fr) auto}
header,nav,footer,.actions,.sources,.list button{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
header,footer,.list button{justify-content:space-between}
header{background:#1b302f;color:#ffe8bf;padding:10px 22px}h2,h3,h4,p{margin:0}h2,h3{font:600 24px/1.5 var(--serif)}
nav,footer{padding:8px 20px;border-bottom:1px solid #d8c9ae}
footer{border-top:1px solid #d8c9ae;font-size:14px;color:#605748;flex-wrap:nowrap}
button,input{font:inherit;color:inherit;box-sizing:border-box}button{cursor:pointer;background:transparent;border:1px solid transparent;border-radius:5px;padding:6px 12px;min-height:40px;white-space:nowrap}button:hover{background:#99845a24}button:disabled{cursor:default}
header button{font:28px/1 serif}nav button[aria-pressed=true]{color:#922f24;border-bottom:3px solid;border-radius:0;font-weight:bold}
.layout{display:grid;grid-template-columns:32% minmax(0,1fr);min-height:0}
.browser{padding:16px 10px;display:flex;flex-direction:column;gap:12px;background:#eee6d6;min-height:0;min-width:0}
.browser input{width:100%;border:1px solid #c4b394;background:#e8dcc5;border-radius:5px;padding:8px 10px}
.list,.prefs,article{overflow:auto;overscroll-behavior:contain}.list button{width:100%;padding:11px 10px;gap:4px}.list button[aria-pressed=true]{background:#214a44;color:white}.list small{font-size:14px}
article,.prefs,.empty{padding:24px 30px;overflow-wrap:anywhere}.by{color:#6b614f;margin:6px 0 18px}.actions{gap:8px;margin-bottom:22px;padding-bottom:20px;border-bottom:1px solid #dfd3bc}.actions button{border:1px solid #c5b99d}.remove{color:#91362a}button.main{background:#20554c;color:white;border-color:#20554c}button.main:hover{background:#133f38}button.main:disabled{background:#dbe8de;color:#21463b;border-color:transparent}h4{margin-bottom:6px}.sources{margin-top:20px;gap:20px}a{color:#854131}.prefs label{display:block;padding:12px 0;border-bottom:1px solid #e2d4bd;cursor:pointer}.prefs a{display:inline-block;margin-top:18px}
@media(max-width:680px){dialog{font-size:15px;height:94dvh}header,nav,footer{padding:6px 10px;gap:4px}nav{justify-content:space-between}nav button{padding:3px 4px}.layout{grid-template-columns:100%;grid-template-rows:auto minmax(0,1fr)}.browser{padding:8px;gap:6px}.list{display:flex;gap:5px}.list button{width:auto;flex:none;padding:6px 9px}.list small{font-size:13px}.prefs,article{padding:16px}.actions{margin-bottom:12px;padding-bottom:12px}.actions button{padding:6px 9px}footer span{max-width:60%}}
</style>
