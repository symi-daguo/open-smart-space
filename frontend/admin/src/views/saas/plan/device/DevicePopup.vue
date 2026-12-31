<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    设备控制小卡（分享页 / 演示页共用）

    <p>不再居中 + 全屏遮罩：客户要的是「点哪个点位，点位旁就出一张小卡片」。
    272×420 的卡片只盖住点位旁边一小块，不压整张户型图，关掉即完全消失。

    <p>为什么不用 el-dialog / el-popover：el-dialog 的整屏黑框用户明确否过；
    el-popover 是触发式气泡，这里要的是「跟着点位走、可交互、有焦点管理」的卡片。
  -->
  <Teleport to="body">
    <Transition appear name="dp">
      <section
        ref="cardRef"
        class="dp"
        role="dialog"
        aria-modal="false"
        aria-label="设备控制"
        :style="cardStyle"
        @mousedown.stop
      >
        <span class="dp__arrow" :class="`is-${geom.side}`" :style="arrowStyle" />
        <DevicePopupHead
          ref="headRef"
          :title="title"
          :state-text="visual?.stateText"
          :show-badge="Boolean(visual)"
          :offline="offline"
          @close="emit('close')"
        />
        <div class="dp__body">
          <p v-if="roomName || item.productModel" class="dp__meta">
            {{ roomName || '未关联房间' }}<template v-if="item.productModel"> · {{ item.productModel }}</template>
          </p>

          <!--
            只读场景（allowDevice=false）不渲染控件，改为展示设备信息：
            分享链接有些门店只给看，给了控件客户点了没反应更糟。
          -->
          <DeviceControlPanel
            v-if="controlled"
            variant="glass"
            :external-control="Boolean(controlHandler)"
            :control-handler="controlHandler"
            :visual="visual"
            :device-id="item.deviceId"
            :item-id="item.id"
            :source="source"
            @changed="(p) => emit('device-changed', p)"
          />
          <template v-else>
            <DeviceInfoList
              :visual="visual"
              :room-name="roomName"
              :model="item.productModel"
              :note="allowDevice ? '这个点位没有可控制的能力（传感器类只读）' : ''"
            />
          </template>
        </div>

        <footer class="dp__foot">{{ footText }}</footer>
      </section>
    </Transition>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import DeviceControlPanel from '../designer/DeviceControlPanel.vue'
import DeviceInfoList from './DeviceInfoList.vue'
import DevicePopupHead from './DevicePopupHead.vue'
import { useAnchorCard } from './useAnchorCard'
import { itemDisplayName } from '../viewer/deviceLabels'

defineOptions({ name: 'DevicePopup' })

const props = defineProps<{
  /** 被选中的点位（含 deviceVisual / productModel / deviceId） */
  item: any
  /** 是否允许操作设备；false = 只读信息 */
  allowDevice?: boolean
  /** 房间名：由调用方按自己的楼层数据解析，浮窗不重复查找逻辑 */
  roomName?: string
  /**
   * 外部下发回调（分享页走 token 授权的公开接口）
   *
   * <p>传了它，控制面板就只算「要调什么」，真正发请求由调用方做。
   * <p>不传则由面板自己下发（演示页是登录态）。
   */
  controlHandler?: (payload: { service: string; data?: Record<string, any> }) => void
  /** 点位中心（**视口坐标**，来自 getBoundingClientRect）。不传则退回视口居中 */
  anchor?: { x: number; y: number } | null
  /** 强制方位；默认 auto = 右侧放不下就翻到左侧 */
  placement?: 'auto' | 'left' | 'right'
}>()

const emit = defineEmits<{
  close: []
  'device-changed': [payload?: { service: string; data?: Record<string, any> }]
}>()

const visual = computed(() => props.item?.deviceVisual || null)
const offline = computed(() => visual.value?.available === false)
/** 有画面状态、但没有控制授权：控件照给，走本地模拟 */
const demoOnly = computed(() => !props.allowDevice && Boolean(visual.value))
const source = computed<'ha' | 'local'>(() =>
  demoOnly.value ? 'local' : visual.value?.source || (props.item?.deviceId ? 'ha' : 'local')
)
/*
 * 只读分享（allowDevice=false）也给控件，但强制 source='local'。
 *
 * 之前是「只读就不渲染控件」，客户点开卡片只有三行字，按什么都没反应 ——
 * 演示链接的意义就是「你自己按一下看效果」，只读等于一张死图。
 * 分享 token 本来就不下发真机（PlanSharePublicController 的约定），
 * 所以这里的「能点」只是改前端画面，业主家的灯不会动。
 */
const controlled = computed(() => Boolean(visual.value && (props.allowDevice || demoOnly.value)))
const title = computed(() => itemDisplayName(props.item) || '设备')

const footText = computed(() => {
  if (!props.allowDevice) {
    return '演示模式 · 只会改变画面，不会操作业主家的真实设备'
  }
  return source.value === 'ha'
    ? '已连接 Home Assistant · 操作会同步到真实设备'
    : '本地模拟 · 不会下发到真实设备'
})

