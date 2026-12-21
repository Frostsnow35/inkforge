// 中文摘编版：仅提供写作方法，不载入仓库中的工具、网络请求或脚本。
const marketing = 'https://github.com/coreyhaines31/marketingskills/blob/90606af73c0848bc7d86e011a2e305c83961e0b3/skills/'
export const communitySkills = [
  {
    id: 'humanizer', name: '去掉 AI 腔', author: 'Siqi Chen', license: '/humanizer-LICENSE.txt',
    source: 'https://github.com/blader/humanizer/blob/772ddef05eaca885ea74a24eb3ff56c96a200a3b/SKILL.md',
    hint: '想清楚读者已知什么，直接从新信息写起。去掉故作悬念的铺垫、机械排比与空洞升华。保留作者的犹豫和判断，长短句自然交错，不补造亲历或权威背书。',
  },
  {
    id: 'social', name: '故事开场', author: 'Corey Haines', license: '/marketingskills-LICENSE.txt',
    source: marketing + 'social/SKILL.md',
    hint: '只写给一个具体人群，围绕一个困惑展开。从素材中的冲突、反常细节或选择切入，接着写尝试与变化，最后留一个读者能用自己的经历回答的问题。缺少素材时不虚构故事。',
  },
  {
    id: 'copy-editing', name: '七遍精修', author: 'Corey Haines', license: '/marketingskills-LICENSE.txt',
    source: marketing + 'copy-editing/SKILL.md',
    hint: '在交稿前依次检查：意思清楚、语气像作者、对读者有用、主张有依据、例子具体、情绪真实、行动有边界。删掉不能证明的承诺。只交付修订后的笔记，不附检查过程。',
  },
]

export const stages = ['选题', '大纲', '执笔', '试读'] as const
export type Stage = typeof stages[number]
export type Recipe = Record<Stage, string>
export interface Mode { id: string; name: string; hint: string; recipe: Recipe; sources?: string[] }

export const modes: Mode[] = [
  {
    id: 'xiaohongshu', name: '自然分享', hint: '像平时跟朋友说话。适合日常记录、随想和轻松分享。',
    recipe: {
      选题: '从作者已经想说的话出发，试试不同的讲述角度，不增加戏剧冲突。',
      大纲: '循着话题自然展开，短文可以只有一节，不必安排总结。',
      执笔: '保留原话、犹豫和停顿。让句子有长有短，不强加表情、互动或升华。',
      试读: '听听哪一句不像作者在说话，只对真正影响理解或语气的地方提出改法。',
    },
  },
  {
    id: 'scene', name: '生活散文', hint: '让场景承载情绪。适合写亲情、离别和难以讲明的感受。',
    recipe: {
      选题: '在作者提供的素材里找一个物件、一句原话或一个动作作为入口。',
      大纲: '以当下的细节开篇，顺着它回望，再回到眼前。允许情绪停在半途。',
      执笔: '用具体动作传递情绪。不代替人物解释，不虚构对话，不给生活下结论。',
      试读: '找出解释过满或刻意煽情的一句，试着给一个更克制的替换或删减方案。',
    },
  },
  {
    id: 'explain', name: '实用经验', hint: '把亲身尝试讲清楚。适合学习笔记、技术分享和避坑经验。',
    recipe: {
      选题: '从读者会遇到的具体困难切入，指出这次经验适用于谁。',
      大纲: '组织成问题、尝试、关键选择、如何验证；没有依据的结果不写。',
      执笔: '写清为什么这样做，区分亲测结果、猜测和建议，保留限制与失败经过。',
      试读: '站在第一次尝试的读者角度，指出最可能卡住的环节和待补的条件。',
    },
  },
  {
    id: 'spoken', name: '短视频口播', hint: '按耳朵能跟上的节奏组织。适合对镜讲述、观点短评和播客片段。',
    recipe: {
      选题: '想象正在对一个具体的人说话，从他熟悉的疑问或场景切入。',
      大纲: '按说话时的换气点和话题转折分段，一段只推进一个意思。',
      执笔: '写能直接读出口的话。避免看图才懂的表达，不擅加运镜指令或关注引导。',
      试读: '默读一遍，找容易拗口、指代不明或听一遍跟不上的句子并给替换。',
    },
  },
  {
    id: 'social-kit', name: '社媒精修', hint: '从读者到口吻再到精修。组合 Marketing Skills 与 Humanizer 的写作方法。',
    sources: ['social', 'humanizer', 'copy-editing'],
    recipe: {
      选题: '先弄清读者已经知道什么、作者想传递哪一点新信息，以及读完希望发生的变化。',
      大纲: '把一个核心观点放在读者最关心的情境中，用作者现有素材展开，保留恰当的收束。',
      执笔: communitySkills[0]!.hint,
      试读: '分开看清晰度、语气、证据和读者价值。只指出最值得改的一处，局部问题给局部替换，保留作者声音。',
    },
  },
]

export function modeHint(mode: Mode) {
  return stages.map(stage => `【${stage}笔法】${mode.recipe[stage].replace(/\s+/g, ' ').trim()}`).join('\n')
}
export function configured(library: Library): Mode[] {
  return library.custom ? [...modes, library.custom] : modes
}

export const localSkills = [
  modes[0]!,
  {
    id: 'tutorial',
    name: '技术教程',
    hint: '按步骤讲解：环境准备、代码示例、运行结果、常见坑。',
  },
  {
    id: 'retro',
    name: '经验复盘',
    hint: '从一个真实问题出发：背景、现象、排查过程、解决与反思。',
  },
  {
    id: 'deep',
    name: '深度解析',
    hint: '解释原理：概念、机制、流程/源码、适用边界。',
  },
  {
    id: 'script',
    name: '口语化',
    hint: '口语化、短句、自然过渡，适合朗读。',
  },
]

export const builtIn = modes[0]!
export const catalog = [...communitySkills, ...localSkills.slice(1)]
export const skillKey = 'inkforge.skills.v1'
export interface Library { installed: string[]; disabled: string[]; current: string; custom?: Mode }
export function readLibrary(): Library {
  const fallback = { installed: [], disabled: [], current: builtIn.id }
  try {
    const data = JSON.parse(localStorage.getItem(skillKey) ?? 'null')
    if (!Array.isArray(data?.installed) || !Array.isArray(data?.disabled)) return fallback
    const installed = catalog.map(s => s.id).filter(id => data.installed.includes(id))
    const disabled = installed.filter(id => data.disabled.includes(id))
    const custom = data.custom?.id === 'custom' && typeof data.custom.name === 'string'
      && stages.every(stage => typeof data.custom.recipe?.[stage] === 'string' && data.custom.recipe[stage].length <= 800)
      ? data.custom as Mode : undefined
    const enabled = modes.some(m => m.id === data.current) || (custom && data.current === custom.id)
      || (installed.includes(data.current) && !disabled.includes(data.current))
    return { installed, disabled, current: enabled ? data.current : builtIn.id, custom }
  } catch { return fallback }
}
