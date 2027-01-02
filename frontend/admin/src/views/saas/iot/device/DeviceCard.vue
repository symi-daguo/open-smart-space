<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div
    class="dev-tile"
    :class="{
      'is-off': !isActive,
      'is-unavailable': !device.available,
      'is-readonly': isReadonly
    }"
  >
    <!-- 第一行：图标 + 名称/状态 + 主控件 -->
    <div class="tile-row">
      <div class="tile-icon">
        <Icon :icon="iconName" :size="22" />
      </div>

      <div class="tile-main">
        <div class="tile-name" :title="device.friendlyName || device.entityId">
          {{ device.friendlyName || shortEntity }}
        </div>
        <div class="tile-sub">
          <span class="tile-state">{{ stateText }}</span>
          <span v-if="device.roomName" class="tile-meta">· {{ device.roomName }}</span>
          <!-- 没有控制权限时明确标出来：让人知道「按钮点不动」是权限，不是坏了 -->
          <span v-if="!canControl" class="ro-badge">只读</span>
        </div>
      </div>

      <!-- 主控件：按设备类型给不同的东西 -->
      <div class="tile-action">
        <!-- 开关类：灯 / 开关 / 风扇 -->
        <el-switch
          v-if="hasPowerSwitch"
          :model-value="isActive"
          :disabled="!canControl || !device.available || busy"
          :loading="busy"
          size="small"
          @change="togglePower"
        />

        <!-- 窗帘：开 / 停 / 关 -->
        <div v-else-if="device.domain === 'cover'" class="cover-btns">
          <el-button
            size="small"
            circle
            :disabled="!canControl || !device.available || busy"
            title="打开"
            @click="callService('open_cover')"
          >
            <Icon icon="ep:top" />
          </el-button>
          <el-button
            size="small"
            circle
            :disabled="!canControl || !device.available || busy"
            title="暂停"
            @click="callService('stop_cover')"
          >
            <Icon icon="ep:video-pause" />
          </el-button>
          <el-button
            size="small"
            circle
            :disabled="!canControl || !device.available || busy"
            title="关闭"
            @click="callService('close_cover')"
          >
            <Icon icon="ep:bottom" />
          </el-button>
        </div>

        <!-- 门锁：锁定 / 解锁 -->
        <el-button
          v-else-if="device.domain === 'lock'"
          size="small"
          :type="isActive ? 'success' : 'info'"
          :disabled="!canControl || !device.available || busy"
          :loading="busy"
          @click="callService(isActive ? 'unlock' : 'lock')"
        >
          {{ isActive ? '已锁' : '已开' }}
        </el-button>

        <!-- 扫地机：启动 / 暂停 / 回充 -->
        <div v-else-if="device.domain === 'vacuum'" class="cover-btns">
          <el-button size="small" circle :disabled="!canControl || !device.available || busy" title="启动" @click="callService('start')">
            <Icon icon="ep:video-play" />
          </el-button>
          <el-button size="small" circle :disabled="!canControl || !device.available || busy" title="暂停" @click="callService('pause')">
            <Icon icon="ep:video-pause" />
          </el-button>
          <el-button size="small" circle :disabled="!canControl || !device.available || busy" title="回充" @click="callService('return_to_base')">
            <Icon icon="ep:home-filled" />
          </el-button>
        </div>

        <!-- 影音：播放 / 暂停 -->
        <el-button
          v-else-if="device.domain === 'media_player'"
          size="small"
          circle
          :disabled="!canControl || !device.available || busy"
          :loading="busy"
          @click="callService(isActive ? 'media_pause' : 'media_play')"
        >
          <Icon :icon="isActive ? 'ep:video-pause' : 'ep:video-play'" />
        </el-button>

        <!-- 只读：传感器直接显示数值 -->
        <div v-else-if="isReadonly" class="tile-value">
          <span class="num">{{ displayValue }}</span>
          <span v-if="unit" class="unit">{{ unit }}</span>
        </div>

        <!-- 兜底：能控制但没专门 UI 的类型（如 climate 的开关） -->
        <el-button v-else-if="device.domain === 'climate'" size="small" :disabled="!canControl || !device.available || busy" @click="callService('turn_off')">
          关
        </el-button>
      </div>
    </div>

    <!-- 第二行：亮度 / 位置 / 温度等连续量 -->
    <div v-if="sliderConfig && device.available" class="tile-slider">
      <Icon :icon="sliderConfig.icon" :size="14" class="slider-icon" />
      <el-slider
        v-model="sliderValue"
        :min="sliderConfig.min"
        :max="sliderConfig.max"
        :step="sliderConfig.step"
        :show-tooltip="false"
        size="small"
        :disabled="!canControl || busy"
        @change="onSliderCommit"
      />
      <span class="slider-num">{{ sliderConfig.format(sliderValue) }}</span>
    </div>

    <!-- 空调：目标温度 -->
    <div v-if="device.domain === 'climate' && device.available" class="tile-climate">
      <el-button size="small" circle :disabled="!canControl || busy" @click="stepTemp(-1)">
        <Icon icon="ep:minus" />
      </el-button>
      <span class="temp">{{ targetTemp }}°C</span>
      <el-button size="small" circle :disabled="!canControl || busy" @click="stepTemp(1)">
        <Icon icon="ep:plus" />
      </el-button>
      <span class="mode">{{ modeText }}</span>
    </div>

    <!-- 底部：实体 ID（排查用，默认淡显） -->
    <div class="tile-foot">
      <span class="entity">{{ device.entityId }}</span>
      <el-button link size="small" @click="$emit('edit', device)">
        <Icon icon="ep:setting" />
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { controlDevice } from '@/api/saas/iot/device'
import { hasPermission } from '@/directives/permission/hasPermi'

