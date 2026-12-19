import type { GlobalThemeOverrides } from 'naive-ui'

/**
 * 设计系统（任务 M1-14）：清新创作工具风——白底、细边框、柔和层级、墨青主色。
 * Apple Minimalist 骨架：大留白、克制的色彩、微交互。
 */
export const themeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: '#3370ff',
    primaryColorHover: '#5c8bff',
    primaryColorPressed: '#2657c9',
    primaryColorSuppl: '#5c8bff',
    successColor: '#10b981',
    warningColor: '#f59e0b',
    errorColor: '#ef4444',
    infoColor: '#3370ff',
    borderRadius: '8px',
    fontFamily:
      "-apple-system, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', sans-serif",
  },
  Card: {
    borderRadius: '12px',
  },
  Layout: {
    color: '#f7f8fa',
    siderColor: '#ffffff',
  },
}

/** 组件级设计 token（与 themeOverrides 保持同一套色值来源） */
export const designTokens = {
  /** 主色 */
  primary: '#3370ff',
  /** 语义色 */
  success: '#10b981',
  warning: '#f59e0b',
  error: '#ef4444',
  /** 中性层级 */
  border: '#e9edf2',
  surface: '#ffffff',
  muted: '#f7f8fa',
  ink: '#1f2d3d',
  inkSecondary: '#64748b',
  inkTertiary: '#94a3b8',
  /** 阴影：柔和双层 */
  shadow:
    '0 1px 3px rgba(16, 24, 40, 0.06), 0 1px 2px rgba(16, 24, 40, 0.04)',
  /** 阴影：悬浮态 */
  shadowHover:
    '0 4px 12px rgba(16, 24, 40, 0.08), 0 2px 4px rgba(16, 24, 40, 0.04)',
  /** 圆角 */
  radiusCard: '12px',
  radiusInner: '8px',
}