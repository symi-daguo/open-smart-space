<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <aside class="tw-insp" role="dialog" aria-modal="false" :aria-label="`${itemName} 设备详情`">
    <header class="tw-insp__head">
      <div class="tw-insp__ico" :class="{ 'is-on': isOn }">
        <Icon :icon="adapterIcon" :size="22" />
      </div>
      <div class="tw-insp__titles">
        <div class="tw-insp__name" :title="itemName">{{ itemName }}</div>
        <div class="tw-insp__crumb">
          {{ floorName }} · {{ roomName }} / {{ sourceText }}
        </div>
      </div>
      <button class="tw-icon-btn" type="button" aria-label="关闭设备详情" title="关闭 (Esc)" @click="emit('close')">
        <Icon icon="mdi:close" :size="18" />
      </button>
    </header>

    <div v-if="unavailable" class="tw-insp__banner" role="status">
      <Icon icon="mdi:alert-circle-outline" :size="15" />
      设备当前不可用，控制已禁用
    </div>

    <!-- ============ 灯具 ============ -->
    <div v-if="adapter === 'light'" class="tw-insp__body">
      <div class="tw-row tw-row--switch">
        <div>
          <div class="tw-row__label">开关</div>
          <div class="tw-row__hint">{{ isOn ? '已开启' : '已关闭' }}</div>
        </div>
        <button
          type="button"
          class="tw-switch"
          role="switch"
          :aria-checked="isOn"
          :aria-label="`${itemName} 开关`"
          :disabled="disabled"
          :class="{ 'is-on': isOn }"
          @click="togglePower"
        >
          <span class="tw-switch__dot"></span>
        </button>
      </div>

      <div class="tw-row tw-row--col">
        <div class="tw-row__between">
          <span class="tw-row__label">亮度</span>
          <span class="tw-value">{{ brightness }}%</span>
        </div>
        <input
          v-model.number="brightness"
          class="tw-range"
          type="range"
          min="1"
          max="100"
          step="1"
          aria-label="亮度百分比"
          :disabled="disabled || !isOn"
          :style="{ '--pct': `${brightness}%` }"
          @change="commitBrightness"
        />
      </div>

      <div class="tw-row tw-row--col">
        <div class="tw-tabs" role="tablist" aria-label="灯光颜色模式">
          <button
            type="button"
            role="tab"
            class="tw-tabs__btn"
            :class="{ 'is-active': colorTab === 'temp' }"
            :aria-selected="colorTab === 'temp'"
            @click="colorTab = 'temp'"
          >
            色温
          </button>
          <button
            type="button"
            role="tab"
            class="tw-tabs__btn"
            :class="{ 'is-active': colorTab === 'color' }"
            :aria-selected="colorTab === 'color'"
            @click="colorTab = 'color'"
          >
            彩光
          </button>
        </div>

        <template v-if="colorTab === 'temp'">
          <div class="tw-row__between">
            <span class="tw-row__hint">冷暖白</span>
            <span class="tw-value">{{ colorTemp }}K</span>
          </div>
          <input
            v-model.number="colorTemp"
            class="tw-range tw-range--temp"
            type="range"
            min="2700"
            max="6500"
            step="100"
            aria-label="色温"
            :disabled="disabled || !isOn"
            :style="{ '--pct': `${((colorTemp - 2700) / (6500 - 2700)) * 100}%` }"
            @change="commitColorTemp"
          />
        </template>

        <template v-else>
          <div class="tw-row__between">
            <span class="tw-row__hint">
              <i class="tw-swatch" :style="{ background: hueSwatch }"></i>
              色相
            </span>
            <span class="tw-value">{{ hue }}°</span>
          </div>
          <input
            v-model.number="hue"
            class="tw-range tw-range--hue"
            type="range"
            min="0"
            max="359"
            step="1"
            aria-label="色相"
            :disabled="disabled || !isOn"
            :style="{ '--pct': `${(hue / 359) * 100}%` }"
            @change="commitHue"
          />
          <div class="tw-presets" role="group" aria-label="快捷颜色">
            <button
              v-for="p in COLOR_PRESETS"
              :key="p.label"
              type="button"
              class="tw-presets__dot"
              :style="{ background: p.hex }"
              :title="p.label"
              :aria-label="p.label"
              :disabled="disabled || !isOn"
              @click="applyPreset(p)"
            ></button>
          </div>
        </template>
      </div>
    </div>

    <!-- ============ 窗帘 ============ -->
    <div v-else-if="adapter === 'cover'" class="tw-insp__body">
      <div class="tw-actions tw-actions--3">
        <button type="button" class="tw-btn" :disabled="disabled" @click="run('cover-open', 'open_cover')">
          <Icon icon="mdi:arrow-up-thin" :size="16" /> 打开
        </button>
        <button type="button" class="tw-btn" :disabled="disabled" @click="run('cover-stop', 'stop_cover')">
          <Icon icon="mdi:pause" :size="15" /> 暂停
        </button>
        <button type="button" class="tw-btn" :disabled="disabled" @click="run('cover-close', 'close_cover')">
          <Icon icon="mdi:arrow-down-thin" :size="16" /> 关闭
        </button>
      </div>
      <div class="tw-row tw-row--col">
        <div class="tw-row__between">
          <span class="tw-row__label">开合位置</span>
          <span class="tw-value">{{ coverPos }}%</span>
        </div>
        <input
          v-model.number="coverPos"
          class="tw-range"
          type="range"
          min="0"
          max="100"
          step="1"
          aria-label="窗帘位置"
          :disabled="disabled"
          :style="{ '--pct': `${coverPos}%` }"
          @change="commitCover"
        />
        <div class="tw-row__hint tw-row__hint--small">0% 全闭 · 50% 半开 · 100% 全开</div>
      </div>
    </div>

    <!-- ============ 暖通 / 空调 ============ -->
    <div v-else-if="adapter === 'climate'" class="tw-insp__body">
      <div class="tw-hero">
        <div class="tw-hero__metric">
          <span class="tw-hero__big">{{ currentTempText }}</span>
          <span class="tw-hero__unit" v-if="currentTemp !== null">℃</span>
        </div>
        <div class="tw-hero__meta">
          <span class="tw-chip">{{ hvacModeLabel }}</span>
          <span class="tw-hero__sub">当前室温 / 目标 {{ targetTemp }}℃</span>
        </div>
      </div>

      <div class="tw-row tw-row--switch">
        <div>
          <div class="tw-row__label">电源</div>
          <div class="tw-row__hint">{{ isOn ? '运行中' : '已关闭' }}</div>
        </div>
        <button
          type="button"
          class="tw-switch"
          role="switch"
          :aria-checked="isOn"
          :aria-label="`${itemName} 电源`"
          :disabled="disabled"
          :class="{ 'is-on': isOn }"
          @click="togglePower"
        >
          <span class="tw-switch__dot"></span>
        </button>
      </div>

      <div class="tw-row tw-row--col">
        <div class="tw-row__between">
          <span class="tw-row__label">目标温度</span>
          <span class="tw-value">{{ targetTemp.toFixed(1) }}℃</span>
        </div>
        <input
          v-model.number="targetTemp"
          class="tw-range"
          type="range"
          min="16"
          max="30"
          step="0.5"
          aria-label="目标温度"
          :disabled="disabled"
          :style="{ '--pct': `${((targetTemp - 16) / 14) * 100}%` }"
          @change="commitTargetTemp"
        />
      </div>

      <div class="tw-row tw-row--col">
        <div class="tw-row__label">模式</div>
        <div class="tw-grid tw-grid--3" role="group" aria-label="空调模式">
          <button
            v-for="m in HV_MODES"
            :key="m.id"
            type="button"
            class="tw-seg"
            :class="{ 'is-active': currentMode === m.id }"
            :disabled="disabled"
            @click="setHvacMode(m.id)"
          >
            <Icon :icon="m.icon" :size="18" />
            <span>{{ m.label }}</span>
          </button>
        </div>
      </div>

      <div v-if="showFan" class="tw-row tw-row--col">
        <div class="tw-row__label">风速</div>
        <div class="tw-grid tw-grid--4" role="group" aria-label="风速">
          <button
            v-for="f in FAN_MODES"
            :key="f.id"
            type="button"
            class="tw-seg tw-seg--sm"
            :class="{ 'is-active': String(visual?.fanSpeed || '').toLowerCase() === f.id }"
            :disabled="disabled"
            @click="run('fan-' + f.id, 'set_fan_mode', { fan_mode: f.id })"
          >
            {{ f.label }}
          </button>
        </div>
      </div>
    </div>

    <!-- ============ 风扇 ============ -->
    <div v-else-if="adapter === 'fan'" class="tw-insp__body">
      <div class="tw-row tw-row--switch">
        <div>
          <div class="tw-row__label">开关</div>
          <div class="tw-row__hint">{{ isOn ? '运行中' : '已关闭' }}</div>
        </div>
        <button
          type="button"
          class="tw-switch"
          role="switch"
          :aria-checked="isOn"
          :aria-label="`${itemName} 开关`"
          :disabled="disabled"
          :class="{ 'is-on': isOn }"
          @click="togglePower"
        >
          <span class="tw-switch__dot"></span>
        </button>
      </div>
      <div class="tw-row tw-row--col">
        <div class="tw-row__label">风速</div>
        <div class="tw-grid tw-grid--4" role="group" aria-label="风速">
          <button
            v-for="f in FAN_MODES"
            :key="f.id"
            type="button"
            class="tw-seg tw-seg--sm"
            :class="{ 'is-active': String(visual?.fanSpeed || '').toLowerCase() === f.id }"
            :disabled="disabled"
            @click="run('fan-' + f.id, 'set_fan_mode', { fan_mode: f.id })"
          >
            {{ f.label }}
          </button>
        </div>
      </div>
    </div>

    <!-- ============ 开关 / 面板 / 插座 ============ -->
    <div v-else-if="adapter === 'switch'" class="tw-insp__body">
      <div class="tw-row tw-row--switch">
        <div>
          <div class="tw-row__label">开关</div>
          <div class="tw-row__hint">{{ stateText }}</div>
        </div>
        <button
          type="button"
          class="tw-switch"
          role="switch"
          :aria-checked="isOn"
          :aria-label="`${itemName} 开关`"
          :disabled="disabled"
          :class="{ 'is-on': isOn }"
          @click="togglePower"
        >
          <span class="tw-switch__dot"></span>
        </button>
      </div>
    </div>

    <!-- ============ 传感器 ============ -->
    <div v-else-if="adapter === 'sensor'" class="tw-insp__body">
      <div class="tw-hero">
        <div class="tw-hero__metric">
          <span class="tw-hero__big">{{ numericText }}</span>
          <span class="tw-hero__unit" v-if="unitText">{{ unitText }}</span>
        </div>
        <div class="tw-hero__meta">
          <span class="tw-chip">只读传感</span>
          <span class="tw-hero__sub">{{ stateText }}</span>
        </div>
      </div>
    </div>

    <!-- ============ 二元传感器（告警） ============ -->
    <div v-else-if="adapter === 'binary_sensor'" class="tw-insp__body">
      <div class="tw-hero" :class="{ 'is-alert': isOn }">
        <div class="tw-hero__metric">
          <span class="tw-hero__big tw-hero__big--text">{{ isOn ? '告警中' : '正常' }}</span>
        </div>
        <div class="tw-hero__meta">
          <span class="tw-chip" :class="{ 'is-danger': isOn }">{{ isOn ? '需要关注' : '无异常' }}</span>
          <span class="tw-hero__sub">{{ stateText }}</span>
        </div>
      </div>
      <p class="tw-note">二元传感器仅作状态展示，触发时 3D 场景对应点位会显示红色脉冲环。</p>
    </div>

    <!-- ============ 摄像头 ============ -->
    <div v-else-if="adapter === 'camera'" class="tw-insp__body">
      <div class="tw-cam" :class="`tw-cam--z${camZoom}`" aria-label="摄像头演示视图">
        <div class="tw-cam__grid"></div>
        <div class="tw-cam__scan"></div>
        <div class="tw-cam__badge">
          <i class="tw-cam__dot"></i> 演示视图
        </div>
        <div class="tw-cam__foot">
          <span>{{ itemName }}</span>
          <span>{{ stateText }}</span>
        </div>
      </div>
      <div class="tw-row tw-row--between">
        <span class="tw-row__hint">视野缩放</span>
        <div class="tw-tabs tw-tabs--compact" role="group" aria-label="视野缩放">
          <button
            v-for="z in [1, 2, 4]"
            :key="z"
            type="button"
            class="tw-tabs__btn"
            :class="{ 'is-active': camZoom === z }"
            @click="camZoom = z"
          >
            {{ z }}×
          </button>
        </div>
      </div>
      <p class="tw-note">当前方案未接入实时视频流，此处为演示视图；3D 场景中会显示摄像头视锥范围。</p>
    </div>

    <!-- ============ 门锁 / 其他只读 ============ -->
    <div v-else class="tw-insp__body">
      <div class="tw-hero">
        <div class="tw-hero__metric">
          <span class="tw-hero__big tw-hero__big--text">{{ stateText || (isOn ? '开启' : '关闭') }}</span>
        </div>
        <div class="tw-hero__meta">
          <span class="tw-chip">{{ adapterLabel }}</span>
          <span class="tw-hero__sub">{{ sourceText }}</span>
        </div>
      </div>
      <p v-if="adapter === 'lock'" class="tw-note">门锁状态为只读展示（安全策略：请通过原生 App 或面板解锁）。</p>
    </div>

    <div v-if="errorText" class="tw-insp__error" role="alert">
      <Icon icon="mdi:alert-outline" :size="14" /> {{ errorText }}
    </div>

    <footer class="tw-insp__foot">
      <button type="button" class="tw-icon-btn" aria-label="上一个设备" title="上一个设备 ([)" :disabled="pager.total <= 1" @click="emit('prev')">
        <Icon icon="mdi:chevron-up" :size="18" />
      </button>
      <span class="tw-insp__count">{{ pager.total > 0 ? pager.index + 1 : 0 }} / {{ pager.total }}</span>
      <button type="button" class="tw-icon-btn" aria-label="下一个设备" title="下一个设备 (])" :disabled="pager.total <= 1" @click="emit('next')">
        <Icon icon="mdi:chevron-down" :size="18" />
      </button>
      <span class="tw-insp__esc">Esc 关闭</span>
    </footer>
  </aside>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, ref, watch } from 'vue'