const props = defineProps<{ device: any }>()
const emit = defineEmits(['edit', 'changed'])

const message = useMessage()
const busy = ref(false)

/**
 * 控制按钮的权限预判（和后端 canControl 是两道独立防线）
 *
 * 后端会在 scene/device 控制接口上校验「本实例授权级别 ≥ 控制」，没权限直接 403；
 * 但 axios 拦截器遇到 403 会先弹一条红条再 reject，卡片上却什么都没变 ——
 * 用户会以为设备坏了。所以这里先按权限点预判：没权限就把控件置灰 + 标「只读」，
 * 顺手在 callService 里兜一层，连请求都不发。
 */
const canControl = computed(() => hasPermission(['saas:iot:device:control']))

/** 本地状态：乐观更新用，避免点了开关要等接口回来才变 */
const localState = ref(props.device.state)
const localAttrs = ref<any>(props.device.attributes || {})

watch(
  () => props.device.state,
  (v) => {
    localState.value = v
    localAttrs.value = props.device.attributes || {}
  }
)
watch(
  () => props.device.attributes,
  (v) => {
    localAttrs.value = v || {}
  }
)

const attrs = computed(() => {
  const a = localAttrs.value
  if (!a) return {}
  if (typeof a === 'string') {
    try {
      return JSON.parse(a)
    } catch {
      return {}
    }
  }
  return a
})

const shortEntity = computed(() => String(props.device.entityId || '').split('.')[1] || '')

/** 明确「开着」的状态值集合（HA 各域不统一） */
const ACTIVE_STATES = [
  'on', 'open', 'opening', 'playing', 'heat', 'cool', 'heat_cool',
  'auto', 'dry', 'fan_only', 'cleaning', 'unlocked', 'home'
]

const isActive = computed(() => ACTIVE_STATES.includes(String(localState.value)))

const isReadonly = computed(() =>
  ['sensor', 'binary_sensor'].includes(props.device.domain)
)

const hasPowerSwitch = computed(() =>
  ['light', 'switch', 'fan', 'input_boolean'].includes(props.device.domain)
)

/** 图标按域映射 —— 和 HA 的 tile card 一个思路：一眼能认出来是什么设备 */
const iconName = computed(() => {
  const map: Record<string, string> = {
    light: 'ep:sunny',
    switch: 'ep:switch',
    cover: 'ep:sort',
    climate: 'ep:wind-power',
    fan: 'ep:refresh',
    sensor: 'ep:odometer',
    binary_sensor: 'ep:aim',
    lock: 'ep:lock',
    media_player: 'ep:video-play',
    vacuum: 'ep:magic-stick'
  }
  return map[props.device.domain] || 'ep:document'
})

const unit = computed(() => attrs.value.unit_of_measurement || '')

const displayValue = computed(() => {
  const v = localState.value
  if (v === 'unavailable' || v === 'unknown' || v == null) return '—'
  // 数值状态保留一位小数，别把 23.45678 全铺出来
  const n = Number(v)
  return Number.isFinite(n) ? String(Math.round(n * 10) / 10) : String(v)
})

