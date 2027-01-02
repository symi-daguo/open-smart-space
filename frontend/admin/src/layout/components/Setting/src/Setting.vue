<script lang="ts" setup>
import { PALETTE } from '@/styles/palette'
import { ElMessage } from 'element-plus'
import { useClipboard } from '@vueuse/core'

import { CACHE_KEY, useCache } from '@/hooks/web/useCache'

import { setCssVar } from '@/utils'
import { hexToRGB, mix } from '@/utils/color'
import { useAppStore } from '@/store/modules/app'
import { ThemeSwitch } from '@/layout/components/ThemeSwitch'
import ColorRadioPicker from './components/ColorRadioPicker.vue'
import InterfaceDisplay from './components/InterfaceDisplay.vue'
import LayoutRadioPicker from './components/LayoutRadioPicker.vue'
import { isHeaderNavLayout } from '@/utils/layout'
import { useSetting } from './useSetting'

defineOptions({ name: 'Setting' })

const { t } = useI18n()
const appStore = useAppStore()
const layout = computed(() => appStore.getLayout)
const { drawerVisible } = useSetting()

// 主题色相关
const systemTheme = ref(appStore.getTheme.elColorPrimary)

type CustomThemePart = 'header' | 'menu'
const { wsCache } = useCache()

const normalizeHex = (color?: string) => {
  const raw = (color || '').trim().replace('#', '')
  if (raw.length === 3) {
    return `#${raw
      .split('')
      .map((c) => c + c)
      .join('')}`.toLowerCase()
  }
  return /^[0-9a-fA-F]{6}$/.test(raw) ? `#${raw}`.toLowerCase() : ''
}

// 色块 schema 用 palette-ffffff 三元简写；把缓存里的 palette-ffffff 归一成简写，保证 aria-pressed 精确回显
const toPickerColor = (color?: string) => {
  const hex = normalizeHex(color)
  if (!hex) return ''
  if (hex[1] === hex[2] && hex[3] === hex[4] && hex[5] === hex[6]) {
    return `#${hex[1]}${hex[3]}${hex[5]}`
  }
  return hex
}

// 读取用户显式自定义过的主题部分（header / menu）；兼容对象数组与旧字符串缓存
const readCustomThemeParts = (): CustomThemePart[] => {
  const cached = wsCache.get(CACHE_KEY.THEME_CUSTOM_PARTS) as unknown
  if (!cached) return []
  let list: unknown = cached
  if (typeof cached === 'string') {
    try {
      list = JSON.parse(cached)
    } catch {
      list = cached.split(',')
    }
  }
  if (!Array.isArray(list)) return []
  return list.filter((part): part is CustomThemePart => part === 'header' || part === 'menu')
}

const customThemeParts = ref<CustomThemePart[]>(readCustomThemeParts())
const hasCustomPart = (part: CustomThemePart) => customThemeParts.value.includes(part)
const markCustomPart = (part: CustomThemePart) => {
  if (hasCustomPart(part)) return
  customThemeParts.value = [...customThemeParts.value, part]
  wsCache.set(CACHE_KEY.THEME_CUSTOM_PARTS, customThemeParts.value)
}

// 头部 / 菜单色块只回显用户显式选过的颜色；默认主题不误选中任何色块
const headerTheme = ref(
  hasCustomPart('header') ? toPickerColor(appStore.getTheme.topHeaderBgColor) : ''
)
const menuTheme = ref(hasCustomPart('menu') ? toPickerColor(appStore.getTheme.leftMenuBgColor) : '')

// 判断色值明暗，用于选择头部 / 菜单文字与悬停色，避免浅色底配浅色字
const isLightColor = (color: string) => {
  const raw = (color || '').replace('#', '')
  const hex =
    raw.length === 3
      ? raw
          .split('')
          .map((c) => c + c)
          .join('')
      : raw
  if (!/^[0-9a-fA-F]{6}$/.test(hex)) return false
  const r = parseInt(hex.slice(0, 2), 16)
  const g = parseInt(hex.slice(2, 4), 16)
  const b = parseInt(hex.slice(4, 6), 16)
  return 0.2126 * r + 0.7152 * g + 0.0722 * b > 160
}

const currentPrimaryColor = () => normalizeHex(appStore.getTheme.elColorPrimary) || PALETTE['2157ac']

