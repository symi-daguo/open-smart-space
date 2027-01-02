<script lang="tsx">
import { defineComponent, computed } from 'vue'
import { useRoute } from 'vue-router'
import router from '@/router'
import { Message } from '@/layout/components/Message'
import { Collapse } from '@/layout/components/Collapse'
import { UserInfo } from '@/layout/components/UserInfo'
import { Screenfull } from '@/layout/components/Screenfull'
import { Breadcrumb } from '@/layout/components/Breadcrumb'
import { SizeDropdown } from '@/layout/components/SizeDropdown'
import { LocaleDropdown } from '@/layout/components/LocaleDropdown'
import { GlobalSearchTrigger } from '@/components/GlobalSearch'
import TenantVisit from '@/layout/components/TenantVisit/index.vue'
import FmsAccountSetSwitch from '@/views/fms/components/account-set/FmsAccountSetSwitch.vue'
import { useSetting } from '@/layout/components/Setting'
import { useAppStore } from '@/store/modules/app'
import { useDesign } from '@/hooks/web/useDesign'
import { Icon } from '@/components/Icon'
import { checkPermi } from '@/utils/permission'
import { isHorizontalMenuLayout, isMixedNavLayout, isTwoColumnLayout } from '@/utils/layout'

const { getPrefixCls, variables } = useDesign()

const prefixCls = getPrefixCls('tool-header')

const appStore = useAppStore()

// 面包屑
const breadcrumb = computed(() => appStore.getBreadcrumb)

// 折叠图标
const hamburger = computed(() => appStore.getHamburger)

// 全屏图标
const screenfull = computed(() => appStore.getScreenfull)

// 搜索图片
const search = computed(() => appStore.search)

// 尺寸图标
const size = computed(() => appStore.getSize)

// 布局
const layout = computed(() => appStore.getLayout)

// 多语言图标
const locale = computed(() => appStore.getLocale)

// 消息图标
const message = computed(() => appStore.getMessage)

// IM即时通讯图标
const im = computed(() => appStore.getIm)

// 租户切换权限
const hasTenantVisitPermission = computed(
  () => import.meta.env.VITE_APP_TENANT_ENABLE === 'true' && checkPermi(['system:tenant:visit'])
)

// 顶部助手入口：上游此位置打开 IM 主页，本地未接入 IM 模块，改为打开本仓库已上线的
// 「经营助手」独立对话页（/agent/chat，后端菜单动态注册）；未授权该菜单的账号不渲染入口，
// 避免出现点了没反应的死按钮。新标签页打开，不挤掉当前后台页面。
const agentChatPath = computed(() => {
  const route = router.getRoutes().find((r) => r.path === '/agent/chat')
  return route ? route.path : ''
})

const goToChat = () => {
  if (!agentChatPath.value) return
  window.open(agentChatPath.value, '_blank')
}