const stateText = computed(() => {
  const d = props.device.domain
  const s = String(localState.value)
  if (!props.device.available || s === 'unavailable') return '离线'
  if (d === 'light') {
    if (s !== 'on') return '已关闭'
    const b = attrs.value.brightness
    return b ? `已开启 · 亮度 ${Math.round((b / 255) * 100)}%` : '已开启'
  }
  if (d === 'cover') {
    const pos = attrs.value.current_position
    if (s === 'open') return pos != null ? `已打开 ${pos}%` : '已打开'
    if (s === 'opening') return '正在打开'
    if (s === 'closing') return '正在关闭'
    return '已关闭'
  }
  if (d === 'climate') {
    const cur = attrs.value.current_temperature
    return cur != null ? `${modeText.value} · 当前 ${cur}°C` : modeText.value
  }
  if (d === 'lock') return s === 'locked' ? '已锁定' : s === 'unlocked' ? '已解锁' : s
  if (d === 'vacuum') return s === 'cleaning' ? '清扫中' : s === 'docked' ? '在充电座' : s
  if (d === 'sensor' || d === 'binary_sensor') {
    const cls = attrs.value.device_class
    if (d === 'binary_sensor') {
      if (cls === 'door') return s === 'on' ? '已打开' : '已关闭'
      if (cls === 'motion') return s === 'on' ? '有人移动' : '无人'
      if (cls === 'moisture') return s === 'on' ? '检测到水' : '干燥'
      return s === 'on' ? '触发' : '正常'
    }
    return displayValue.value + (unit.value ? ' ' + unit.value : '')
  }
  if (d === 'media_player') return s === 'playing' ? '播放中' : s === 'paused' ? '已暂停' : s === 'off' ? '已关闭' : s
  return s === 'on' ? '已开启' : s === 'off' ? '已关闭' : s
})

const modeText = computed(() => {
  const m: Record<string, string> = {
    cool: '制冷', heat: '制热', heat_cool: '自动', auto: '自动',
    dry: '除湿', fan_only: '送风', off: '关闭'
  }
  return m[String(attrs.value.hvac_mode || localState.value)] || '未知'
})

const targetTemp = computed(() => {
  const t = attrs.value.temperature
  return t != null ? Math.round(Number(t) * 2) / 2 : 26
})

// ---------- 滑条：只有连续量才给 ----------
const sliderValue = ref(0)

const sliderConfig = computed(() => {
  const d = props.device.domain
  if (d === 'light') {
    const b = Number(attrs.value.brightness ?? 0)
    return {
      icon: 'ep:sunny',
      min: 0,
      max: 100,
      step: 1,
      // 滑条用百分比，提交时换算回 0-255（HA 的 brightness 是这个范围）
      init: Math.round((b / 255) * 100),
      format: (v: number) => `${v}%`,
      service: 'turn_on',
      payload: (v: number) => ({ brightness: Math.round((v / 100) * 255) })
    }
  }
  if (d === 'cover') {
    const p = Number(attrs.value.current_position ?? 0)
    return {
      icon: 'ep:sort',
      min: 0,
      max: 100,
      step: 1,
      init: p,
      format: (v: number) => `${v}%`,
      service: 'set_cover_position',
      payload: (v: number) => ({ position: v })
    }
  }
  if (d === 'fan') {
    const p = Number(attrs.value.percentage ?? 0)
    return {
      icon: 'ep:refresh',
      min: 0,
      max: 100,
      step: 1,
      init: p,
      format: (v: number) => `${v}%`,
      service: 'set_percentage',
      payload: (v: number) => ({ percentage: v })
    }
  }
  return null
})

watch(
  () => [props.device.id, sliderConfig.value?.init],
  () => {
    if (sliderConfig.value) sliderValue.value = sliderConfig.value.init
  },
  { immediate: true }
)

const onSliderCommit = async (v: number) => {
  const cfg = sliderConfig.value
  if (!cfg) return
  await callService(cfg.service, cfg.payload(v))
}

const stepTemp = async (delta: number) => {
  const next = Math.min(35, Math.max(5, targetTemp.value + delta))
  await callService('set_temperature', { temperature: next })
}