// 菜单主题应用：菜单选中背景 / 选中文字随当前主色推导，而不是写死品牌蓝
const applyMenuTheme = (color: string) => {
  if (!color) return
  const isLight = isLightColor(color)
  const primary = currentPrimaryColor()
  const activeBg = isLight ? mix(PALETTE['ffffff'], primary, 0.9) : hexToRGB(primary, 0.35)
  appStore.setTheme({
    leftMenuBgColor: color,
    leftMenuBgLightColor: isLight ? PALETTE['f5f6fa'] : 'rgba(255, 255, 255, 0.08)',
    leftMenuBgActiveColor: activeBg,
    leftMenuCollapseBgActiveColor: activeBg,
    leftMenuTextColor: isLight ? PALETTE['4a4a5c'] : PALETTE['e6ebf5'],
    leftMenuTextActiveColor: isLight ? primary : PALETTE['ffffff'],
    leftMenuBorderColor: isLight ? PALETTE['e8e8ef'] : 'rgba(255, 255, 255, 0.08)',
    logoTitleTextColor: isLight ? PALETTE['1f2937'] : PALETTE['ffffff'],
    logoBorderColor: isLight ? PALETTE['e8e8ef'] : 'inherit'
  })
  appStore.setCssVarTheme()
}

// 显式选择主色：同步主题主色与浅色梯度；菜单已自定义时按新主色重新推导菜单选中色
const setSystemTheme = (color: string) => {
  if (!color) return
  setCssVar('--el-color-primary', color)
  appStore.setTheme({ elColorPrimary: color })
  appStore.setPrimaryLight()
  if (hasCustomPart('menu')) {
    applyMenuTheme(menuTheme.value || appStore.getTheme.leftMenuBgColor || '')
  }
}

const setHeaderTheme = (color: string) => {
  if (!color) return
  markCustomPart('header')
  const isLight = isLightColor(color)
  appStore.setTheme({
    topHeaderBgColor: color,
    topHeaderTextColor: isLight ? PALETTE['1f2937'] : PALETTE['e6ebf5'],
    topHeaderHoverColor: isLight ? 'rgba(31, 41, 55, 0.08)' : 'rgba(255, 255, 255, 0.12)',
    topToolBorderColor: isLight ? PALETTE['e5e7eb'] : 'inherit'
  })
  appStore.setCssVarTheme()
}

const setMenuTheme = (color: string) => {
  if (!color) return
  markCustomPart('menu')
  applyMenuTheme(color)
}

// 挂载、切换布局不再自动写入头部 / 菜单颜色（只有显式选色才改主题）

// 拷贝
const copyConfig = async () => {
  const { copy, copied, isSupported } = useClipboard({
    legacy: true,
    source: `
      // 面包屑
      breadcrumb: ${appStore.getBreadcrumb},
      // 面包屑图标
      breadcrumbIcon: ${appStore.getBreadcrumbIcon},
      // 折叠图标
      hamburger: ${appStore.getHamburger},
      // 全屏图标
      screenfull: ${appStore.getScreenfull},
      // 尺寸图标
      size: ${appStore.getSize},
      // 多语言图标
      locale: ${appStore.getLocale},
      // 消息图标
      message: ${appStore.getMessage},
      // IM 即时通讯图标
      im: ${appStore.getIm},
      // 标签页
      tagsView: ${appStore.getTagsView},
      // 标签页
      tagsViewImmerse: ${appStore.getTagsViewImmerse},
      // 标签页图标
      tagsViewIcon: ${appStore.getTagsViewIcon},
      // logo
      logo: ${appStore.getLogo},
      // 菜单手风琴
      uniqueOpened: ${appStore.getUniqueOpened},
      // 固定header
      fixedHeader: ${appStore.getFixedHeader},
      // 页脚
      footer: ${appStore.getFooter},
      // 灰色模式
      greyMode: ${appStore.getGreyMode},
      // layout布局
      layout: '${appStore.getLayout}',
      // 暗黑模式
      isDark: ${appStore.getIsDark},
      // 组件尺寸
      currentSize: '${appStore.getCurrentSize}',
      // 主题相关
      theme: {
        // 主题色
        elColorPrimary: '${appStore.getTheme.elColorPrimary}',
        // 左侧菜单边框颜色
        leftMenuBorderColor: '${appStore.getTheme.leftMenuBorderColor}',
        // 左侧菜单背景颜色
        leftMenuBgColor: '${appStore.getTheme.leftMenuBgColor}',
        // 左侧菜单浅色背景颜色
        leftMenuBgLightColor: '${appStore.getTheme.leftMenuBgLightColor}',
        // 左侧菜单选中背景颜色
        leftMenuBgActiveColor: '${appStore.getTheme.leftMenuBgActiveColor}',
        // 左侧菜单收起选中背景颜色
        leftMenuCollapseBgActiveColor: '${appStore.getTheme.leftMenuCollapseBgActiveColor}',
        // 左侧菜单字体颜色
        leftMenuTextColor: '${appStore.getTheme.leftMenuTextColor}',
        // 左侧菜单选中字体颜色
        leftMenuTextActiveColor: '${appStore.getTheme.leftMenuTextActiveColor}',
        // logo字体颜色
        logoTitleTextColor: '${appStore.getTheme.logoTitleTextColor}',
        // logo边框颜色
        logoBorderColor: '${appStore.getTheme.logoBorderColor}',
        // 头部背景颜色
        topHeaderBgColor: '${appStore.getTheme.topHeaderBgColor}',
        // 头部字体颜色
        topHeaderTextColor: '${appStore.getTheme.topHeaderTextColor}',
        // 头部悬停颜色
        topHeaderHoverColor: '${appStore.getTheme.topHeaderHoverColor}',
        // 头部边框颜色
        topToolBorderColor: '${appStore.getTheme.topToolBorderColor}'
      }
    `
  })
  if (!isSupported) {
    ElMessage.error(t('setting.copyFailed'))
  } else {
    await copy()
    if (unref(copied)) {
      ElMessage.success(t('setting.copySuccess'))
    }
  }
}