export default defineComponent({
  name: 'ToolHeader',
  setup() {
    const { t } = useI18n()
    const { openSetting } = useSetting()
    const route = useRoute()
    const isFmsRoute = computed(
      () => route.path === '/fms' || route.path.startsWith('/fms/')
    )
    const showSidebarControl = computed(
      () => !isHorizontalMenuLayout(layout.value) || isMixedNavLayout(layout.value)
    )
    const showBreadcrumb = computed(() => !isHorizontalMenuLayout(layout.value))

    return () => (
      <div
        id={`${variables.namespace}-tool-header`}
        class={[
          prefixCls,
          isFmsRoute.value ? 'has-fms-switch' : '',
          'h-[var(--top-tool-height)] relative px-[var(--top-tool-p-x)] flex items-center justify-between',
          'dark:bg-[var(--el-bg-color)]'
        ]}
      >
        {showSidebarControl.value || showBreadcrumb.value ? (
          <div class={`${prefixCls}__left h-full flex items-center`}>
            {showSidebarControl.value && hamburger.value && !isTwoColumnLayout(layout.value) ? (
              <Collapse class="header-action" color="var(--top-header-text-color)"></Collapse>
            ) : undefined}
            {showBreadcrumb.value && breadcrumb.value ? (
              <Breadcrumb class="lt-md:hidden"></Breadcrumb>
            ) : undefined}
          </div>
        ) : undefined}
        <div class={`${prefixCls}__actions h-full flex items-center`}>
          {isFmsRoute.value ? (
            <span class={`${prefixCls}__fms`}>
              <FmsAccountSetSwitch />
            </span>
          ) : undefined}
          {hasTenantVisitPermission.value ? (
            <TenantVisit class="v-tool-header__tenant" />
          ) : undefined}
          <button
            type="button"
            class={['v-setting', 'header-action', `${prefixCls}__action`]}
            title={t('setting.projectSetting')}
            aria-label={t('setting.projectSetting')}
            onClick={openSetting}
          >
            <Icon color="var(--top-header-text-color)" size={18} icon="ep:setting" />
          </button>
          {screenfull.value ? (
            <Screenfull class="header-action" color="var(--top-header-text-color)"></Screenfull>
          ) : undefined}
          {search.value ? (
            <GlobalSearchTrigger class="header-action" color="var(--top-header-text-color)" />
          ) : undefined}
          {size.value ? (
            <SizeDropdown class="header-action" color="var(--top-header-text-color)"></SizeDropdown>
          ) : undefined}
          {locale.value ? (
            <LocaleDropdown
              class="header-action"
              color="var(--top-header-text-color)"
            ></LocaleDropdown>
          ) : undefined}
          {message.value ? (
            <Message class="header-action" color="var(--top-header-text-color)"></Message>
          ) : undefined}
          {/* 经营助手入口：原生 button，可键盘聚焦并带可访问名称；未授权菜单时不渲染 */}
          {im.value && agentChatPath.value ? (
            <button
              type="button"
              class={['header-action', `${prefixCls}__action`]}
              title={t('layout.openChat')}
              aria-label={t('layout.openChat')}
              onClick={goToChat}
            >
              <Icon color="var(--top-header-text-color)" size={18} icon="ep:chat-dot-round" />
            </button>
          ) : undefined}
          <span class={`${prefixCls}__divider`} aria-hidden="true"></span>
          <UserInfo class="header-action"></UserInfo>
        </div>
      </div>
    )
  }
})
</script>

<style lang="scss" scoped>
$prefix-cls: #{$namespace}-tool-header;

.#{$prefix-cls} {
  gap: 8px;
  transition: left var(--transition-time-02);

  &__left {
    flex: 0 0 auto;
    min-width: 0;
  }

  // 顶栏右侧操作区：统一 4px 间距，最右留 4px（叠加油箱根节点左右 8px 内边距后距视口 12px）
  &__actions {
    flex: 0 1 auto;
    justify-content: flex-end;
    min-width: 0;
    padding-right: 4px;
    gap: 4px;
  }

  // 操作项命中区：36×36 圆角方块（图标 18px 几何居中），悬停 / 焦点反馈与白标深蓝顶栏一致
  &__left > :deep(.header-action),
  &__actions > :deep(.header-action) {
    display: inline-flex;
    flex: none;
    align-items: center;
    justify-content: center;
    width: 36px;
    height: 36px;
    padding: 0;
    color: var(--top-header-text-color);
    cursor: pointer;
    border-radius: 10px;
    transition:
      background-color var(--transition-time-02),
      color var(--transition-time-02);
  }

  &__left > :deep(.header-action:hover),
  &__actions > :deep(.header-action:hover) {
    background-color: var(--top-header-hover-color);
  }

  // 深蓝顶栏上品牌主色焦点环不可见，改为白色内描边
  &__left > :deep(.header-action:focus-visible),
  &__actions > :deep(.header-action:focus-visible) {
    outline: 2px solid #fff;
    outline-offset: -2px;
  }

  // 下拉类操作项（ElDropdown 包裹原生 trigger button）：内层按钮撑满 36×36，避免二次内边距
  &__actions > :deep(.header-action > button),
  &__actions > :deep(.header-action > .el-tooltip__trigger) {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 100%;
    height: 100%;
    padding: 0;
    color: inherit;
    cursor: pointer;
    background: transparent;
    border: 0;
  }

  // 站内信外层的 .message 自带 height:100%，这里收紧到 36×36 与其余操作项一致
  &__actions > :deep(.message.header-action) {
    width: 36px;
    height: 36px;
  }

  &__actions > :deep(.message.header-action .message-trigger) {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 100%;
    height: 100%;
  }

  // 用户区：胶囊形，头像 30px + 与昵称 8px 间距，区别于纯图标操作项
  &__actions > :deep(.v-user-info) {
    width: auto;
    padding: 0 10px 0 5px;
    gap: 8px;
    border-radius: 18px;
  }

  &__actions > :deep(.v-user-info > div) {
    display: flex;
    gap: 8px;
    align-items: center;
    height: 100%;
  }

  // 分组分隔线：工具区与账号区之间的轻量视觉停顿
  &__divider {
    flex: none;
    width: 1px;
    height: 20px;
    margin: 0 2px;
    background-color: rgb(255 255 255 / 22%);
  }
}