/* ---------- 锚定定位：几何算法在 useAnchorCard.ts ---------- */
const cardRef = ref<HTMLElement>()
const { cardStyle, arrowStyle, geom } = useAnchorCard(props, cardRef, () => props.item?.id)

/* ---------- 焦点 / 键盘 / 外部点击 ---------- */
const headRef = ref<{ focusClose: () => void }>()
let lastFocus: HTMLElement | null = null

const onKeydown = (e: KeyboardEvent) => {
  if (e.key === 'Escape') {
    e.stopPropagation()
    emit('close')
  }
}

/**
 * 点卡片外部关闭。
 *
 * <p>点位本身（.vpoint）要排除：它的 click 会换 activeItem，这里先关一次再开一次会闪。
 * 卡片内部的按钮不会走到这里 —— 卡片上挂了 @mousedown.stop。
 */
const onDocDown = (e: MouseEvent) => {
  const t = e.target as HTMLElement | null
  if (t?.closest?.('.vpoint')) {
    return
  }
  emit('close')
}

onMounted(() => {
  lastFocus = (document.activeElement as HTMLElement) || null
  window.addEventListener('keydown', onKeydown)
  document.addEventListener('mousedown', onDocDown)
  nextTick(() => headRef.value?.focusClose())
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  document.removeEventListener('mousedown', onDocDown)
  lastFocus?.focus?.()
})
</script>

<style scoped>
/* 卡片本体：固定定位，位置由内联 style 给（视口坐标），不再铺遮罩 */
.dp {
  display: flex;
  position: fixed;
  z-index: 3000;
  flex-direction: column;
  width: 272px;
  max-height: 420px;
  /*
   * 半透明玻璃：卡片浮在户型图上，不透明底会把下面那片全遮住
   * （客户看不出这张卡对应哪个房间/哪个设备）。
   * 84% 保留文字对比度（正文对底图约 7:1），再叠 backdrop blur
   * 让下面的户型图变成虚化背景而不是噪声。
   */
  background: color-mix(in srgb, var(--surface-card) 84%, transparent);
  backdrop-filter: blur(18px) saturate(1.25);
  border: 1px solid var(--border-base);
  border-radius: 14px;
  box-shadow: 0 16px 40px rgb(28 27 46 / 18%);
}

/* 指向点位的小箭头：8×8 旋转 45°，颜色/边框跟卡片同源，翻边时换两条边 */
.dp__arrow {
  position: absolute;
  width: 8px;
  height: 8px;
  /* 箭头跟卡片同源半透明，否则箭头实心、卡片虚化，接缝很明显 */
  background: color-mix(in srgb, var(--surface-card) 84%, transparent);
  backdrop-filter: blur(18px);
  transform: rotate(45deg);
}

/* 卡片在点位右侧 → 箭头贴在卡片左边 */
.dp__arrow.is-right {
  left: -5px;
  border-bottom: 1px solid var(--border-base);
  border-left: 1px solid var(--border-base);
}

/* 卡片翻到点位左侧 → 箭头贴在卡片右边 */
.dp__arrow.is-left {
  right: -5px;
  border-top: 1px solid var(--border-base);
  border-right: 1px solid var(--border-base);
}

/* 头部已有状态徽章，控制面板底部那行 stateText 与它重复（会看到两次「关」） */
.dp :deep(.dcp-state) {
  display: none;
}

.dp__body {
  flex: 1;
  min-height: 0;
  padding: 12px 16px 4px;
  overflow-y: auto;
  overscroll-behavior: contain;
}

.dp__meta {
  margin: 0 0 8px;
  font-size: 12px;
  color: var(--text-secondary);
}

/* 来源说明：不标清楚，客户会以为本地模拟也控到了真机 */
.dp__foot {
  flex-shrink: 0;
  padding: 8px 16px 12px;
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--text-secondary);
  border-top: 1px solid var(--border-base);
}

/* 动效：淡入 + 4px 上浮，不做 scale 弹跳 */
.dp-enter-active,
.dp-leave-active {
  transition: opacity 140ms ease-out, transform 140ms ease-out;
}

.dp-enter-from,
.dp-leave-to {
  opacity: 0;
  transform: translateY(4px);
}

/* 手机：底部抽屉。锚定卡片在 390 宽屏幕上会盖住半张图 */
@media (max-width: 640px) {
  .dp {
    right: 0;
    bottom: 0;
    left: 0;
    width: 100%;
    max-height: 76vh;
    padding-bottom: env(safe-area-inset-bottom);
    border-radius: 14px 14px 0 0;
  }

  .dp-enter-from,
  .dp-leave-to {
    transform: translateY(18px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .dp-enter-active,
  .dp-leave-active {
    transition: none;
  }
}

/* 打印分享册时浮窗没有意义（画布本身也隐藏了） */
@media print {
  .dp {
    display: none !important;
  }
}
</style>
