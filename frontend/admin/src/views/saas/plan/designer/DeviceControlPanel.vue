<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    设备参数控制面板（设计器右侧属性区用）
    只负责「按 deviceVisual 长出对应的控件」，真实下发走 controlDevice。
    不可用设备一律禁用控件 —— 让人点一个点了没反应的滑杆比直接禁用更糟。
  -->
  <div v-if="visual" class="dcp" :class="variant === 'glass' ? 'dcp--glass' : ''">
    <div class="dcp-head">
      <span class="dcp-domain">{{ domainLabel }}</span>
      <el-switch
        v-if="canToggle"
        :model-value="Boolean(visual.on)"
        :disabled="disabled"
        size="small"
        @change="toggle"
      />
    </div>

    <!-- 灯：亮度 -->
    <div v-if="visual.domain === 'light' && visual.brightnessPct != null" class="dcp-row">
      <span class="dcp-label">亮度</span>
      <el-slider
        :model-value="visual.brightnessPct"
        :min="1"
        :max="100"
        :disabled="disabled || !visual.on"
        size="small"
        class="dcp-slider"
        @change="(v) => setBrightness(Number(v))"
      />
      <span class="dcp-value">{{ visual.brightnessPct }}%</span>
    </div>

    <!-- 灯：色温 -->
    <div v-if="visual.domain === 'light' && visual.colorTempK" class="dcp-row">
      <span class="dcp-label">色温</span>
      <el-slider
        :model-value="visual.colorTempK"
        :min="2000"
        :max="6500"
        :step="100"
        :disabled="disabled || !visual.on"
        size="small"
        class="dcp-slider"
        @change="(v) => setColorTemp(Number(v))"
      />
      <span class="dcp-value">{{ visual.colorTempK }}K</span>
    </div>

    <!-- 窗帘：开合 -->
    <div v-if="visual.domain === 'cover' && visual.positionPct != null" class="dcp-row">
      <span class="dcp-label">开合</span>
      <el-slider
        :model-value="visual.positionPct"
        :min="0"
        :max="100"
        :disabled="disabled"
        size="small"
        class="dcp-slider"
        @change="(v) => setCoverPosition(Number(v))"
      />
      <span class="dcp-value">{{ visual.positionPct }}%</span>
    </div>

    <!-- 空调：温度 -->
    <div v-if="visual.domain === 'climate' && visual.targetTemp != null" class="dcp-row">
      <span class="dcp-label">温度</span>
      <el-slider
        :model-value="Number(visual.targetTemp)"
        :min="16"
        :max="30"
        :step="0.5"
        :disabled="disabled || !visual.on"
        size="small"
        class="dcp-slider"
        @change="(v) => setTemperature(Number(v))"
      />
      <span class="dcp-value">{{ visual.targetTemp }}°C</span>
    </div>

    <div class="dcp-foot">
      <el-tag v-if="visual.available === false" type="info" size="small">设备不可用</el-tag>
      <span v-else class="dcp-state">{{ visual.stateText || '—' }}</span>
      <span v-if="pending" class="dcp-pending">下发中…</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { controlPlanItem, type DeviceVisual } from '@/api/saas/plan/designer'
import { controlDevice } from '@/api/saas/iot/device'

/**
 * variant：
 *   default = 设计器属性面板里的紧凑样式
 *   glass   = 演示视图浮层用的玻璃卡片样式（更细的滑杆、更轻的分隔）
 * 两处复用同一套下发逻辑，只换外观 —— 复制一份控件必然漂移。
 */
