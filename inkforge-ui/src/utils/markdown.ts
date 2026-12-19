import MarkdownIt from 'markdown-it'

/** markdown 渲染器（html 关闭防 XSS；breaks 使单换行成 <br>，贴合笔记习惯） */
const md = new MarkdownIt({ html: false, breaks: true })

/**
 * 预览渲染（任务 M1-13，拍板#6 段落索引基础）：
 * 按空行切段、每段独立 markdown 渲染并携带 data-paragraph-idx——
 * 后续审稿锚点（B-4）与改稿定位（E-2）复用同一套段落索引。
 */
export function renderPreview(content: string): string {
  if (!content || !content.trim()) {
    return '<div class="preview-empty">暂无内容，切换到「编辑」开始写作</div>'
  }
  return content
    .split(/\r?\n+/)
    .map((para) => para.trim())
    .filter((para) => para.length > 0)
    .map(
      (para, idx) =>
        `<div class="preview-para" data-paragraph-idx="${idx}">${md.render(para)}</div>`,
    )
    .join('')
}