import { Icon } from '@iconify/vue'
import { sourceLabel } from './subsystem'

const props = defineProps<{
  item: any
  adapter: string
  floorName: string
  roomName: string
  pager: { index: number; total: number }
  send: (service: string, data?: Record<string, any>) => Promise<{ ok: boolean; message?: string }>
}>()

const emit = defineEmits<{ close: []; prev: []; next: [] }>()

const COLOR_PRESETS = [
  { label: '暖橙', hue: 32, hex: PALETTE['ff9f5a'] },
  { label: '暖白', hue: 42, saturation: 0.35, hex: PALETTE['ffe2b8'] },
  { label: '青绿', hue: 160, hex: PALETTE['4fe0b0'] },
  { label: '天蓝', hue: 205, hex: PALETTE['55b8ff'] },
  { label: '靛蓝', hue: 248, hex: PALETTE['7c7cff'] },
  { label: '玫红', hue: 320, hex: PALETTE['ff6ac2'] }
]

const HV_MODES = [
  { id: 'cool', label: '制冷', icon: 'mdi:snowflake' },
  { id: 'heat', label: '制热', icon: 'mdi:fire' },
  { id: 'auto', label: '自动', icon: 'mdi:autorenew' },
  { id: 'dry', label: '除湿', icon: 'mdi:water-off-outline' },
  { id: 'fan_only', label: '送风', icon: 'mdi:fan' },
  { id: 'off', label: '关闭', icon: 'mdi:power' }
]