// 清空缓存
const clear = () => {
  wsCache.delete(CACHE_KEY.LAYOUT)
  wsCache.delete(CACHE_KEY.THEME)
  wsCache.delete(CACHE_KEY.THEME_V2)
  wsCache.delete(CACHE_KEY.THEME_CUSTOM_PARTS)
  wsCache.delete(CACHE_KEY.IS_DARK)
  wsCache.delete(CACHE_KEY.CURRENT_SIZE)
  wsCache.delete(CACHE_KEY.FIXED_MENU)
  wsCache.delete(CACHE_KEY.COLLAPSE)
  window.location.reload()
}
</script>

<template>
  <ElDrawer v-model="drawerVisible" :z-index="4000" direction="rtl" size="350px">
    <template #header>
      <span class="text-16px font-700">{{ t('setting.projectSetting') }}</span>
    </template>

    <div class="text-center">
      <!-- 主题 -->
      <ElDivider>{{ t('setting.theme') }}</ElDivider>
      <ThemeSwitch
        :model-value="appStore.getIsDark"
        @update:model-value="appStore.setIsDark($event)"
      />

      <!-- 布局 -->
      <ElDivider>{{ t('setting.layout') }}</ElDivider>
      <LayoutRadioPicker />

      <!-- 系统主题 -->
      <ElDivider>{{ t('setting.systemTheme') }}</ElDivider>
      <ColorRadioPicker
        v-model="systemTheme"
        :schema="[
          $palette['409eff'],
          $palette['5b5bd6'],
          $palette['009688'],
          $palette['536dfe'],
          $palette['ff5c93'],
          $palette['ee4f12'],
          $palette['0096c7'],
          $palette['9c27b0'],
          $palette['ff9800']
        ]"
        @change="setSystemTheme"
      />

      <!-- 头部主题 -->
      <ElDivider>{{ t('setting.headerTheme') }}</ElDivider>
      <ColorRadioPicker
        v-model="headerTheme"
        :schema="[
          $palette['ffffff'],
          $palette['151515'],
          $palette['5172dc'],
          $palette['e74c3c'],
          $palette['24292e'],
          $palette['394664'],
          $palette['009688'],
          $palette['383f45']
        ]"
        @change="setHeaderTheme"
      />

      <!-- 菜单主题 -->
      <template v-if="!isHeaderNavLayout(layout)">
        <ElDivider>{{ t('setting.menuTheme') }}</ElDivider>
        <ColorRadioPicker
          v-model="menuTheme"
          :schema="[
            $palette['ffffff'],
            $palette['001529'],
            $palette['212121'],
            $palette['273352'],
            $palette['191b24'],
            $palette['383f45'],
            $palette['001628'],
            $palette['344058']
          ]"
          @change="setMenuTheme"
        />
      </template>
    </div>

    <!-- 界面显示 -->
    <ElDivider>{{ t('setting.interfaceDisplay') }}</ElDivider>
    <InterfaceDisplay />

    <ElDivider />
    <div>
      <el-button class="w-full" type="primary" @click="copyConfig">
        {{ t('setting.copy') }}
      </el-button>
    </div>
    <div class="mt-5px">
      <el-button class="w-full" type="danger" @click="clear">
        {{ t('setting.clearAndReset') }}
      </el-button>
    </div>
  </ElDrawer>
</template>
