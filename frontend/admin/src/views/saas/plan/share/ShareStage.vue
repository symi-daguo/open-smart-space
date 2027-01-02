<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    交互演示区

    <p>这是分享页里唯一「活」的部分，也是客户最愿意动手的地方：
    点场景看灯和窗帘按顺序响应。位置放在首屏概览条下面 ——
    客户打开链接先看到「装完会怎样」，再往下才是逐页的册子。

    <p>楼层切换浮在画布上，不占独立版式：多层别墅才出现楼层。
    设备控制走锚定小卡（DevicePopup），点中哪个点位就贴在它旁边，
    常驻侧栏的话单层户型会白白空出一块。
  -->
  <!--
    点位坐标用「点击捕获」顺路记下来，不改 ViewerStage 的 pick 语义 ——
    它还被演示页与设计器用着，emit 多带参数会让那边的 handler 语义变模糊。
  -->
  <div class="sst" @click.capture="rememberAnchor">
    <ViewerStage
      v-if="activeFloorplan"
      ref="stageRef"
      :floorplan="activeFloorplan"
      :rooms="activeFloorplan.rooms || []"
      :items="items"
      :walls="walls"
      :view-mode="viewMode"
      :active-id="activeItem?.id"
      :base-map-url="baseMapUrl"
      :floorplan-dim="dim"
      :icon-glow="glow"
      @pick="(item: any) => emit('pick', item)"
    />
    <div v-else class="sst__empty">
      <Icon icon="mdi:floor-plan" :size="30" />
      <p>这个方案还没有户型图</p>
    </div>

    <!-- 楼层切换：单层时整块不渲染 -->
    <div v-if="floorplans.length > 1" class="sst__floors">
      <button
        v-for="fp in floorplans"
        :key="fp.id"
        :class="{ on: String(fp.id) === String(activeFloorplan?.id) }"
        @click="emit('pick-floor', fp.id)"
      >
        {{ fp.name || '未命名楼层' }}
      </button>
    </div>

    <!--
      设备控制小卡：点在哪个点位，卡片就贴在它旁边（右侧放不下自动翻到左侧）

      原先是压在户型图右上角的一块固定卡片（216px 常驻），点一个灯就把图挤掉一角；
      再后来改成居中大浮窗，又遮住半张图。现在是 272px 的锚定小卡，
      不占布局、不盖整图，关掉即完全消失。

      allowDevice 打开时给完整控件（开关 / 亮度 / 色温 / 窗帘 / 温度），
      关掉时同一个小卡退回只读信息 —— 有些门店不想让客户在自己家里乱点真机。
    -->
    <DevicePopup
      v-if="activeItem"
      :item="activeItem"
      :anchor="anchor"
      :allow-device="allowDevice"
      :room-name="roomNameOf(activeItem)"
      :control-handler="onDeviceChanged"
      @close="emit('close-item')"
      @device-changed="onDeviceChanged"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import ViewerStage from '../viewer/ViewerStage.vue'
import DevicePopup from '../device/DevicePopup.vue'
import { controlSharedItem } from '@/api/saas/plan/share'
import { applyLocalControl } from '../viewer/scenePlayer'
import { ElMessage } from 'element-plus'

defineOptions({ name: 'ShareStage' })

const props = defineProps<{
  /** 装修渲染图：有就替掉线稿底图 */
  baseMapUrl?: string
  floorplans: any[]
  activeFloorplanId: any
  viewMode: 'top' | 'iso'
  /** 已叠加播放状态的点位（useSharePlayer 的输出） */
  items: any[]
  /** 是否允许客户操作设备 */
  allowDevice?: boolean
  /** 分享 token：控制接口用它授权 */
  shareToken?: string
  /**
   * 设备状态更新后的回调（父组件把新状态写进播放器的 overrides）
   *
   * <p>不用 emit：实测 `@device-changed` 在这个页面收不到 —— 和 DeviceControlPanel
   * 的 `@changed` 是同一个毛病。直接给函数最稳。
   */
  deviceUpdateHandler?: (payload: { itemId: any; visual: any }) => void
  walls: any[]
  activeItem: any
  /** 演示视觉参数（透传给 ViewerStage） */
  dim?: number
  glow?: number
}>()

const emit = defineEmits<{
  pick: [item: any]
  'pick-floor': [id: any]
  'close-item': []
  'device-changed': [payload: { itemId: any; visual: any }]
}>()

/**
 * 客户在分享页上操作设备
 *
 * <p>两条路，按 allowDevice 分：
 *   - false（演示模式 / 只读链接）：**一个请求都不发**，只用 service/data 本地换算
 *     visual 再交给父组件写 overrides。公开控制接口对这类分享直接返回
 *     SHARE_DEVICE_DISABLED，发了只会弹「未开放设备操作」且画面零变化。
 *   - true：走后端的公开控制接口（token 授权）。失败时把后端的中文原话抛出来 ——
 *     「这条分享没有开放设备操作」「设备离线」这些客户看得懂，
 *     换成「操作失败」他就只能找客服。
 */