const FAN_MODES = [
  { id: 'low', label: '低' },
  { id: 'medium', label: '中' },
  { id: 'high', label: '高' },
  { id: 'auto', label: '自动' }
]

const ADAPTER_ICON: Record<string, string> = {
  light: 'mdi:lightbulb-on-outline',
  cover: 'mdi:curtains',
  climate: 'mdi:air-conditioner',
  fan: 'mdi:fan',
  switch: 'mdi:toggle-switch-outline',
  camera: 'mdi:cctv',
  lock: 'mdi:lock-outline',
  sensor: 'mdi:gauge',
  binary_sensor: 'mdi:shield-alert-outline',
  media_player: 'mdi:television',
  valve: 'mdi:valve',
  scene: 'mdi:palette-outline',
  script: 'mdi:script-text-outline',
  button: 'mdi:gesture-tap-button'
}

const ADAPTER_LABEL: Record<string, string> = {
  light: '灯光',
  cover: '窗帘',
  climate: '空调',
  fan: '风扇',
  switch: '开关',
  camera: '摄像头',
  lock: '门锁',
  sensor: '传感器',
  binary_sensor: '告警传感器',
  media_player: '影音',
  valve: '阀门',
  scene: '场景',
  script: '脚本',
  button: '按钮'
}

const clamp = (v: number, lo: number, hi: number) => Math.max(lo, Math.min(hi, v))

