import type { GlobalThemeOverrides } from 'naive-ui'

/**
 * 设计系统：宣纸工坊。
 * 米白宣纸底 + 黛墨青主色 + 灯火暖金 + 朱砂点缀，整体营造手作书坊的沉浸感。
 */
export const themeOverrides: GlobalThemeOverrides = {
  common: {
    fontSize: '16px',
    fontSizeMedium: '16px',
    fontSizeSmall: '14px',
    primaryColor: '#b84a3f',
    primaryColorHover: '#c96652',
    primaryColorPressed: '#8f3128',
    primaryColorSuppl: '#c96652',
    successColor: '#5d8a68',
    warningColor: '#d99a3e',
    errorColor: '#b84a3f',
    infoColor: '#356a72',
    textColorBase: '#2c3a3f',
    textColor1: '#2c3a3f',
    textColor2: '#4e5d61',
    textColor3: '#8a979a',
    borderColor: '#e3dac7',
    dividerColor: '#e8e0d0',
    bodyColor: '#f5f0e6',
    cardColor: '#fdfaf3',
    modalColor: '#fdfaf3',
    popoverColor: '#eee2cc',
    tableColor: '#fdfaf3',
    inputColor: '#e8dcc5',
    hoverColor: 'rgba(53, 106, 114, 0.06)',
    borderRadius: '10px',
    fontFamily:
      "-apple-system, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', sans-serif",
  },
  Card: {
    borderRadius: '14px',
  },
  Layout: {
    color: 'transparent',
    siderColor: '#8a6842',
  },
  Button: {
    borderRadiusTiny: '8px',
    borderRadiusSmall: '9px',
    borderRadiusMedium: '10px',
    borderRadiusLarge: '11px',
    fontWeight: '600',
  },
  Tag: {
    borderRadius: '4px',
  },
  Input: {
    borderRadius: '10px',
    color: '#e8dcc5',
    colorFocus: '#eee2cc',
    placeholderColor: '#796d59',
    border: '1px solid #b6a282',
    borderHover: '1px solid #8a795c',
    borderFocus: '1px solid #52756a',
    boxShadowFocus: '0 0 0 2px rgba(82, 117, 106, 0.16)',
  },
  DataTable: {
    thColor: '#f7f2e7',
    thTextColor: '#6b6a5f',
    thFontWeight: '600',
    tdColorHover: '#faf6ec',
  },
  Menu: {
    itemColorActive: '#fdf4e3',
    itemColorActiveHover: '#f7ead0',
    itemColorHover: 'rgba(255, 240, 214, 0.12)',
    itemTextColor: '#f1e3c9',
    itemTextColorHover: '#fff8ea',
    itemTextColorActive: '#5a4228',
    itemTextColorActiveHover: '#5a4228',
    itemIconColor: '#d9c49a',
    itemIconColorHover: '#fff8ea',
    itemIconColorActive: '#b84a3f',
    itemIconColorActiveHover: '#b84a3f',
    borderRadius: '8px',
  },
}

/** 组件级设计 token（与 themeOverrides 保持同一套色值来源） */
export const designTokens = {
  /** 黛墨青主色 */
  primary: '#356a72',
  primaryDeep: '#274e55',
  primarySoft: '#46808a',
  /** 语义色 */
  success: '#5d8a68',
  warning: '#d99a3e',
  error: '#b84a3f',
  /** 宣纸 */
  paper: '#f5f0e6',
  paperRaised: '#fdfaf3',
  paperLine: '#e3dac7',
  /** 中性层级（墨色） */
  border: '#e3dac7',
  surface: '#fdfaf3',
  muted: '#f7f2e7',
  ink: '#2c3a3f',
  inkSecondary: '#5c6b6f',
  inkTertiary: '#8a979a',
  /** 灯火与朱砂 */
  lampWarm: '#d99a3e',
  lampGlow: 'rgba(217, 154, 62, 0.5)',
  vermilion: '#b84a3f',
  /** 阴影：柔和双层 */
  shadow:
    '0 1px 3px rgba(96, 78, 48, 0.06), 0 1px 2px rgba(96, 78, 48, 0.04)',
  /** 阴影：悬浮态 */
  shadowHover:
    '0 6px 18px rgba(96, 78, 48, 0.1), 0 2px 6px rgba(96, 78, 48, 0.05)',
  /** 圆角 */
  radiusCard: '14px',
  radiusInner: '9px',
}