const props = defineProps<{
  /**
   * 由父组件负责下发
   *
   * <p>分享页没有登录态，内部调的 `controlPlanItem` / `controlDevice` 都要登录用户，
   * 必然 401 —— 然后进 catch 弹「下发失败」、**压根没 emit**，客户点了就是「没反应」。
   *
   * <p>开这个开关后，面板只负责「算出要调什么服务」并 emit，
   * 真正发哪个接口由父组件定（分享页走 token 授权的公开接口）。
   */
  externalControl?: boolean
  /**
   * 由外部处理下发的回调（优先于 emit）
   *
   * <p><b>★ 名字不能以 on 开头</b>：Vue 3 把 `onXxx` 形式的 prop 一律当作事件监听器，
   * `:on-external-control="fn"` 会被解析成 `@external-control`，普通 prop 拿不到值。
   * 实测白折腾了一轮：prop 里声明了、模板也传了，运行到这里永远是 undefined。
   *
   * <p>为什么还需要这个而不是只用 emit：分享页的 `@changed` 也收不到
   * （toggle/send 都执行了，父组件处理函数一次都没跑）。直接调函数最稳。
   */
  controlHandler?: (payload: { service: string; data?: Record<string, any> }) => void
  visual?: DeviceVisual
  deviceId?: number
  variant?: 'default' | 'glass'
  /** 点位 id：未绑实体时用它写本地状态（虚拟设备） */
  itemId?: any
  /** 状态来源：ha 走真实下发，local 走本地状态；不传则按 deviceId 是否存在推断 */
  source?: 'ha' | 'local'
}>()
/**
 * changed 事件带上「刚下发了什么」
 *
 * <p>调用方拿得到 service/data 就能**本地更新**那一个点位的状态，
 * 不必为了一个开关去重拉整个方案（designer/get + scenes + plan/get 三个请求）。
 * 演示时客户连点几下，不做这个优化会明显卡。
 *
 * <p>不带参数时行为与以前完全一致（老调用方忽略多出来的 payload 即可）。
 */
/*
 * 用 tuple 写法声明 emits。
 *
 * 原来写的是函数式 `(e: 'changed', payload?): void` —— 类型上没问题、编译也过，
 * 但实测运行时父组件的 @changed 收不到（分享页点了开关，父组件里的处理函数压根没执行）。
 * tuple 写法是 Vue 3.5 推断 runtime emits 最稳的形式。
 */
const emit = defineEmits<{
  changed: [payload?: { service: string; data?: Record<string, any> }]
}>()

const pending = ref(false)

/*
 * 离线不禁用控件，只保留 pending（防连点重复下发）。
 *
 * 以前这里是 `available === false || pending`，设备一离线整个面板变灰、点不动。
 * 结果是用户只看到「灰按钮」，不知道是网络问题、网关掉了、还是页面坏了，
 * 也没法确认「点了到底会不会有反应」。
 *
 * 现在允许点：点下去会真的下发，后端回读发现状态仍是 unavailable，
 * 会返回 success=false + 「设备当前离线（HA 状态 unavailable），指令未下发……」，
 * 前端在 :213 用 ElMessage.warning 把原因弹出来。这样用户拿到的是明确诊断，不是一片灰。
 *
 * 面板里 :82 仍保留「设备不可用」标签，状态照样可见。
 */
const disabled = computed(() => pending.value)

/** 只有这四类能直接开关；锁与报警面板禁止在图上一点就开（沿用安全边界） */
const canToggle = computed(() => {
  const domain = props.visual?.domain
  return domain === 'light' || domain === 'switch' || domain === 'fan' || domain === 'climate'
})

const domainLabel = computed(() => {
  const map: Record<string, string> = {
    light: '灯',
    switch: '开关',
    fan: '风扇',
    cover: '窗帘',
    climate: '空调',
    sensor: '传感器',
    media_player: '播放器',
    lock: '门锁'
  }
  return map[props.visual?.domain || ''] || props.visual?.domain || '设备'
})

/**
 * 下发控制
 *
 * 两条链路，前端只认「这个点位的视觉状态来源」：
 *   source=ha    → /saas/iot/device/control（真实设备）
 *   source=local → /saas/plan/designer/item/control（本地状态，HA 是可选能力）
 * 都不满足就直接退出，避免发出一个必然失败的请求。
 */