const onDeviceChanged = async (payload?: { service: string; data?: Record<string, any> }) => {
  const item = props.activeItem
  if (!item || !payload) {
    return
  }
  /*
   * 用 falsy 判断而不是 === false：DevicePopup 里 `demoOnly = !allowDevice`、
   * 页脚也是 `if (!allowDevice)`，两边必须同一口径 —— 否则不传这个 prop 时
   * 卡片按演示模式渲染（能点），这里却仍然发请求，又是一次「点了报错」。
   */
  if (!props.allowDevice) {
    const visual = applyLocalControl(item, payload)
    if (visual) {
      if (props.deviceUpdateHandler) {
        props.deviceUpdateHandler({ itemId: item.id, visual })
      } else {
        emit('device-changed', { itemId: item.id, visual })
      }
    }
    return
  }
  const token = props.shareToken
  if (!token) {
    return
  }
  try {
    const res = await controlSharedItem(token, item.id, payload.service, payload.data)
    if (res.success === false) {
      ElMessage.warning(res.message || '下发失败')
      return
    }
    // 用后端回读的真实状态覆盖本地，画布上的光效跟着变
    if (res.visual) {
      if (props.deviceUpdateHandler) {
        props.deviceUpdateHandler({ itemId: item.id, visual: res.visual })
      } else {
        emit('device-changed', { itemId: item.id, visual: res.visual })
      }
    }
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败')
  }
}

const stageRef = ref<any>()

/**
 * 点位中心（视口坐标）—— 卡片用它定位
 *
 * <p>`.vpoint` 是 0×0 的定位锚，可见圆形是里面的 `.vpoint-inner`，
 * 优先量后者；拿不到时退回前者（0×0 的中心就是点位本身）。
 */
const anchor = ref<{ x: number; y: number } | null>(null)

const rememberAnchor = (e: MouseEvent) => {
  const t = e.target as HTMLElement | null
  const el = t?.closest?.('.vpoint-inner') || t?.closest?.('.vpoint')
  if (!el) {
    return
  }
  const r = el.getBoundingClientRect()
  anchor.value = { x: r.left + r.width / 2, y: r.top + r.height / 2 }
}

const activeFloorplan = computed(
  () =>
    props.floorplans.find((f) => String(f.id) === String(props.activeFloorplanId)) ||
    props.floorplans[0] ||
    null
)

// 产品名可能为空（样本点位没绑产品），浮窗内部会退回设备域（灯 / 窗帘 / 空调）
const roomNameOf = (item: any) => {
  const room = (activeFloorplan.value?.rooms || []).find(
    (r: any) => String(r.id) === String(item?.roomId)
  )
  return room?.name || ''
}

/** 换楼层后要让画布重新适配视口，否则新图沿用上一层的缩放 */
const fit = () => stageRef.value?.fit?.()

defineExpose({ fit })
</script>

<style scoped>
/*
 * 舞台：不再铺自己的底色
 *
 * 原来 `background: var(--surface-page)`（var(--color-palette-ebedf4) 浅灰），而外层页面用的是
 * `--surface-stage` —— 两个色不一样，于是画布区域就成了一块「宽屏灰框」。
 * 用户原话「不是完美融入到 web 底背景的，加载 web 界面也会出现，非常碍事」。
 *
 * 改透明后由最外层页面底色统一决定，视觉上真正无缝。
 */
.sst {
  position: relative;
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  background: transparent;
}

.sst__empty {
  display: flex;
  position: absolute;
  inset: 0;
  flex-direction: column;
  gap: 10px;
  align-items: center;
  justify-content: center;
  color: var(--text-secondary);
}

.sst__floors {
  display: flex;
  position: absolute;
  top: 12px;
  left: 12px;
  gap: 4px;
  padding: 3px;
  background: var(--surface-card);
  border: 1px solid var(--border-base);
  border-radius: 10px;
  box-shadow: 0 2px 10px rgb(28 27 46 / 8%);

  button {
    padding: 5px 10px;
    font-size: 12px;
    color: var(--text-secondary);
    cursor: pointer;
    background: transparent;
    border: 0;
    border-radius: 7px;

    &.on {
      color: var(--accent-text);
      background: var(--state-info-bg);
    }
  }
}

@media (max-width: 860px) {
  .sst__floors {
    top: 10px;
    left: 10px;
  }
}

@media print {
  .sst {
    display: none !important;
  }
}
</style>