const visual = computed<any>(() => props.item?.deviceVisual || null)
const adapter = computed(() => props.adapter || 'switch')
const adapterIcon = computed(() => ADAPTER_ICON[adapter.value] || 'mdi:devices')
const adapterLabel = computed(() => ADAPTER_LABEL[adapter.value] || '设备')
const itemName = computed(() => String(props.item?.productName || props.item?.productModel || '未命名设备'))
const sourceText = computed(() => sourceLabel(visual.value))
const stateText = computed(() => String(visual.value?.stateText || (visual.value?.on ? '开启' : '关闭')))
const unavailable = computed(() => visual.value?.available === false)
const isLocal = computed(() => visual.value?.source !== 'ha')

const isOn = computed(() => {
  const v = visual.value
  if (!v) return false
  if (adapter.value === 'cover') return Number(v.positionPct) > 0
  if (adapter.value === 'climate') return v.on !== false && String(v.hvacMode || '') !== 'off'
  return v.on === true || v.on === 1 || v.on === 'on'
})

const pending = ref<string | null>(null)
const errorText = ref('')
const disabled = computed(() => pending.value !== null || unavailable.value)

const run = async (key: string, service: string, data?: Record<string, any>) => {
  if (disabled.value) return
  pending.value = key
  errorText.value = ''
  try {
    const res = await props.send(service, data)
    if (res && res.ok === false) errorText.value = res.message || '控制下发失败'
  } catch (err: any) {
    errorText.value = err?.message || '控制下发失败'
  } finally {
    if (pending.value === key) pending.value = null
  }
}

const togglePower = () => run('toggle', isOn.value ? 'turn_off' : 'turn_on')

// ===== 灯具 =====
const brightness = ref(100)
watch(
  () => visual.value?.brightnessPct,
  (v) => {
    const n = Number(v)
    brightness.value = Number.isFinite(n) ? clamp(Math.round(n), 1, 100) : isOn.value ? 100 : 0
  },
  { immediate: true }
)
const commitBrightness = () => {
  const v = clamp(Math.round(brightness.value), 1, 100)
  brightness.value = v
  run('brightness', 'turn_on', { brightness_pct: v })
}

const colorTemp = ref(4000)
watch(
  () => visual.value?.colorTempK,
  (v) => {
    const n = Number(v)
    colorTemp.value = Number.isFinite(n) && n > 0 ? clamp(Math.round(n / 100) * 100, 2700, 6500) : 4000
  },
  { immediate: true }
)
const commitColorTemp = () => {
  colorTemp.value = clamp(Math.round(Number(colorTemp.value) / 100) * 100, 2700, 6500)
  run('temp', 'turn_on', { color_temp_kelvin: colorTemp.value })
}