const send = async (service: string, data?: Record<string, any>) => {
  if (props.externalControl) {
    // 只算要怎么调，真正发请求交给父组件
    if (props.controlHandler) {
      props.controlHandler({ service, data })
    } else {
      emit('changed', { service, data })
    }
    return
  }
  const useLocal = props.source === 'local' && props.itemId
  if (!useLocal && !props.deviceId) {
    return
  }
  /*
   * 防重入：上一发还没回来就忽略新的。
   *
   * 实测过一次点击发出两个 turn_on/turn_off —— 对「开/关」这种幂等操作是浪费，
   * 对 toggle 是灾难（调两次等于没调）。滑块拖动也会高频触发，必须拦住。
   */
  if (pending.value) {
    return
  }
  pending.value = true
  try {
    const res: any = useLocal
      ? await controlPlanItem({ itemId: props.itemId, service, data })
      : await controlDevice({ deviceId: props.deviceId!, service, data })
    // 后端返回 { success, message }：success=false 时要把原因说出来，
    // 否则用户只看到开关弹回去，不知道为什么
    if (res && res.success === false) {
      ElMessage.warning(res.message || '下发失败')
    }
    emit('changed', { service, data })
  } catch (e: any) {
    ElMessage.error(e?.message || '下发失败')
  } finally {
    pending.value = false
  }
}

const toggle = (value: boolean | string | number) => {
  send(value ? 'turn_on' : 'turn_off')
}

const setBrightness = (pct: number) => send('turn_on', { brightness_pct: pct })

const setColorTemp = (kelvin: number) => send('turn_on', { color_temp_kelvin: kelvin })

const setCoverPosition = (pct: number) => send('set_cover_position', { position: pct })

const setTemperature = (temp: number) => send('set_temperature', { temperature: temp })
</script>

<style scoped>
.dcp {
  margin: 8px 0 12px;
  padding: 12px;
  border-radius: 8px;
  background: var(--el-fill-color-lighter);
}

.dcp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.dcp-domain {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.dcp-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 4px 0;
}

.dcp-label {
  flex: 0 0 28px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.dcp-slider {
  flex: 1;
  min-width: 0;
}

.dcp-value {
  flex: 0 0 48px;
  text-align: right;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-regular);
}

.dcp-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.dcp-pending {
  color: var(--el-color-primary);
}

/* ============ 玻璃卡片变体（方案演示视图用） ============ */
.dcp--glass {
  padding: 0;

  .dcp-head {
    padding-bottom: 8px;
    margin-bottom: 8px;
    border-bottom: 1px solid rgb(120 110 96 / 10%);
  }

  .dcp-domain {
    font-size: 12px;
    /* var(--color-palette-8d8478) 白底 3.68:1 / 实际卡片 3.4:1，不到 AA 4.5；var(--color-palette-6b6257) 白底 5.9:1 */
    color: var(--color-palette-6b6257);
  }

  .dcp-row {
    margin-bottom: 8px;
  }

  .dcp-label {
    font-size: 11px;
    /* var(--color-palette-a89f92) 白底 2.61:1 / 实际卡片 2.4:1；var(--color-palette-6f675c) 白底 5.6:1 */
    color: var(--color-palette-6f675c);
  }

  .dcp-value {
    font-size: 11px;
    color: var(--color-palette-3f3b36);
  }

  /* 细滑杆：玻璃卡片里粗滑杆会显得笨重 */
  /* 用项目主色（靛蓝），不是参考视频的暖黄 */
  :deep(.el-slider__runway) {
    height: 3px;
    background: var(--color-palette-e8eaf3);
  }

  :deep(.el-slider__bar) {
    height: 3px;
    background: var(--brand-primary);
  }

  :deep(.el-slider__button) {
    width: 12px;
    height: 12px;
    border: 2px solid var(--accent-text);
  }

  :deep(.el-slider) {
    --el-slider-height: 3px;
  }
}

</style>