// 原生 button 操作项样式重置（:where 不增加优先级，保留 focus outline）
:where(.#{$prefix-cls}__action) {
  padding: 0;
  font: inherit;
  color: inherit;
  background: transparent;
  border: 0;
  appearance: none;
}

/*
 * 移动端 / 窄屏：右侧操作区原本按内容撑开，390 宽下会被裁切。
 * 手机上只保留「搜索 / 消息 / 聊天 / 账号」四类真正用得上的入口；
 * 设置、全屏、字号、语言在手机上要么无意义、要么能从设置抽屉进入。
 * 租户选择器改成可收缩宽度，长租户名由 el-select 自己省略。
 */
@media (width <= 1024px) {
  .#{$prefix-cls}__actions {
    flex: 1 1 auto;
    justify-content: flex-end;
    min-width: 0;
    overflow: hidden;
  }

  .#{$prefix-cls}__actions > .v-setting,
  .#{$prefix-cls}__actions > .v-screenfull,
  .#{$prefix-cls}__actions > .v-size-dropdown,
  .#{$prefix-cls}__actions > .v-locale-dropdown {
    display: none;
  }

  .#{$prefix-cls}__tenant {
    flex: 0 1 120px;
    min-width: 0;
  }

  .#{$prefix-cls}__tenant :deep(.el-select) {
    width: 100% !important;
  }

  // 财务账套切换：1024 以下先收窄到 190px（与组件自身 lt-xl 一致），手机上再收到 140px，
  // 保证 390 宽下与折叠/搜索/消息/助手/账号五类入口同时放得下，不裁切左侧边框
  .#{$prefix-cls}__fms {
    display: inline-flex;
    flex: 0 1 190px;
    min-width: 0;

    > div {
      width: 100% !important;
      min-width: 0;
      margin-right: 0 !important;
    }

    :deep(.el-select) {
      width: 100% !important;
    }
  }
}

@media (width <= 640px) {
  .#{$prefix-cls}__fms {
    flex: 0 1 140px;
  }
}

// 非财务账套页没有 140px 账套选择器占位，≤1024 操作项放大到 44×44 触控目标；
// /fms 页面因账套选择器占位保留 36×36（DESIGN.md §16 EX-004）。
@media (width <= 1024px) {
  .#{$prefix-cls}:not(.has-fms-switch) {
    .#{$prefix-cls}__left > :deep(.header-action),
    .#{$prefix-cls}__actions > :deep(.header-action),
    .#{$prefix-cls}__actions > :deep(.message.header-action) {
      width: 44px;
      height: 44px;
    }

    .#{$prefix-cls}__actions > :deep(.v-user-info) {
      min-width: 44px;
      height: 44px;
    }
  }
}
</style>