const colorTab = ref<'temp' | 'color'>('temp')
watch(
  () => visual.value?.rgbHex,
  (hex) => {
    if (typeof hex === 'string' && /^#[0-9a-fA-F]{6}$/.test(hex)) colorTab.value = 'color'
  },
  { immediate: true }
)

const rgbToHue = (hex: any): number => {
  if (typeof hex !== 'string' || !/^#[0-9a-fA-F]{6}$/.test(hex)) return 28
  const r = parseInt(hex.slice(1, 3), 16) / 255
  const g = parseInt(hex.slice(3, 5), 16) / 255
  const b = parseInt(hex.slice(5, 7), 16) / 255
  const max = Math.max(r, g, b)
  const min = Math.min(r, g, b)
  if (max === min) return 0
  const d = max - min
  let h: number
  if (max === r) h = ((g - b) / d) % 6
  else if (max === g) h = (b - r) / d + 2
  else h = (r - g) / d + 4
  h *= 60
  return Math.round((h + 360) % 360)
}

const hue = ref(28)
watch(
  () => visual.value?.rgbHex,
  (hex) => {
    if (typeof hex === 'string' && /^#[0-9a-fA-F]{6}$/.test(hex)) hue.value = rgbToHue(hex)
  },
  { immediate: true }
)
const hueSwatch = computed(() => `hsl(${hue.value}, 92%, 60%)`)

const hslToRgb = (h: number, s: number, l: number): [number, number, number] => {
  const c = (1 - Math.abs(2 * l - 1)) * s
  const hp = (((h % 360) + 360) % 360) / 60
  const x = c * (1 - Math.abs((hp % 2) - 1))
  let r = 0
  let g = 0
  let b = 0
  if (hp < 1) [r, g, b] = [c, x, 0]
  else if (hp < 2) [r, g, b] = [x, c, 0]
  else if (hp < 3) [r, g, b] = [0, c, x]
  else if (hp < 4) [r, g, b] = [0, x, c]
  else if (hp < 5) [r, g, b] = [x, 0, c]
  else [r, g, b] = [c, 0, x]
  const m = l - c / 2
  return [Math.round((r + m) * 255), Math.round((g + m) * 255), Math.round((b + m) * 255)]
}

const commitHue = () => {
  const rgb = hslToRgb(Number(hue.value), 0.92, 0.58)
  run('hue', 'turn_on', { rgb_color: rgb })
}

const applyPreset = (p: { hue: number; saturation?: number; label: string }) => {
  hue.value = p.hue
  colorTab.value = 'color'
  const rgb = hslToRgb(p.hue, p.saturation ?? 0.92, 0.58)
  run('hue-' + p.hue, 'turn_on', { rgb_color: rgb })
}

// ===== 窗帘 =====
const coverPos = ref(50)
watch(
  () => visual.value?.positionPct,
  (v) => {
    const n = Number(v)
    coverPos.value = Number.isFinite(n) ? clamp(Math.round(n), 0, 100) : 50
  },
  { immediate: true }
)
const commitCover = () => {
  const v = clamp(Math.round(coverPos.value), 0, 100)
  coverPos.value = v
  run('cover-pos', 'set_cover_position', { position: v })
}

// ===== 空调 =====
const targetTemp = ref(24)
watch(
  () => visual.value?.targetTemp,
  (v) => {
    const n = Number(v)
    if (Number.isFinite(n)) targetTemp.value = clamp(n, 16, 30)
  },
  { immediate: true }
)
const currentTemp = computed<number | null>(() => {
  const n = Number(visual.value?.currentTemp)
  return Number.isFinite(n) ? n : null
})
const currentTempText = computed(() => (currentTemp.value === null ? '—' : currentTemp.value.toFixed(1)))
const hvacModeLabel = computed(() => {
  const mode = String(visual.value?.hvacMode || '').toLowerCase()
  return HV_MODES.find((m) => m.id === mode)?.label || (isOn.value ? '运行中' : '已关闭')
})
const currentMode = computed(() => {
  const mode = String(visual.value?.hvacMode || '').toLowerCase()
  if (!isOn.value) return 'off'
  return mode || 'cool'
})
const showFan = computed(() => visual.value?.fanSpeed != null || isLocal.value)
const commitTargetTemp = () => {
  const t = clamp(Math.round(Number(targetTemp.value) * 2) / 2, 16, 30)
  targetTemp.value = t
  run('temp', 'set_temperature', { temperature: t })
}
const setHvacMode = (id: string) => {
  if (id === 'off') {
    run('hvac-off', 'turn_off')
  } else {
    run('hvac-' + id, 'set_hvac_mode', { hvac_mode: id })
  }
}

// ===== 传感器 =====
const numericText = computed(() => {
  const n = Number(visual.value?.numericValue)
  return Number.isFinite(n) ? String(Math.round(n * 10) / 10) : '—'
})
const unitText = computed(() => String(visual.value?.unit || ''))

// ===== 摄像头 =====
const camZoom = ref(1)
</script>

<style scoped lang="scss">
.tw-insp {
  --tw-accent: var(--color-palette-2f7cf6);
  --tw-ink: var(--color-palette-1f2a3d);
  --tw-sub: var(--color-palette-64748b);
  --tw-line: rgba(148, 163, 184, 0.26);
  --tw-surface: rgba(255, 255, 255, 0.94);
  width: 332px;
  max-width: calc(100vw - 24px);
  max-height: calc(100vh - 190px);
  display: flex;
  flex-direction: column;
  border-radius: 20px;
  background: var(--tw-surface);
  border: 1px solid rgba(255, 255, 255, 0.7);
  box-shadow: 0 18px 46px -18px rgba(31, 42, 61, 0.32), 0 2px 8px rgba(31, 42, 61, 0.06);
  backdrop-filter: blur(14px);
  color: var(--tw-ink);
  font-size: 13px;
  overflow: hidden;

  &__head {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 14px 14px 10px;
    border-bottom: 1px solid var(--tw-line);
  }
  &__ico {
    width: 38px;
    height: 38px;
    border-radius: 12px;
    display: grid;
    place-items: center;
    background: rgba(47, 124, 246, 0.1);
    color: var(--tw-accent);
    flex-shrink: 0;
    transition: background 0.2s, color 0.2s, box-shadow 0.2s;
    &.is-on {
      background: linear-gradient(135deg, var(--color-palette-2f7cf6), var(--color-palette-5aa0ff));
      color: var(--color-palette-ffffff);
      box-shadow: 0 6px 14px -6px rgba(47, 124, 246, 0.7);
    }
  }
  &__titles {
    min-width: 0;
    flex: 1;
  }
  &__name {
    font-size: 14px;
    font-weight: 650;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  &__crumb {
    margin-top: 2px;
    font-size: 11px;
    color: var(--tw-sub);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  &__body {
    padding: 12px 14px;
    overflow-y: auto;
    display: flex;
    flex-direction: column;
    gap: 12px;
  }
  &__banner {
    margin: 10px 14px 0;
    padding: 7px 10px;
    border-radius: 10px;
    background: rgba(240, 106, 106, 0.1);
    color: var(--color-palette-c0392b);
    font-size: 12px;
    display: flex;
    align-items: center;
    gap: 6px;
  }
  &__error {
    margin: 0 14px 10px;
    padding: 7px 10px;
    border-radius: 10px;
    background: rgba(240, 106, 106, 0.1);
    color: var(--color-palette-c0392b);
    font-size: 12px;
    display: flex;
    align-items: center;
    gap: 6px;
  }
  &__foot {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 9px 14px;
    border-top: 1px solid var(--tw-line);
    background: rgba(248, 250, 253, 0.7);
  }
  &__count {
    font-size: 12px;
    font-variant-numeric: tabular-nums;
    color: var(--tw-sub);
  }
  &__esc {
    margin-left: auto;
    font-size: 11px;
    color: var(--color-palette-94a3b8);
  }
}

.tw-icon-btn {
  width: 30px;
  height: 30px;
  border-radius: 10px;
  border: none;
  background: transparent;
  color: var(--color-palette-64748b);
  display: grid;
  place-items: center;
  cursor: pointer;
  transition: background 0.16s, color 0.16s;
  &:hover:not(:disabled) {
    background: rgba(100, 116, 139, 0.1);
    color: var(--color-palette-1f2a3d);
  }
  &:disabled {
    opacity: 0.35;
    cursor: default;
  }
  &:focus-visible {
    outline: 2px solid var(--tw-accent, var(--color-palette-2f7cf6));
    outline-offset: 1px;
  }
}

.tw-row {
  display: flex;
  align-items: center;
  gap: 10px;
  &--switch {
    justify-content: space-between;
  }
  &--col {
    flex-direction: column;
    align-items: stretch;
    gap: 7px;
  }
  &--between {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
  }
  &__label {
    font-size: 13px;
    font-weight: 600;
    color: var(--color-palette-334155);
  }
  &__hint {
    font-size: 11.5px;
    color: var(--tw-sub);
    display: inline-flex;
    align-items: center;
    gap: 6px;
    &--small {
      font-size: 11px;
    }
  }
}

.tw-value {
  font-size: 12.5px;
  font-weight: 650;
  color: var(--tw-accent);
  font-variant-numeric: tabular-nums;
}

.tw-switch {
  width: 48px;
  height: 28px;
  border-radius: 999px;
  border: none;
  background: var(--color-palette-d7dee9);
  position: relative;
  cursor: pointer;
  transition: background 0.2s;
  flex-shrink: 0;
  &:disabled {
    opacity: 0.45;
    cursor: default;
  }
  &:focus-visible {
    outline: 2px solid var(--tw-accent);
    outline-offset: 2px;
  }
  &__dot {
    position: absolute;
    top: 3px;
    left: 3px;
    width: 22px;
    height: 22px;
    border-radius: 50%;
    background: var(--color-palette-ffffff);
    box-shadow: 0 2px 6px rgba(15, 23, 42, 0.24);
    transition: transform 0.2s cubic-bezier(0.34, 1.4, 0.64, 1);
  }
  &.is-on {
    background: linear-gradient(135deg, var(--color-palette-2f7cf6), var(--color-palette-5aa0ff));
    .tw-switch__dot {
      transform: translateX(20px);
    }
  }
}

.tw-range {
  --pct: 50%;
  -webkit-appearance: none;
  appearance: none;
  width: 100%;
  height: 8px;
  border-radius: 999px;
  background: linear-gradient(to right, var(--color-palette-2f7cf6) 0%, var(--color-palette-5aa0ff) var(--pct), var(--color-palette-e3e9f2) var(--pct), var(--color-palette-e3e9f2) 100%);
  outline: none;
  cursor: pointer;
  &:disabled {
    opacity: 0.45;
    cursor: default;
  }
  &::-webkit-slider-thumb {
    -webkit-appearance: none;
    width: 18px;
    height: 18px;
    border-radius: 50%;
    background: var(--color-palette-ffffff);
    border: 2px solid var(--color-palette-2f7cf6);
    box-shadow: 0 2px 6px rgba(47, 124, 246, 0.35);
    cursor: pointer;
  }
  &::-moz-range-thumb {
    width: 16px;
    height: 16px;
    border-radius: 50%;
    background: var(--color-palette-ffffff);
    border: 2px solid var(--color-palette-2f7cf6);
    cursor: pointer;
  }
  &--temp {
    background: linear-gradient(to right, var(--color-palette-ffd7a1) 0%, var(--color-palette-fff4e6) 35%, var(--color-palette-ffffff) 50%, var(--color-palette-e8f4ff) 65%, var(--color-palette-a9d3ff) 100%);
  }
  &--hue {
    background: linear-gradient(
      to right,
      var(--color-palette-ff3b30) 0%,
      var(--color-palette-ffcc00) 17%,
      var(--color-palette-34c759) 33%,
      var(--color-palette-32ade6) 50%,
      var(--color-palette-3b5bff) 67%,
      var(--color-palette-af52de) 83%,
      var(--color-palette-ff3b30) 100%
    );
  }
  &--hue::-webkit-slider-thumb,
  &--temp::-webkit-slider-thumb {
    border-color: var(--color-palette-ffffff);
    box-shadow: 0 1px 6px rgba(15, 23, 42, 0.35), 0 0 0 1.5px rgba(15, 23, 42, 0.12);
  }
}

.tw-tabs {
  display: inline-flex;
  padding: 3px;
  border-radius: 10px;
  background: var(--color-palette-eef2f8);
  gap: 2px;
  &--compact {
    border-radius: 8px;
    .tw-tabs__btn {
      padding: 3px 9px;
      font-size: 11.5px;
    }
  }
  &__btn {
    border: none;
    background: transparent;
    border-radius: 8px;
    padding: 5px 14px;
    font-size: 12px;
    font-weight: 600;
    color: var(--color-palette-64748b);
    cursor: pointer;
    transition: background 0.16s, color 0.16s, box-shadow 0.16s;
    &.is-active {
      background: var(--color-palette-ffffff);
      color: var(--tw-accent);
      box-shadow: 0 2px 6px rgba(31, 42, 61, 0.12);
    }
    &:focus-visible {
      outline: 2px solid var(--tw-accent);
      outline-offset: 1px;
    }
  }
}

.tw-swatch {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-right: 2px;
  box-shadow: 0 0 0 1.5px var(--color-palette-ffffff), 0 0 0 2.5px rgba(15, 23, 42, 0.12);
}

.tw-presets {
  display: flex;
  gap: 9px;
  padding-top: 2px;
  &__dot {
    width: 22px;
    height: 22px;
    border-radius: 50%;
    border: 2px solid var(--color-palette-ffffff);
    box-shadow: 0 1px 5px rgba(15, 23, 42, 0.25);
    cursor: pointer;
    transition: transform 0.14s;
    &:hover:not(:disabled) {
      transform: scale(1.12);
    }
    &:disabled {
      opacity: 0.4;
      cursor: default;
    }
    &:focus-visible {
      outline: 2px solid var(--tw-accent);
      outline-offset: 2px;
    }
  }
}

.tw-actions {
  display: flex;
  gap: 8px;
  &--3 > * {
    flex: 1;
  }
}

.tw-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 3px;
  height: 36px;
  padding: 0 10px;
  border-radius: 11px;
  border: 1px solid var(--tw-line);
  background: var(--color-palette-f7f9fc);
  color: var(--color-palette-334155);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s, border-color 0.16s, color 0.16s;
  &:hover:not(:disabled) {
    background: var(--color-palette-edf4ff);
    border-color: rgba(47, 124, 246, 0.4);
    color: var(--tw-accent);
  }
  &:disabled {
    opacity: 0.45;
    cursor: default;
  }
  &:focus-visible {
    outline: 2px solid var(--tw-accent);
    outline-offset: 1px;
  }
}

.tw-hero {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 14px;
  border-radius: 14px;
  background: linear-gradient(135deg, rgba(47, 124, 246, 0.08), rgba(47, 124, 246, 0.02));
  border: 1px solid rgba(47, 124, 246, 0.14);
  &.is-alert {
    background: linear-gradient(135deg, rgba(240, 106, 106, 0.12), rgba(240, 106, 106, 0.03));
    border-color: rgba(240, 106, 106, 0.28);
    .tw-hero__big {
      color: var(--color-palette-d64545);
    }
  }
  &__metric {
    display: flex;
    align-items: baseline;
    gap: 2px;
  }
  &__big {
    font-size: 32px;
    font-weight: 700;
    letter-spacing: -0.5px;
    line-height: 1;
    font-variant-numeric: tabular-nums;
    color: var(--color-palette-1f2a3d);
    &--text {
      font-size: 22px;
      letter-spacing: 0;
    }
  }
  &__unit {
    font-size: 14px;
    font-weight: 600;
    color: var(--tw-sub);
  }
  &__meta {
    display: flex;
    flex-direction: column;
    gap: 4px;
    min-width: 0;
  }
  &__sub {
    font-size: 11.5px;
    color: var(--tw-sub);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
}

.tw-chip {
  align-self: flex-start;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  color: var(--tw-accent);
  background: rgba(47, 124, 246, 0.12);
  &.is-danger {
    color: var(--color-palette-d64545);
    background: rgba(240, 106, 106, 0.16);
  }
}

.tw-grid {
  display: grid;
  gap: 6px;
  &--3 {
    grid-template-columns: repeat(3, 1fr);
  }
  &--4 {
    grid-template-columns: repeat(4, 1fr);
  }
}

.tw-seg {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  height: 50px;
  border-radius: 11px;
  border: 1px solid var(--tw-line);
  background: var(--color-palette-f7f9fc);
  color: var(--color-palette-475569);
  font-size: 11.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.16s;
  &--sm {
    height: 32px;
    font-size: 12px;
  }
  &.is-active {
    background: rgba(47, 124, 246, 0.1);
    border-color: rgba(47, 124, 246, 0.55);
    color: var(--tw-accent);
  }
  &:hover:not(:disabled):not(.is-active) {
    background: var(--color-palette-eef4ff);
  }
  &:disabled {
    opacity: 0.45;
    cursor: default;
  }
  &:focus-visible {
    outline: 2px solid var(--tw-accent);
    outline-offset: 1px;
  }
}

.tw-note {
  margin: 0;
  padding: 8px 10px;
  border-radius: 10px;
  background: rgba(100, 116, 139, 0.08);
  color: var(--color-palette-64748b);
  font-size: 11.5px;
  line-height: 1.55;
}

.tw-cam {
  position: relative;
  height: 150px;
  border-radius: 14px;
  overflow: hidden;
  background: radial-gradient(circle at 50% 40%, var(--color-palette-263349), var(--color-palette-101827) 78%);
  color: var(--color-palette-cfe3ff);
  &__grid {
    position: absolute;
    inset: 0;
    background-image: linear-gradient(rgba(255, 255, 255, 0.07) 1px, transparent 1px),
      linear-gradient(90deg, rgba(255, 255, 255, 0.07) 1px, transparent 1px);
    background-size: 24px 24px;
    transform: scale(1);
    transition: transform 0.3s;
  }
  &--z2 .tw-cam__grid {
    transform: scale(2);
  }
  &--z4 .tw-cam__grid {
    transform: scale(4);
  }
  &__scan {
    position: absolute;
    left: 0;
    right: 0;
    height: 2px;
    background: linear-gradient(to right, transparent, rgba(94, 210, 255, 0.75), transparent);
    animation: tw-scan 3.2s linear infinite;
  }
  &__badge {
    position: absolute;
    top: 9px;
    left: 9px;
    display: inline-flex;
    align-items: center;
    gap: 5px;
    padding: 3px 8px;
    border-radius: 999px;
    background: rgba(10, 16, 28, 0.55);
    font-size: 10.5px;
    font-weight: 600;
    backdrop-filter: blur(4px);
  }
  &__dot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: var(--color-palette-ff5d5d);
    box-shadow: 0 0 6px var(--color-palette-ff5d5d);
  }
  &__foot {
    position: absolute;
    left: 10px;
    right: 10px;
    bottom: 9px;
    display: flex;
    justify-content: space-between;
    font-size: 11px;
    color: rgba(207, 227, 255, 0.85);
  }
}

@keyframes tw-scan {
  0% {
    top: 12%;
    opacity: 0.2;
  }
  50% {
    opacity: 0.85;
  }
  100% {
    top: 88%;
    opacity: 0.2;
  }
}

@media (prefers-reduced-motion: reduce) {
  .tw-cam__scan {
    animation: none;
    top: 50%;
  }
}
</style>