// ---------- 统一的服务调用 ----------
const callService = async (service: string, data?: Record<string, any>) => {
  if (busy.value) return
  // 兜底：控件已经置灰，但滑条/键盘等路径仍可能触发，别把注定 403 的请求发出去
  if (!canControl.value) {
    message.warning('当前账号只有查看权限，不能控制设备')
    return
  }
  busy.value = true
  try {
    const res: any = await controlDevice({ deviceId: props.device.id, service, data })
    const d = res?.data || res
    if (d && d.success === false) {
      message.error(d.message || '控制失败')
      return
    }
    // 状态以服务端回读的为准，读不到就先乐观显示
    if (d?.state) {
      localState.value = d.state
    } else if (service === 'turn_on' || service === 'open_cover') {
      localState.value = 'on'
    } else if (service === 'turn_off' || service === 'close_cover') {
      localState.value = 'off'
    }
    emit('changed')
  } catch (e: any) {
    // 业务异常已在拦截器提示过，这里不再重复弹
  } finally {
    busy.value = false
  }
}

const togglePower = (val: any) => {
  callService(val ? 'turn_on' : 'turn_off')
}

defineOptions({ name: 'DeviceCard' })
</script>

<style scoped>
/* 布局与配色参考 HA 的 tile card：圆角卡片、左侧彩色图标、右侧主控件。
   没有直接引 HA 的前端包（那是 Web Components，需要整套 HA 运行时），
   但交互模式保持一致，用户从 HA 迁过来不用重新学。 */
.dev-tile {
  /* 跟随主题：原来写死 var(--color-palette-ffffff)，深色主题下设备卡片是一格格白块，
     和周围深色内容区拼在一起很突兀。--el-bg-color / --el-border-color-lighter
     都是 Element Plus 的主题变量，浅色深色自动切换。 */
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-e7e9ef));
  border-radius: 12px;
  padding: 12px 16px 8px;
  transition: box-shadow 0.18s, border-color 0.18s;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.dev-tile:hover {
  box-shadow: 0 2px 12px rgba(31, 41, 55, 0.08);
  border-color: var(--el-border-color, var(--color-palette-d6dae4));
}
.dev-tile.is-off .tile-icon {
  background: var(--el-fill-color-light, var(--color-palette-f2f3f7));
  color: var(--el-text-color-placeholder, var(--color-palette-9aa1b0));
}
.dev-tile.is-unavailable {
  opacity: 0.62;
}
.dev-tile.is-unavailable .tile-icon {
  background: var(--el-fill-color-light, var(--color-palette-f5f5f5));
  color: var(--el-text-color-disabled, var(--color-palette-c0c4cc));
}

.tile-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

/* 开启态用琥珀色，和 HA 一致（一眼区分开/关） */
.tile-icon {
  width: 38px;
  height: 38px;
  border-radius: 8px;
  background: var(--state-warning-bg);
  color: var(--color-palette-f0a020);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.tile-main {
  flex: 1;
  min-width: 0;
}
.tile-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.tile-sub {
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.tile-state {
  color: var(--text-regular);
}
.tile-meta {
  color: var(--text-secondary);
}
.tile-meta.offline {
  color: var(--color-palette-e6a23c);
}

/* 只读角标：和「离线」区分开，一个讲权限一个讲状态 */
.ro-badge {
  margin-left: 8px;
  padding: 0 8px;
  border-radius: 4px;
  background: var(--surface-subtle);
  color: var(--text-secondary);
  font-size: 11px;
  line-height: 16px;
}

.tile-action {
  flex-shrink: 0;
  display: flex;
  align-items: center;
}

.cover-btns {
  display: flex;
  gap: 4px;
}

/* 只读传感器的数值要突出，别跟状态文字混在一起 */
.tile-value {
  text-align: right;
  line-height: 1.1;
}
.tile-value .num {
  font-size: 20px;
  font-weight: 600;
  color: var(--text-primary);
}
.tile-value .unit {
  font-size: 11px;
  color: var(--text-secondary);
  margin-left: 4px;
}

.tile-slider {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 4px;
}
.slider-icon {
  color: var(--text-secondary);
  flex-shrink: 0;
}
.tile-slider :deep(.el-slider) {
  flex: 1;
}
.slider-num {
  font-size: 12px;
  color: var(--text-regular);
  width: 34px;
  text-align: right;
  flex-shrink: 0;
}

.tile-climate {
  display: flex;
  align-items: center;
  gap: 8px;
}
.tile-climate .temp {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  min-width: 52px;
  text-align: center;
}
.tile-climate .mode {
  font-size: 12px;
  color: var(--text-secondary);
  margin-left: auto;
}

.tile-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-top: 1px dashed var(--color-palette-f0f1f5);
  padding-top: 4px;
}
.entity {
  font-size: 11px;
  color: var(--text-placeholder);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
