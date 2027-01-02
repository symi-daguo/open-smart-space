<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div ref="hostRef" class="v3d" :class="`is-${theme || 'night'}`">
    <canvas ref="canvasRef" class="v3d__canvas" />
    <div v-if="showSpec" class="v3d__spec">{{ specText }}</div>
    <!--
      墙体透明度滑块：直接浮在画布右上角。
      为什么在组件内部而不是 viewer/index.vue：滑块改的只是本组件内部的材质 opacity，
      提到父级要新增 props + emit + 两处状态同步，反而更容易两份状态不一致。
      位置上避让了顶部场景条与右侧楼层切换，落在 right:74 / top:76（详见样式注释）。
      @click.stop：父级 .pv-main 的 click 会收起左侧信息栏，拖滑块不该触发它。
    -->
    <!--
      客户演示态（hideAdmin）不渲染：客户是来看效果的，不是来调参数的。
      用默认透明度即可，观感不受影响；管理端照旧可调。
    -->
    <div
      v-if="!fallbackReason && !hideAdmin"
      class="v3d__wallctl"
      @click.stop
      @mousedown.stop
      @touchstart.stop
    >
      <span class="v3d__wallctl-label">墙体</span>
      <input
        v-model.number="wallOpacity"
        class="v3d__wallctl-range"
        type="range"
        min="0.15"
        max="1"
        step="0.01"
        aria-label="墙体透明度"
        title="墙体透明度"
      />
      <span class="v3d__wallctl-val">{{ Math.round(wallOpacity * 100) }}%</span>
    </div>
    <div class="v3d__hint">{{ hintText }}</div>
    <div v-if="hoverText" class="v3d__hover" :style="hoverStyle">{{ hoverText }}</div>
    <div v-if="fallbackReason" class="v3d__fallback">
      <Icon icon="ep:warning-filled" :size="16" />
      <span>{{ fallbackReason }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
/**
 * 3D 户型舞台（three.js，按需动态 import）
 *
 * 设计前提：
 *  - 渲染 100% 在浏览器 WebGL，服务器只在 getDesignerData 返回一次 JSON，不新增常驻负载。
 *  - 所有几何都从现有 plan_* 数据程序生成，不加载外部模型/贴图，不做家具高还原。
 *  - 静止时不跑渲染循环：只在交互、数据变化、尺寸变化时合并成一帧重绘。
 *
 * 数据来源（单一数据源，避免「编辑视图和 3D 对不上」）：
 *   plan_wall    x1/y1/x2/y2 + thicknessPx + heightM → 挤出墙体
 *   wall.openings offsetRatio + widthPx + heightM + open → 门 / 窗 / 洞
 *   plan_room    rect 或 polygon + name → 地板与房间名标签
 *   plan_item    posX/posY + pointType + deviceVisual → 8 类设备示意模型与状态
 *   floorplan.furnitureJson（mm）→ 真实家具几何；没有时按房间名推断（buildFurniture）
 */
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type {
  DesignerFloorplan,
  DesignerItem,
  DesignerOpening,
  DesignerRoom,
  DesignerWall
} from '@/api/saas/plan/designer'
import { pointTypeMeta } from '../designer/constants'
import { lightGlowColor } from '../designer/deviceVisual'
import {
  buildFloorTiles,
  FLOOR_GROUT_HEX,
  FLOOR_PLANK_HEX,
  FLOOR_TILE_HEX,
  floorKindOf,
  isTexturelessPlan,
  TILE_MAX_INSTANCES
} from './interiorLook'

const props = defineProps<{
  floorplan: DesignerFloorplan | null
  rooms: DesignerRoom[]
  items: DesignerItem[]
  walls: DesignerWall[]
  theme?: 'glass' | 'cartoon' | 'cream' | 'night'
  /** 画质档：由能力分档决定。low 关抗锯齿、像素比 1.25；medium 1.5；high 2 */
  quality?: 'low' | 'medium' | 'high'
  /**
   * 客户演示态：隐藏「墙体透明度」这类调参控件
   *
   * 客户拿链接是来看效果的，右上角挂一个带百分比的滑杆只会让人以为这是没定稿的设计稿。
   * 墙体透明度本身用默认值即可（浅色主题 0.55 / 夜景 0.4），不影响观感。
   * 管理端不传这个 prop，行为完全不变。
   */
  hideAdmin?: boolean
}>()

const emit = defineEmits<{
  /** 点击了某个设备点位：把 item 与屏幕锚点交给父组件复用现有 DevicePopup */
  pick: [item: DesignerItem, anchor: { x: number; y: number }]
  /** WebGL 不可用/上下文丢失：父组件应退回 2D 平面图，不要留黑屏 */
  fallback: [reason: string]
}>()

/** 1 世界单位 = 1 张户型图的像素，墙/房间/点位坐标可原样喂进来 */
const PX_PER_M = 60
const WALL_THICKNESS_MIN = 2
const num = (v: any) => (v == null || v === '' ? 0 : Number(v))
/** 每米像素优先用楼层自己的 scaleRatio（实测一层是 119），没有才退回 60 */
const pxPerMeter = () => {
  const v = Number(props.floorplan?.scaleRatio)
  return Number.isFinite(v) && v > 0 ? v : PX_PER_M
}
const wallHeight = (w: DesignerWall) => {
  const h = Number(w.heightM)
  return (Number.isFinite(h) && h > 0 ? h : 2.8) * pxPerMeter()
}
/** 楼层净高（米）：DesignerFloorplan 接口未声明 ceilingHeight，但后端确实返回 2.8 */
const ceilingM = () => {
  const v = Number((props.floorplan as any)?.ceilingHeight)
  return Number.isFinite(v) && v > 0 ? v : 2.8
}
/**
 * 演示墙高：户型展示惯例是「切掉屋顶」的半高墙 —— 用全层高 2.8m 会把设备全挡住。
 * 但高度必须来自真实数据（层高 × 每米像素），不能像之前那样写死 16px，否则看不出是 3D。
 */
const demoWallHeight = () => Math.min(ceilingM(), 1.2) * pxPerMeter()
const specText = ref('')
/** 层高/比例尺是内部参数，对客页面默认不显示；?debug=1 时才露出来 */
const showSpec = ref(false)
/** 触屏与鼠标的操作提示不一样，粗指针设备给单指/双指说明 */
const hintText = ref('左键旋转 · 滚轮缩放 · 右键平移 · 点击设备')

/**
 * 点位类型推断：真实方案里 pointType 大多为空，但 deviceVisual.domain 齐全
 * （light/switch/cover/climate/media_player/binary_sensor），productName 也能兜底。
 * 不推断的话 35 个设备会全部画成同一根柱子 —— 这正是「斜角没有物体」的观感来源。
 */
const inferType = (item: DesignerItem): number => {
  const declared = num(item.pointType)
  if (declared) return declared
  const d = String((item.deviceVisual as any)?.domain || '')
  const n = String(item.productName || '')
  if (d === 'light' || /灯|照明|光源/.test(n)) return 1
  if (d === 'switch' && /插座|五孔/.test(n)) return 3
  if (d === 'switch') return 2
  if (d === 'cover' || /窗帘|轨道|卷帘/.test(n)) return 5
  if (d === 'climate' || /空调|新风|地暖|温控/.test(n)) return 6
  if (d.includes('sensor') || /传感器|人体|门磁|烟感|水浸/.test(n)) return 4
  if (d === 'media_player' || /面板|屏|网关|中控/.test(n)) return 7
  return 8
}

/*
 * 舞台画布背景：**跟随主题的 bg 色板**（写在 buildScene 与 applyTheme 两处）。
 *
 * 此前是「所有主题统一深色 0x0d1119」，理由是白底上发光的 emissive
 * 与地面染色对比度不到 1.2:1。现在房间地板多了覆盖片（addRoomGlow，0~0.18 提亮），
 * 浅底也能看出开关灯，所以玻璃拟态/奶油风用浅底更接近专业效果图；
 * 要大屏/暗环境切「夜景」主题即可。
 */

/** 三套渲染风格：只改材质色板与光照，不重建场景、相机保持 */
const THEMES = {
  glass: { bg: 0xeef1f7, floor: 0xe8ebf3, base: 0xb3bccd, baseTint: 0xffffff, room: 0xfbfcff, wall: 0xe6e8f0, ambient: 1.55, dir: 1.35, hemi: 0.42, label: PALETTE['1f2a44'], edge: 0x9fc4ff },
  // cartoon 与 glass 原来地板对比只有 1.005、房间 1.01，切换时只觉得"闪了一下"；
  // 改成高饱和色板并压低环境光，让明暗对比真正拉开
  cartoon: { bg: 0xeaf2ff, floor: 0xdbe8fb, base: 0xa8bee2, baseTint: 0xffffff, room: 0xffffff, wall: 0x9fc0f0, ambient: 1.55, dir: 1.25, hemi: 0.46, label: PALETTE['17407f'], edge: 0x4a86ff },
  cream: { bg: 0xfaf5ec, floor: 0xf2e9da, base: 0xcdbb9e, baseTint: 0xffffff, room: 0xfffaf1, wall: 0xe8d9c2, ambient: 1.75, dir: 1.25, hemi: 0.40, label: PALETTE['5b4632'], edge: 0xe0b98a },
  /*
   * 夜间：暗色主题下页面是 palette-0a0a0a，而画布原来是 palette-eef1f7 —— 17.5:1 的纯白板嵌在黑界面里，
   * 没有圆角没有描边，看起来像 iframe 没加载样式。这套色板只在 html.dark 下自动启用。
   *
   * wall 从 0x2b3648 提到 0x3f4d66：墙改成「白模实墙」后要能看出是一块实体，
   * 原来的深蓝灰压在 palette-0d1119 背景上，55% 不透明度时几乎和背景融成一片。
   */
  night: { bg: 0x151a24, floor: 0x1b2230, base: 0x36425a, baseTint: 0x9aa3b0, room: 0x222b3b, wall: 0x3f4d66, ambient: 1.15, dir: 0.95, hemi: 0.30, label: PALETTE['e8eef8'], edge: 0x37e0ff }
} as const
/*
 * base = 地台（没有底图时的整块地板）色，baseTint = 贴了底图时对图的压暗系数。
 *
 * 原来这两处都不跟主题：palette-787878 硬编码压暗、没底图时直接用 floor 色。
 * 实测四主题地台全是 RGB(120,120,120)，奶油底上 4.07:1 发闷；
 * B 方案（无底图）地台 palette-e8ebf3 与页面背景 palette-eef1f7 只有 1.05:1，完全融进背景看不出边界。
 * 现在 base 取「比地板深一档」的中性色，与各主题 bg 的对比都 ≥1.5:1。
 */

/*
 * 灯光增益：色板里的 ambient/dir/hemi 是给「没有 tone mapping 的 Lambert」调的。
 *
 * <p>接了 NeutralToneMapping 之后必须重新标定，但**不能按「过曝就要除 2.4」来估**：
 * 实测（1440×900，B 方案 3D 档，取画布中央 780×540 区域的平均亮度）
 *   原版 Lambert 无 toneMapping：mean 211.5 / 标准差 33.2
 *   0.42 增益（相除的直觉方案）：mean 175.9 —— 整屏暗 17%，客户会认为「变灰了」
 *   1.00 增益：mean 207.7 / 标准差 37.5（亮度几乎不变，但高光几乎全被压住，阴影很淡）
 *   0.90 增益：mean 203.5 / 标准差 39.9 ← 采用
 * 0.9 只让整体暗 4%（肉眼要与原版并排才看得出），却把画面标准差从 33 抬到 40
 * —— 明暗层次、家具轮廓和阴影才真的显出来。这就是「不许回退」和「要有质感」的交点。
 *
 * <p>**所有**设置灯强的位置都必须乘这个系数（init / setTheme / applySceneMood），
 * 否则切主题或播场景时亮度会跳。
 */
const LIGHT_GAIN = 0.9
/** 平行光阴影相机覆盖范围（世界单位 = 户型图像素）：±2200 覆盖 3000px 宽的户型 */
const SHADOW_EXTENT = 2200
/**
 * 房间提亮覆盖片的高度。
 *
 * <p>房间地面在 0.68，家具底面在 1.2。覆盖片必须同时满足：
 * ① 高于地面（否则被不透明地面挡住，开灯没有任何反馈）；
 * ② 低于家具底面起算的实体（否则加法混合会"刷"在家具立面上）。
 * 1.8 落在两者之间，且与地面留 1.1 的层差 —— 比 0.04 的抗 z-fighting 余量高一个数量级。
 */
const GLOW_Y = 1.8

const WALL_COLORS: Record<string, number> = {
  drywall: 0xe6e8f0,
  brick: 0xd9b8a5,
  concrete: 0xdcdde6,
  rc: 0xcfd1dd,
  glass: 0xcfe0f2,
  low_e: 0xbfd8ef
}

/**
 * 演示墙不透明度（白模实墙）。
 *
 * 原来是 0.26 的玻璃墙 + 0.85 不透明度的加法混合蓝色描边，观感是「霓虹玻璃盒子」：
 * 墙比里面的家具还抢眼，设备开关灯几乎被这层光墙盖掉。改成白色实体后：
 *  - 0.55：能看清室内设备/家具，墙本身也读得出「这是一面实体墙」
 *  - night 0.4：夜景色板本身暗，同不透明度会显脏
 * 用户可在画布右上角滑块里 0.15~1.0 实时调；wall.opacity 有值时以用户配置为初值。
 */
const WALL_DEMO_OPACITY = 0.55
const WALL_DEMO_OPACITY_NIGHT = 0.4
/** 没有显式 theme 时舞台就是 night 色板（见 currentTheme），墙面不透明度也按夜景档算 */
const isNightStage = () => !props.theme || props.theme === 'night'
const wallDefaultOpacity = () => (isNightStage() ? WALL_DEMO_OPACITY_NIGHT : WALL_DEMO_OPACITY)

/** 墙体透明度（滑块 v-model）。改动时只遍历墙体材质改 opacity，不重建场景 */
const wallOpacity = ref(wallDefaultOpacity())
/** 所有墙体共享材质 / 各自的材质，统一登记在这里供滑块批量改 opacity */
const wallMats: any[] = []

/**
 * 墙竖向渐变 alphaMap：顶部略透、底部实。
 *
 * 注意：alphaMap 取纹理的绿通道，所以只能用灰度色标，
 * 写 rgba(...,alpha) 是空操作（G 恒 255 = 完全实心）。
 * 原来 0.55→1 的落差是给「玻璃墙」做的，配 0.26 不透明度时像一层雾。
 * 改成实墙后落差压到 0.88→1，只保留一点点上淡下浓，否则墙会重新变成玻璃。
 * 生成一次复用。
 */
// 说明：THREE 在本文件是动态 import 的 any 变量，不能当类型命名空间，故用 any
let _wallAlphaMap: any = null
const getWallAlphaMap = () => {
  if (_wallAlphaMap) return _wallAlphaMap
  const c = document.createElement('canvas')
  c.width = 4; c.height = 256
  const g = c.getContext('2d')!
  const grad = g.createLinearGradient(0, 0, 0, 256)
  /*
   * three 的 alphaMap 取 green 通道，不读 rgba 的 alpha！
   * 原来写 rgba(255,255,255,0.88) → G 恒 255 → 整张图 alpha 恒为 1，注释里的「上淡下浓」根本不存在。
   * 必须用灰度值让 G 通道真正变化：224/255≈0.88（上），255（下）。
   */
  grad.addColorStop(0, 'rgb(224,224,224)')
  grad.addColorStop(1, 'rgb(255,255,255)')
  g.fillStyle = grad
  g.fillRect(0, 0, 4, 256)
  _wallAlphaMap = new THREE.CanvasTexture(c)
  return _wallAlphaMap
}
/** 墙描边材质引用：setTheme 统一改色；dispose/场景重建时清空，避免旧引用累积 */
const edgeMats: any[] = []
/**
 * 踢脚线 / 墙顶压线材质。
 *
 * <p>它们是**不透明**的完成面（踢脚线在现实里就是一块实体板），
 * 所以不能塞进 wallMats（那组会被透明度滑块改 opacity，踢脚线跟着变半透明就假了）。
 * 单独登记只为切主题时跟着墙色重算：深色踢脚线 = 墙色 ×0.66，压线 = 墙色向白插值。
 */
const trimMats: { mat: any; dark: boolean; custom: boolean }[] = []

const hostRef = ref<HTMLElement>()
const canvasRef = ref<HTMLCanvasElement>()
const fallbackReason = ref('')
const hoverText = ref('')
const hoverStyle = ref<Record<string, string>>({})

let THREE: any = null
let renderer: any = null
let scene: any = null
let camera: any = null
let raycaster: any = null
let pointer: any = null
let observer: ResizeObserver | null = null
let rafId = 0
let rafPending = false
let disposed = false
/**
 * 场景内容容器。
 *
 * 灯光（Ambient/Directional/Hemisphere）留在 scene 上，所有「户型内容」（地台、房间、
 * 墙、家具、设备、标签）挂到 contentGroup 下 —— 这样首帧「浮起」动画只改这一个 group 的
 * scale/position.y，不用逐个物体算起始值。切楼层重建时也只清它的子节点，灯光不受影响。
 */
let contentGroup: any = null
/** 内容加入统一入口：构建函数都走这里，避免直接 scene.add 把物体漏在 group 外 */
const addContent = (obj: any) => {
  ;(contentGroup || scene)?.add(obj)
}

/*
 * 状态补间：只在状态变化后跑 400ms，跑完把 rAF 取消掉。
 *
 * 为什么不是常驻渲染循环：本组件的红线是「静止 0 rAF」，原来直接赋值虽然硬跳，
 * 但至少静止不耗电。这里用的是一个**会自己结束**的短时循环 —— 所有补间都到达
 * 目标值后 `tweenRaf` 归零，静止时和原来完全一样。
 * 补间进行中又来了新状态时，不排队：以当前插值出来的值作为新起点重设目标，
 * 视觉上不会出现「先跑完旧的再跑新的」那种迟滞。
 */
let tweenRaf = 0
const tweenMap = new Map<
  string,
  | { kind: 'n'; cur: number; from: number; to: number; t0: number; dur: number; write: (v: number) => void }
  | { kind: 'c'; cur: any; from: any; to: any; t0: number; dur: number; write: (c: any) => void }
>()
const TWEEN_MS = 400
/** 正在进行「开灯脉冲」的设备 id：同一设备不叠加第二条脉冲，避免两段补间抢同一个 ring */
const pulsing = new Set<string>()
const easeOutCubic = (t: number) => 1 - Math.pow(1 - t, 3)

/**
 * 系统「减少动态效果」。
 *
 * 命中 prefers-reduced-motion: reduce 时，所有新动效的**时长置 0**（直接到终态），
 * 而不是把 640ms 缩到 200ms —— 缩时长对前庭敏感用户依然是位移。
 * 判定放在 motionDur() 里按需读取：用户中途改系统设置也能立刻生效。
 */
const reduceMotion = () => {
  try {
    return typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches
  } catch {
    return false
  }
}
/** 动效时长：正常返回 ms，reduce 时返回 0（补间基建见 0 时长会直接写终态，不起 rAF） */
const motionDur = (ms: number) => (reduceMotion() ? 0 : ms)

/** 三档视角切换 640ms / 首帧进场 720ms / 开灯脉冲 600ms */
const PRESET_MS = 640
const INTRO_MS = 720
const PULSE_MS = 600

/** 相机球坐标 + 平移偏移（右键平移改的是 lookAt 目标） */
let theta = -Math.PI / 4
let phi = Math.PI * 0.36
let zoom = 1
let panX = 0
let panZ = 0
let drag: { x: number; y: number; button: number; moved: number } | null = null
let lastHoverAt = 0
let hoveredId: any = null

/** 场景资源：卸载时逐个释放，避免来回进出页面显存持续上涨 */
const disposables: any[] = []
/** 可被 Raycaster 命中的 mesh（只放设备与房间，不放地板/墙） */
const pickables: any[] = []
/** 材质引用：切换风格时只改颜色，不重建几何 */
const themed: {
  mat: any
  key: 'floor' | 'base' | 'room' | 'wall'
  /** 墙体专用：用户自定义过颜色时切主题不覆盖 */
  custom?: boolean
}[] = []
/** 设备模型：按 id 索引，hover/状态变化时改 emissive 与缩放 */
const deviceNodes = new Map<
  string,
  { group: any; glow: any[]; baseScale: number; ring: any; spot?: any; halo?: any; curtain?: any; airflow?: any }
>()
/**
 * 设备上一次同步时的「是否点亮」（on && 亮度 > 0）。
 *
 * 开灯脉冲只在 off → on（含亮度 0 → >0）的边沿触发，所以必须记住上一帧状态。
 * 只存布尔：脉冲不需要知道旧亮度是多少，存对象反而多一份内存。
 * 第一次同步（表里没有该 id）只写基线、不播脉冲 —— 否则每次进页面 40 个已开灯的
 * 设备会集体闪一下，看起来像加载错误。
 */
const prevLit = new Map<string, boolean>()
/** 房间地板材质：灯色/色温变化时给地板叠一层低强度染色（零逐帧成本） */
const roomFloorMats = new Map<string, any>()
/**
 * 房间提亮覆盖片材质（MeshBasicMaterial，加法混合）。
 *
 * 为什么必须有这一层：房间地板用的是半透明 Lambert（opacity 0.15）+ emissive 染色，
 * emissive 在地板这种「几乎透明」的材质上抬不动亮度；而家具是 Lambert，靠环境光，
 * 没有逐房间的实时光源就永远不会变。覆盖片是唯一零光源成本就能「把这块地方提亮」的手段：
 * 开灯 → opacity 0~0.40；全关 → 0。几何直接复用房间地板那一份，不额外建几何。
 */
const roomGlowMats = new Map<string, any>()
let hemiLight: any = null

const track = <T,>(x: T): T => {
  disposables.push(x)
  return x
}

/* ============ 合批（drawcall 控制）============
 *
 * 改造前单方案实测 381 个 mesh / 506 次 drawcall（含阴影 pass）：
 *   墙体 227（每段墙 = 面板 + 踢脚 + 压顶 + 描边）、家具零件 138、房间地面 16。
 * 这些件都是静态、同材质、不同变换 —— 天然适合「烘焙变换后合成一个 Mesh」。
 *
 * 合批后的拾取行为不变：墙面板/踢脚/压顶/家具零件本来就不在 pickables 里
 * （pickables 只收 buildDevice 的节点、门扇、窗玻璃，见 :863 / :940 / :1319）。
 * 门扇与窗玻璃**逐个保留**：它们要拾取、要按 open 状态摆角。
 */
let BU: any = null

/**
 * 把一组已烘焙世界变换的几何合成一个（失败返回 null，调用方退回逐块建 Mesh）。
 */
const mergeGeos = (geos: any[]): any => {
  if (!BU || !geos.length) return null
  try {
    return BU.mergeGeometries(geos, false)
  } catch {
    return null
  }
}

/**
 * 按材质把「几何（已烘焙世界变换）」合成一个 Mesh。
 *
 * <p>合并失败（属性不一致 / BufferGeometryUtils 没加载上）时退回逐块建 Mesh：
 * 宁可多几次 drawcall，也不能少画东西。
 */
const mergeBatches = (
  buckets: Map<any, any[]>,
  opts: { castShadow?: boolean; receiveShadow?: boolean; line?: boolean } = {}
) => {
  const build = (geo: any, mat: any) => {
    if (opts.line) {
      const l = new THREE.LineSegments(geo, mat)
      l.raycast = () => {}
      l.userData.noPick = true
      return l
    }
    const m = new THREE.Mesh(geo, mat)
    m.castShadow = !!opts.castShadow
    m.receiveShadow = opts.receiveShadow !== false
    m.raycast = () => {}
    m.userData.noPick = true
    return m
  }
  for (const [mat, geos] of buckets) {
    if (!geos.length) continue
    const merged = mergeGeos(geos)
    if (!merged) {
      for (const g of geos) addContent(build(track(g), mat))
      continue
    }
    geos.forEach((g: any) => g.dispose())
    addContent(build(track(merged), mat))
  }
  buckets.clear()
}

/** 墙体/踢脚/压顶/描边的累加桶：材质 → 已烘焙变换的几何 */
const wallBatches = new Map<any, any[]>()
const edgeBatches = new Map<any, any[]>()
/** 材质缓存：同色同粗糙度的墙只建一次材质（33 面墙原来 33 个材质） */
let wallMatCache = new Map<string, any>()
let trimMatCache = new Map<string, any>()
let edgeMatCache = new Map<string, any>()
/** 门框/窗框等辅助材质缓存（同色的框共用一个材质才能同批合并） */
let auxMatCache = new Map<string, any>()
const auxMat = (color: number, roughness: number, metalness = 0) => {
  const key = `${color}|${roughness}|${metalness}`
  let m = auxMatCache.get(key)
  if (!m) {
    m = track(new THREE.MeshStandardMaterial({ color, roughness, metalness, flatShading: true }))
    auxMatCache.set(key, m)
  }
  return m
}

/**
 * 把一个节点下的静态 Mesh 烘进合批桶，`userData.keep` 标记的节点整体保留。
 *
 * <p>用法：墙 group 下 99% 是静态件（面板/踢脚/压顶/门楣/窗框），
 * 只有门扇 pivot 与窗玻璃要留（拾取 + 按 open 摆角）。保留下来的 pivot 内部
 * 的窗框依然会被烘走 —— 所以递归时要带上父矩阵，不能只处理一层。
 */
const flattenStatic = (root: any, map: Map<any, any[]>, m0: any = null) => {
  root.updateMatrix()
  const base = m0 ? new THREE.Matrix4().multiplyMatrices(m0, root.matrix) : root.matrix.clone()
  for (const c of [...root.children]) {
    if (c.userData?.keep) {
      if (c.isGroup) flattenStatic(c, map, base)
      continue
    }
    if (c.isGroup) {
      flattenStatic(c, map, base)
      continue
    }
    if (!c.isMesh) continue
    c.updateMatrix()
    // 必须 clone：窗框的 4 根料共用一份 geometry，直接 applyMatrix4 会被叠加变换 4 次
    const g = c.geometry.clone()
    g.applyMatrix4(new THREE.Matrix4().multiplyMatrices(base, c.matrix))
    const arr = map.get(c.material)
    if (arr) arr.push(g)
    else map.set(c.material, [g])
    c.parent?.remove(c)
  }
}

const dispose = () => {
  disposed = true
  cancelAnimationFrame(rafId)
  // 补间也必须停：否则卸载后回调还在写已释放的材质
  if (tweenRaf) cancelAnimationFrame(tweenRaf)
  tweenRaf = 0
  tweenMap.clear()
  // 脉冲登记表也要清：否则同名 id 在下次挂载时会被误判为「脉冲还在跑」而永远不再播
  pulsing.clear()
  observer?.disconnect()
  observer = null
  disposables.forEach((d) => {
    try {
      d.dispose?.()
    } catch {}
  })
  disposables.length = 0
  pickables.length = 0
  themed.length = 0
  edgeMats.length = 0
  wallMats.length = 0
  trimMats.length = 0
  roomGlowMats.clear()
  deviceNodes.clear()
  roomFloorMats.clear()
  prevLit.clear()
  // 家具合批材质已被 dispose，下次挂载必须重建（否则拿到已释放的材质）
  furnMats = null
  if (renderer) {
    try {
      // 只 dispose 不丢上下文：每次进 3D 泄漏一个 WebGL context，iPad 进出几次就掉上下文
      renderer.forceContextLoss?.()
    } catch {}
    try {
      renderer.dispose()
    } catch {}
    renderer = null
  }
  scene = null
  camera = null
  contentGroup = null
}

/** 合并成一帧重绘：静止时完全不占 CPU/GPU */
const requestRender = () => {
  if (disposed || rafPending || !renderer || !scene || !camera) return
  rafPending = true
  rafId = requestAnimationFrame(() => {
    rafPending = false
    if (!disposed && renderer && scene && camera) {
      /*
       * 阴影贴图是「按需重算」的：autoUpdate=false 时 three 只在 needsUpdate 为 true 的
       * 那一帧重画 shadow map。本组件静止时不跑 rAF，所以必须在每个真正要画的帧打上标记，
       * 否则场景变化（切灯/换家具）后阴影会永远停在第一次构建时的样子。
       */
      if (renderer.shadowMap.enabled) renderer.shadowMap.needsUpdate = true
      renderer.render(scene, camera)
    }
  })
}

const stopTweens = () => {
  if (tweenRaf) cancelAnimationFrame(tweenRaf)
  tweenRaf = 0
  tweenMap.clear()
  pulsing.clear()
}

/**
 * 相机补间的全部 key。
 *
 * 两类命名空间都在这里：视角预设用 `cam-theta/cam-phi/cam-panx/cam-panz/cam-zoom`，
 * 聚焦房间（focusRoom）历史用法是 `cam:xxx`。两套补间都写同一组模块级变量，
 * 同时跑会互相覆盖（谁后写谁生效），所以切换入口先整体取消一次。
 */
const CAMERA_TWEEN_KEYS = [
  'cam-theta',
  'cam-phi',
  'cam-panx',
  'cam-panz',
  'cam-zoom',
  'cam:panX',
  'cam:panZ',
  'cam:zoom'
]
const stopCameraTweens = () => {
  for (const k of CAMERA_TWEEN_KEYS) tweenMap.delete(k)
}

/**
 * 批量改墙体透明度。
 *
 * 只写 opacity 字段 + 重绘一帧：不重建几何、不重建材质、不动墙体结构，
 * 所以拖动滑块时是连续的（60fps 级别的重绘），不会出现重建场景那种闪一下。
 */
const applyWallOpacity = (v: number) => {
  const o = Math.min(1, Math.max(0.15, Number.isFinite(v) ? v : WALL_DEMO_OPACITY))
  for (const m of wallMats) m.opacity = o
  requestRender()
}

/** 短时补间循环：所有补间都到位后自己取消，静止 rAF 回到 0 */
const startTweenLoop = () => {
  if (tweenRaf || disposed) return
  const step = () => {
    tweenRaf = 0
    if (disposed) {
      tweenMap.clear()
      return
    }
    const now = performance.now()
    let running = false
    for (const [key, tw] of tweenMap) {
      const k = Math.min(1, (now - tw.t0) / tw.dur)
      const e = easeOutCubic(k)
      if (tw.kind === 'c') {
        tw.cur.copy(tw.from).lerp(tw.to, e)
        tw.write(tw.cur)
      } else {
        tw.cur = tw.from + (tw.to - tw.from) * e
        tw.write(tw.cur)
      }
      if (k >= 1) tweenMap.delete(key)
      else running = true
    }
    requestRender()
    if (running) tweenRaf = requestAnimationFrame(step)
  }
  tweenRaf = requestAnimationFrame(step)
}

/** 数值补间。current 只在没有进行中的补间时作为起点；target 非法则忽略 */
const tweenNumber = (
  key: string,
  current: number,
  target: number,
  write: (v: number) => void,
  dur = TWEEN_MS
) => {
  if (disposed || !Number.isFinite(target)) return
  const prev = tweenMap.get(key)
  const from = prev && prev.kind === 'n' ? prev.cur : current
  // 已经到位：直接写一次，不启动循环（静止就该是 0 rAF）
  if (Math.abs(from - target) < 1e-4) {
    if (prev) tweenMap.delete(key)
    write(target)
    return
  }
  // reduced-motion / 显式 0 时长：直接到终态，同样不起循环
  if (!Number.isFinite(dur) || dur <= 0) {
    if (prev) tweenMap.delete(key)
    write(target)
    return
  }
  tweenMap.set(key, { kind: 'n', cur: from, from, to: target, t0: performance.now(), dur, write })
  startTweenLoop()
}

/** 颜色补间：用 Color.lerp 在 RGB 空间插值，避免灯色直接跳变 */
const tweenColor = (key: string, currentHex: number, targetHex: number, write: (c: any) => void, dur = TWEEN_MS) => {
  if (disposed || !THREE) return
  const prev = tweenMap.get(key)
  const from = prev && prev.kind === 'c' ? prev.cur.clone() : new THREE.Color(currentHex)
  const to = new THREE.Color(targetHex)
  if (from.equals(to)) {
    if (prev) tweenMap.delete(key)
    write(to)
    return
  }
  if (!Number.isFinite(dur) || dur <= 0) {
    if (prev) tweenMap.delete(key)
    write(to)
    return
  }
  tweenMap.set(key, { kind: 'c', cur: from.clone(), from, to, t0: performance.now(), dur, write })
  startTweenLoop()
}

const supportsWebGL = () => {
  let gl: any = null
  try {
    const c = document.createElement('canvas')
    gl = window.WebGLRenderingContext ? c.getContext('webgl2') || c.getContext('webgl') : null
    return !!gl
  } catch {
    return false
  } finally {
    // 探测用的 context 必须主动回收，否则每调一次就永久占一个 WebGL 上下文
    try {
      gl?.getExtension('WEBGL_lose_context')?.loseContext()
    } catch {}
  }
}

const prefersDark = () =>
  typeof document !== 'undefined' && document.documentElement.classList.contains('dark')
  /*
   * 未指定主题时走 night（大屏/暗环境的默认观感），
   * 用户显式选了风格才用对应色板；背景跟着色板的 bg 走，不再固定深色。
   */
  const currentTheme = () => {
    if (!props.theme) return THEMES.night
    return (THEMES as any)[props.theme] || THEMES.night
  }

/** 房间名标签：CanvasTexture Sprite，不依赖额外 renderer 或字体文件 */
const makeLabel = (text: string, areaSqm?: number | null) => {
  if (!text) return null
  const cv = document.createElement('canvas')
  cv.width = 320
  cv.height = 72
  const g = cv.getContext('2d')!
  // 不用白色底（会把 3D 画面切成一块块贴纸），改用与右下角 HUD 一致的深色玻璃，
  // 风格统一且文字在浅色地板/家具上照样读得清。
  g.beginPath()
  if (typeof (g as any).roundRect === 'function') {
    ;(g as any).roundRect(4, 4, 312, 64, 16)
  } else {
    g.rect(4, 4, 312, 64)
  }
  g.fillStyle = 'rgba(20,28,44,0.74)'
  g.fill()
  g.lineWidth = 2
  g.strokeStyle = 'rgba(255,255,255,0.18)'
  g.stroke()
  /*
   * 字号自适应：12 个汉字 × 34px = 408px，而胶囊可用宽只有 284px，
   * 原来直接 slice(0,12) 会裁字（实测 ≥9 字就开始溢出），改成量宽度收字号。
   */
  const label = text.slice(0, 12)
  g.textAlign = 'center'
  g.textBaseline = 'middle'
  g.fillStyle = PALETTE['e8eef8']
  let fs = 34
  g.font = `bold ${fs}px "PingFang SC", "Microsoft YaHei", sans-serif`
  while (fs > 16 && g.measureText(label).width > 284) {
    fs -= 2
    g.font = `bold ${fs}px "PingFang SC", "Microsoft YaHei", sans-serif`
  }
  g.fillText(label, 160, 37)
  const tex = track(new THREE.CanvasTexture(cv))
  /*
   * depthTest 改 true：原来 false 会让远端房间名浮在近端墙体/设备之上，空间关系是反的。
   * depthWrite 保持 false，避免 Sprite 写深度导致后面的物体闪烁。
   */
  const mat = track(new THREE.SpriteMaterial({ map: tex, transparent: true, depthTest: true, depthWrite: false }))
  const sprite = new THREE.Sprite(mat)
  // 尺寸按房间面积限幅：固定 230 世界单位 ÷ 119 px/m ≈ 1.93m，比一扇 1.8m 的门还宽，
  // 2m 宽的卫生间会被标签铺满。按面积开方缩放，并夹在 120–230。
  const a = Number(areaSqm)
  const size = Number.isFinite(a) && a > 0 ? Math.min(230, Math.max(120, Math.sqrt(a) * 40)) : 190
  sprite.scale.set(size, (size * 52) / 230, 1)
  sprite.renderOrder = 1
  return sprite
}

const colorOf = (v: any, fallback = 0x8a8a9e) => {
  if (typeof v === 'number') return v
  const s = String(v || '').replace('#', '')
  const n = parseInt(s, 16)
  return Number.isFinite(n) && s.length >= 6 ? n : fallback
}

/**
 * 一段墙 + 它上面的门窗。
 * 用 Group 把局部坐标对齐到墙方向（局部 x = 沿墙长度），这样开洞只需要切区间，
 * 不需要为每个物体重复算世界旋转。
 */
const buildWall = (wall: DesignerWall, cx: number, cy: number) => {
  const x1 = num(wall.x1)
  const y1 = num(wall.y1)
  const x2 = num(wall.x2)
  const y2 = num(wall.y2)
  const len = Math.hypot(x2 - x1, y2 - y1)
  if (len < 1) return

  /*
   * 有墙的方案也必须和「无墙兜底」用同一个演示墙高。
   * 实测：真实层高 2.8m × 119 px/m = 333 单位，而相机仰角只有 25°，
   * 一面 333 高的墙会遮住 333/tan25° ≈ 714 单位的进深 —— 整间房（地板/家具/设备）全被埋掉。
   * demoWallHeight() 本来就是为这个存在（1.2m 切顶），两条路径必须统一。
   */
  const H = Math.min(wallHeight(wall), demoWallHeight())
  const T = Math.max(WALL_THICKNESS_MIN, num(wall.thicknessPx) || 8)
  const baseColor = colorOf((wall.color || '').trim() || WALL_COLORS[wall.material || 'drywall'], 0xe6e8f0)
  /*
   * 墙体不透明度优先级：墙自己的配置 > 全局滑块值。
   *
   * <p>注意这里保留了历史行为：**墙没配 opacity 时首屏是全不透明（1.0）**，
   * 而不是滑块上显示的 0.55 —— 后者只要切一次主题（setTheme 会调 applyWallOpacity）
   * 就会生效，于是同一份数据有「首屏实墙 / 切主题后玻璃墙」两种外观。
   * 这是 0.2.55 已上线、用户确认过的首屏观感，本次不动（改动只有一行，
   * 把 `hasDeclaredOpacity ? declaredOpacity : 1` 换成 `wallOpacity.value` 即可切到玻璃墙，
   * 但会引入「隔着墙看到家具虚影」的观感，需要产品确认后再改）。
   */
  const declaredOpacity = Number(wall.opacity)
  const hasDeclaredOpacity = Number.isFinite(declaredOpacity) && declaredOpacity > 0

  const group = new THREE.Group()
  group.position.set((x1 + x2) / 2 - cx, 0, (y1 + y2) / 2 - cy)
  group.rotation.y = -Math.atan2(y2 - y1, x2 - x1)
  /*
   * 这个 group 现在只承载门扇 / 窗扇（要拾取、要按 open 摆角）。
   * 墙面板 / 踢脚 / 压顶 / 描边**不进 group**，而是把「group 矩阵 × 局部矩阵」烘进几何，
   * 最后按材质合成一个 Mesh —— 33 面墙 227 个 mesh 因此只剩 2~3 次 drawcall。
   */
  addContent(group)
  group.updateMatrix()

  /*
   * 墙体材质按「颜色 + 不透明度」缓存。
   * 设计器导入的墙没有 per-wall color，33 面墙其实是同一个材质，
   * 原来建了 33 个 —— 透明物体每个材质都要单独排序，成本翻倍。
   */
  const wallKey = `${baseColor}|${hasDeclaredOpacity ? declaredOpacity : 'auto'}`
  let wallMat = wallMatCache.get(wallKey)
  if (!wallMat) {
    wallMat = track(
      new THREE.MeshStandardMaterial({
        color: baseColor,
        // 没有 flatShading，正交光下墙面就是均匀一片，看不出高度
        flatShading: true,
        // 乳胶漆墙面：高粗糙度、无金属感。0.9 才不会出现塑料反光
        roughness: 0.9,
        metalness: 0,
        transparent: true,
        /*
         * 白模实墙：用户真的配了 wall.opacity 就用它当初值（尊重自定义），
         * 否则用当前滑块值（默认浅色 0.55 / night 0.4），之后由右上角滑块统一接管。
         */
        opacity: hasDeclaredOpacity ? declaredOpacity : 1,
        depthWrite: false, // ★核心：墙不写深度，室内家具不再被墙挡住
        side: THREE.DoubleSide,
        alphaMap: getWallAlphaMap() // 竖向渐变：上略淡下实（共享纹理，勿每面墙 track）
      })
    )
    wallMatCache.set(wallKey, wallMat)
    wallMats.push(wallMat)
    /*
     * custom 标记「用户真的自定义过墙色」。
     *
     * setTheme 里原本靠 `base != null` 判断是否保留自定义色，但 base 一旦存了色值，
     * 切主题时墙体就永远跳过 —— 切回玻璃主题也不会恢复，砖墙色一直留着。
     * 所以把「是否自定义」和「原始色」拆成两个字段。
     */
    themed.push({ mat: wallMat, key: 'wall', custom: !!String(wall.color ?? '').trim() })
  }

  /*
   * 墙面完成面：踢脚线 90mm + 墙顶压线 50mm。
   *
   * <p>为什么必须有：只有一块半透明墙板时，墙和地面的交线是一条干净的数学线，
   * 这是「白模」最典型的特征 —— 真实房间里这里永远有一条 8~10cm 的踢脚线。
   * 加了它之后，斜角下的进深感和「这是装修过的房子」立刻成立，成本只有每段墙两个盒子。
   *
   * <p>不透明：踢脚线是实体板材，跟着墙体 opacity 变半透明会露出后面的地面，反而假。
   * 颜色跟着墙色走（暗 34% / 亮 42%），切主题时由 setTheme 重算。
   */
  const trimCustom = !!String(wall.color ?? '').trim()
  const makeTrim = (dark: boolean) => {
    const c = new THREE.Color(baseColor)
    if (dark) c.multiplyScalar(0.66)
    else c.lerp(new THREE.Color(0xffffff), 0.42)
    const key = `${c.getHex()}|${dark}`
    let mat = trimMatCache.get(key)
    if (!mat) {
      mat = track(new THREE.MeshStandardMaterial({ color: c.getHex(), roughness: 0.78, metalness: 0 }))
      trimMatCache.set(key, mat)
      // custom 只影响「切主题时要不要重算颜色」，同色的墙判定一致
      trimMats.push({ mat, dark, custom: trimCustom })
    }
    return mat
  }
  const baseboardMat = makeTrim(true)
  const corniceMat = makeTrim(false)
  const BASE_H = Math.max(2, 0.09 * pxPerMeter())
  const CORNICE_H = Math.max(1.5, 0.05 * pxPerMeter())

  /**
   * 把一块几何按「墙 group 矩阵 × 局部平移」烘进合批桶。
   *
   * <p>为什么烘矩阵而不是保留层级：合并后的 Mesh 只有一个矩阵，
   * 33 面墙各自的位置/转角必须写进顶点。盒子只有 24 个顶点，代价可以忽略。
   */
  const bake = (map: Map<any, any[]>, mat: any, geo: any, px: number, py: number, pz: number) => {
    const local = new THREE.Matrix4().makeTranslation(px, py, pz)
    geo.applyMatrix4(new THREE.Matrix4().multiplyMatrices(group.matrix, local))
    const arr = map.get(mat)
    if (arr) arr.push(geo)
    else map.set(mat, [geo])
  }

  /** 生成局部 x 从 a 到 b、竖向从 y0 到 y1 的一段墙 */
  const addSeg = (a: number, b: number, y0: number, y1: number) => {
    if (b - a < 1 || y1 - y0 < 1) return
    const geo = track(new THREE.BoxGeometry(b - a, y1 - y0, T))
    const px = (a + b) / 2 - len / 2
    // 描边必须在变换前从原始盒子取，否则 EdgesGeometry 取到的是已平移的顶点，再烘一次会双位移
    const edgeGeo = track(new THREE.EdgesGeometry(geo))
    bake(wallBatches, wallMat, geo, px, (y0 + y1) / 2, 0)

    /*
     * 踢脚线只加在落地段（y0≈0）：门洞上方那段悬空的墙下面不该有踢脚线。
     * 压线只加在顶到切顶高度的段（y1≈H）：窗上/门上的小段墙不该各压一条线。
     * 用「同一段墙同一个盒子」而不是整面墙一条：墙是分段建的，整条会横穿门窗洞。
     */
    if (y0 < 0.6) {
      const bbGeo = track(new THREE.BoxGeometry(b - a, BASE_H, T + 2))
      bake(wallBatches, baseboardMat, bbGeo, px, BASE_H / 2, 0)
    }
    if (y1 > H - 0.6) {
      const crGeo = track(new THREE.BoxGeometry(b - a, CORNICE_H, T + 2))
      bake(wallBatches, corniceMat, crGeo, px, H - CORNICE_H / 2, 0)
    }

    // 墙硬边描边：降为 0.5 后是「轮廓线」，不再是盖过一切的霓虹光墙
    // 描边材质按颜色缓存：33 面墙原来 40 多个 LineBasicMaterial，逐材质 draw
    const edgeColor = (THEMES as any)[props.theme || 'glass']?.edge ?? 0x9fc4ff
    const edgeKey = String(edgeColor)
    let edgeMat = edgeMatCache.get(edgeKey)
    if (!edgeMat) {
      edgeMat = track(
        new THREE.LineBasicMaterial({
          color: edgeColor,
          transparent: true,
          opacity: 0.5,
          blending: THREE.AdditiveBlending,
          depthWrite: false
        })
      )
      edgeMatCache.set(edgeKey, edgeMat)
      edgeMats.push(edgeMat)
    }
    bake(edgeBatches, edgeMat, edgeGeo, px, (y0 + y1) / 2, 0)
  }
  const openings = [...(wall.openings || [])].sort((p, q) => num(p.offsetRatio) - num(q.offsetRatio))
  let cursor = 0
  for (const op of openings) {
    const center = Math.min(len, Math.max(0, num(op.offsetRatio) * len))
    const half = Math.min(len / 2, (num(op.widthPx) || 60) / 2)
    const a = Math.max(0, center - half)
    const b = Math.min(len, center + half)
    if (b <= a) continue
    if (a > cursor) addSeg(cursor, a, 0, H)

    const type = num(op.openingType)
    // 必须用 pxPerMeter()：墙体按楼层 scaleRatio（实测 119）算，门窗写死 60 会让 2.1m 的门只剩墙高 38%
    const opH = (Number(op.heightM) > 0 ? Number(op.heightM) : 2.1) * pxPerMeter()
    /*
     * 演示墙被切顶到 1.2m（见上面 H 的注释），门必须跟着一起夹。
     * 否则 opH=2.1m×119=249.9 比墙高 142.8 还高 107，门扇整块戳出墙外、门楣悬空。
     * 留 8% 给门楣，斜角下还能看出「这是门不是洞」。
     */
    const opHc = Math.min(opH, H * 0.92)
    if (type === 1) {
      // 门：地面到门顶留空，上方过梁保留；门扇按 open 摆开
      addSeg(a, b, opHc, H)
      buildDoor(group, op, a, b, len, T, opHc)
    } else if (type === 2) {
      // 窗：留窗台 + 窗楣，中间嵌玻璃
      const sill = H * 0.3 // 原来的 min(H*0.55, H*0.3) 恒等于 H*0.3，是死代码
      const top = Math.min(H, sill + opH)
      addSeg(a, b, 0, sill)
      addSeg(a, b, top, H)
      buildWindow(group, op, a, b, len, T, sill, top)
    }
    // type 3 洞：整段留空
    cursor = b
  }
  if (cursor < len) addSeg(cursor, len, 0, H)
  /*
   * 门楣 / 门扇框 / 窗框全部烘进 wallBatches（同色框合并成 1 次 drawcall）。
   * 保留：门扇 pivot（要按 open 摆角 + 拾取叶子）、窗玻璃（拾取）。
   */
  flattenStatic(group, wallBatches)
}

/** 门框 + 可按开合摆动的门扇 */
const buildDoor = (group: any, op: DesignerOpening, a: number, b: number, len: number, T: number, opH: number) => {
  const frameMat = auxMat(0x8d6e63, 0.7)
  const frameGeo = track(new THREE.BoxGeometry(b - a, 6, Math.max(3, T + 2)))
  const lintel = new THREE.Mesh(frameGeo, frameMat)
  lintel.position.set((a + b) / 2 - len / 2, opH, 0)
  group.add(lintel)

  const pivot = new THREE.Group()
  /*
   * 门扇**逐个保留**，不合批：
   * ① 要拾取（点一下说「门已开/门已关」）、② pivot 要按 open 状态摆角。
   * 一樘门 1 次 drawcall，单户 5~8 樘，成本可接受 —— 省下来的那 7 次从别处补
   * （房间提亮覆盖片 8 → 1，见 flushRoomGlow）。
   */
  pivot.position.set(a - len / 2, 0, 0)
  group.add(pivot)
  const leafGeo = track(new THREE.BoxGeometry(b - a - 3, opH - 4, Math.max(2, T * 0.5)))
  // 材质共用（auxMat 按色缓存）：8 樘门 1 个材质，但仍是 8 个 Mesh = 8 次 drawcall
  const leaf = new THREE.Mesh(leafGeo, auxMat(0xb98a6d, 0.66))
  leaf.position.set((b - a - 3) / 2, (opH - 4) / 2, 0)
  pivot.add(leaf)
  // open 时向外摆 78°，不是简单消失 —— 现场能看出「这门开着」
  pivot.rotation.y = op.open ? -1.36 : 0
  // keep：flattenStatic 会递归进 pivot，不标记就会被当静态件烘进墙体合批（拾取随即失效）
  leaf.userData.keep = true
  // 门扇也可点：把状态文案挂上去
  leaf.userData.openingText = op.stateText || (op.open ? '门已开' : '门已关')
  pickables.push(leaf)
}

/**
 * 窗框 + 半透明玻璃
 *
 * 和门一样用 pivot 挂窗扇，按 `op.open` 绕 Y 轴开一条缝（-0.9 rad ≈ 52°，
 * 门是 78°，窗只开一半多，符合「内开窗」的观感）。
 * 窗扇加了四边细框 + 竖中梃，才有厚度感 —— 原来只有一张平面 + 一根横条，
 * 斜角下看着像贴纸。
 */
const buildWindow = (
  group: any,
  op: DesignerOpening,
  a: number,
  b: number,
  len: number,
  T: number,
  sill: number,
  top: number
) => {
  const frameMat = auxMat(0xd7dfea, 0.5, 0.05)
  const glassMat = track(
    new THREE.MeshStandardMaterial({
      color: 0xcfe6f6,
      roughness: 0.06,
      metalness: 0,
      transparent: true,
      opacity: 0.34,
      side: THREE.DoubleSide
    })
  )
  const w = b - a
  const h = top - sill
  const midY = (sill + top) / 2
  const depth = Math.max(3, T * 0.6)
  const barT = 4

  // 铰链放在窗洞左端，窗扇局部坐标从 0 开始，旋转才不会绕着房间中心转
  const pivot = new THREE.Group()
  // 玻璃要拾取、窗扇要按 open 摆角 —— 保留；框料会被 flattenStatic 递归烘走
  pivot.userData.keep = true
  pivot.position.set(a - len / 2, 0, T / 2 + 1)
  group.add(pivot)

  const glassGeo = track(new THREE.PlaneGeometry(Math.max(2, w - barT * 2), Math.max(2, h - barT * 2)))
  const glass = new THREE.Mesh(glassGeo, glassMat)
  glass.userData.keep = true
  glass.position.set(w / 2, midY, 0)
  pivot.add(glass)

  // 四边窗框（几何复用两侧 / 上下各一份）
  const sideGeo = track(new THREE.BoxGeometry(barT, h, depth))
  const topGeo = track(new THREE.BoxGeometry(w, barT, depth))
  const left = new THREE.Mesh(sideGeo, frameMat)
  left.position.set(barT / 2, midY, 0)
  pivot.add(left)
  const right = new THREE.Mesh(sideGeo, frameMat)
  right.position.set(w - barT / 2, midY, 0)
  pivot.add(right)
  const head = new THREE.Mesh(topGeo, frameMat)
  head.position.set(w / 2, top - barT / 2, 0)
  pivot.add(head)
  const sillBar = new THREE.Mesh(topGeo, frameMat)
  sillBar.position.set(w / 2, sill + barT / 2, 0)
  pivot.add(sillBar)
  // 竖中梃：十字窗框的竖线，横线由 head 与 sillBar 之间的一条补上
  const mullionGeo = track(new THREE.BoxGeometry(3, h, depth))
  const mullion = new THREE.Mesh(mullionGeo, frameMat)
  mullion.position.set(w / 2, midY, 0)
  pivot.add(mullion)
  const crossGeo = track(new THREE.BoxGeometry(w, 3, depth))
  const cross = new THREE.Mesh(crossGeo, frameMat)
  cross.position.set(w / 2, midY, 0)
  pivot.add(cross)

  // open 时向内开一条缝；关闭时完全贴合墙洞
  pivot.rotation.y = op.open ? -0.9 : 0

  glass.userData.openingText = op.stateText || '窗'
  pickables.push(glass)
}

/**
 * 窗帘开合度：0 = 全关（帘片铺满），100 = 全开（收拢到两侧）。
 * positionPct 缺失时才退回 on 的两态语义。
 */
const curtainPos = (v: any, on: boolean) => {
  const rawPct = v?.positionPct
  // 注意用 == null：Number(null) === 0 会把「没报开合度」错当成全关
  if (rawPct == null) return on ? 100 : 0
  const n = Number(rawPct)
  if (!Number.isFinite(n)) return on ? 100 : 0
  return Math.min(100, Math.max(0, n))
}

/** 帘片基准宽度（全关时的单片宽度）。开合只改 scale.x 与位置，不重建几何 */
const CURTAIN_BASE_W = 12

/** 全关时三片帘布的中心位置：三片无缝拼成 -18~18 一整幅（帘杆 ±22） */
const CURTAIN_X_CLOSED = [-12, 0, 12]
/** 全开时三片收拢到左侧墙垛，前后错开 1 个单位避免共面 z-fighting */
const CURTAIN_X_OPEN = [-19, -16, -13]

/**
 * 按开合度摆帘片。
 *
 * <p>positionPct：0 = 全关（帘布铺满整面墙），100 = 全开（收拢到一侧）。
 * scale.x 在 0.05~1 之间线性映射，位置从「居中铺满」插值到「贴一侧」——
 * 只改这两个属性，几何一次建好，所以状态变化是纯补间，不重建场景。
 */
const applyCurtain = (curtain: any, pos: number) => {
  const p = Math.min(100, Math.max(0, Number(pos) || 0)) / 100
  const sx = 0.05 + (1 - p) * 0.95
  curtain.panels.forEach((panel: any, i: number) => {
    panel.scale.x = sx
    panel.position.x = CURTAIN_X_CLOSED[i] * (1 - p) + CURTAIN_X_OPEN[i] * p
    // 全开时叠在一起：按索引后退，既不出穿模也不会闪烁
    panel.position.z = -i * 1.1 * p
  })
  curtain.pos = pos
}

/** 风速系数：低 0.55 / 中 0.8 / 高 1（未知按中档）。直接乘到气流薄片的不透明度上 */
const airflowFactor = (fanSpeed: any) => {
  const s = String(fanSpeed || '').toLowerCase()
  if (/low|silent|quiet|min/.test(s)) return 0.55
  if (/high|strong|turbo|max/.test(s)) return 1
  return 0.8
}

/** 空调是否在送风：auto / dry 也是「开着」，off 与空值不算 */
const isAirflowActive = (mode: string) => /^(cool|heat|fan|fan_only|auto|dry)$/.test(mode)

/**
 * 送风颜色按模式区分：制冷偏冷蓝、制热偏暖橙、自动跟主题色走。
 * 和 2D 侧「模式色」保持同一套语义，切模式时能一眼看出。
 */
const airflowColor = (mode: any) => {
  const m = String(mode || '').toLowerCase()
  if (m === 'cool') return 0x8ec5ff
  if (m === 'heat') return 0xffa06a
  if (m === 'auto') return (THEMES as any)[props.theme || 'night']?.edge ?? 0x37e0ff
  if (m === 'fan' || m === 'fan_only') return 0xa8d8b9
  return 0xbfc8d8
}

/**
 * 灯光视觉的三个基准值（P1-8）
 *
 * <p>改动前实测：灯模型吸顶盘 30 世界单位 + 球 r=10，地面光圈 opacity 0.16 / 半径 46，
 * 1920 下整屋只看到 2–3 个约 8px 的灰白点，播「观影」后 3D 画面毫无变化。
 *
 * <p>三处数值必须只有这一份定义：buildDevice（首次构建）和 syncDeviceStates（补间）
 * 都从这里取，否则改一处漏一处，就会出现「刚播场景亮一下、下一次又暗回去」。
 */
/*
 * 场景驱动的整屋明暗系数。
 *
 * 为什么需要：家具光斑/房间提亮是局部的（会客只亮客厅，占全画面约 5%），
 * 实测「全屋关闭 vs 会客」在 3D 里平均亮度差只有 0.72 —— 客户会以为点了没反应。
 * 用亮灯比例调环境光，让整屋明暗跟着场景走，是全画面级别的信号。
 *
 * 只在播过场景后偏离 1.0；首帧与未播场景时保持基准，不改变默认观感。
 */
const MOOD_DARK = 0.32   // 全灭：环境光压到 32%，整屋明显暗下来
const MOOD_BRIGHT = 1.18 // 全亮：略高于基准，避免过曝
let scenePlayed = false  // 是否播过场景（避免首帧就压暗）

const GLOW_MAX = 1.6      // 开灯 emissiveIntensity 上限：亮度 100% 时到 1.6
const GLOW_ON_MIN = 0.6   // 开灯 emissiveIntensity 下限：亮度 0% 也有 0.6，和关灯 0.02 拉开 30 倍
const GLOW_OFF = 0.02     // 关灯残余强度：只留一点点镜面余辉，肉眼看就是灭的
const SPOT_BASE = 0.5     // 地面光圈满亮不透明度
const SPOT_RADIUS = 85    // 地面光圈半径
const HALO_R = 38         // 灯具光晕球半径：发光球直径 20 的 1.9 倍
/** 光晕不透明度系数：开灯 opacity = 0.32 × 强度（0.19~0.51），关灯 0 */
const HALO_OPACITY = 0.32

/**
 * 灯发光强度：开灯时把 brightnessPct 线性映射到 0.6~1.6，关灯只留 0.02 余辉。
 *
 * <p>原来的映射是 `max(0.55, min(2.2, pct/100))` —— 亮度 80% 才 0.8，
 * 而 MeshLambert 的 emissive 在 ambient 1.15 的环境里被环境光压住，
 * 实测场景切换（开灯/关灯）时画面平均亮度几乎不变，只有相机在动。
 * 抬到 0.6~1.6 并保持「亮度越低越暗」的单调关系，才看得出调光。
 *
 * <p>buildDevice（首帧）与 syncDeviceStates（补间目标）共用这一处定义，
 * 否则会出现「刚播场景亮一下、下一次又暗回去」。
 */
/**
 * 亮度百分比取值。
 *
 * <p>`Number(null) === 0` 是这里最容易踩的坑：非调光灯后端不报 brightnessPct（null），
 * 直接 Number() 会被当成「亮度 0」—— 灯开了却最暗、地面也不染色。
 * 缺失/非法一律按满亮 100，与 2D 侧 lightIntensity 的语义一致。
 */
const brightnessPctOf = (v: any): number => {
  const raw = v?.brightnessPct
  if (raw == null) return 100
  const n = Number(raw)
  if (!Number.isFinite(n)) return 100
  return Math.min(100, Math.max(0, n))
}

const glowStrengthOf = (on: boolean, brightness: number) => {
  if (!on) return GLOW_OFF
  // 不支持调光的灯不报 brightnessPct：按满亮算（和 2D 侧 lightIntensity 的语义一致）
  const pct = Number.isFinite(brightness) ? brightness : 100
  const t = Math.min(100, Math.max(0, pct)) / 100
  return GLOW_ON_MIN + t * (GLOW_MAX - GLOW_ON_MIN)
}

/** 暖光/冷光判定：色温 < 4000K 或没有色温信息时按暖白算（光晕略大一点） */
const isWarmLight = (v: any) => {
  const k = Number(v?.colorTempK)
  if (Number.isFinite(k) && k > 0) return k < 4000
  return true
}

/**
 * 光晕半径系数：亮度越高越大，暖光再大一点（暖色扩散感更强）。
 * 关灯缩到 0.6，配合 opacity 归零，残余那点雾不会在灭灯后还撑着一个大球。
 */
const haloScaleOf = (strength: number, warm: boolean, on: boolean) => {
  if (!on) return 0.6
  const t = Math.min(1, Math.max(0, (strength - GLOW_ON_MIN) / (GLOW_MAX - GLOW_ON_MIN)))
  return 0.78 + 0.34 * t + (warm ? 0.06 : 0)
}

/*
 * 地面/房间染色：只用两个端点色 + 线性插值，色调必须和真实色温对得上。
 *  - < 3500K 暖橙 0xff9a3c
 *  - > 5000K 冷白蓝 0x9dc4ff
 *  - 中间按 3500→5000 线性插值
 *
 * 原来只有「< 4000 暖 / > 4000 冷」两档且阈值卡在 4000，
 * 2700K 和 3900K 的房间染色一模一样，色温旋钮转了看不出差别。
 */
const WASH_WARM = 0xff9a3c
const WASH_COOL = 0x9dc4ff
const washColorFor = (kelvin: number) => {
  const k = Number.isFinite(kelvin) && kelvin > 0 ? kelvin : 4000
  const t = Math.min(1, Math.max(0, (k - 3500) / (5000 - 3500)))
  if (!THREE) return t < 0.5 ? WASH_WARM : WASH_COOL
  const c = new THREE.Color(WASH_WARM).lerp(new THREE.Color(WASH_COOL), t)
  return c.getHex()
}
/**
 * 染色强度上限：浅色主题 0.8 / 夜间 0.28（夜景地板本来就暗，同强度会糊成一片）。
 * 没有显式 theme 时舞台就是 night 色板（见 currentTheme），也必须按夜景档算。
 */
const washCap = () => (!props.theme || props.theme === 'night' || prefersDark() ? 0.28 : 0.8)

/**
 * 按 pointType 生成 8 类可辨识的示意物体。
 * 全部是程序化低模体块，不加载任何外部模型 —— 与「展示状态而非还原家具」的定位一致。
 */
const buildDevice = (item: DesignerItem, cx: number, cy: number) => {
  const v: any = item.deviceVisual || {}
  const on = Boolean(v.on)
  const rgb = v.rgbHex ? colorOf(v.rgbHex, 0xffd48a) : 0xffd48a
  const meta = pointTypeMeta(item.pointType)
  const typeColor = colorOf(meta.color, 0x8a8a9e)
  const glowColor = on ? rgb : typeColor
  const glowStrength = glowStrengthOf(on, brightnessPctOf(v))

  const g = new THREE.Group()
  g.position.set(num(item.posX) - cx, 2, num(item.posY) - cy)
  addContent(g)
  const glow: any[] = []
  let spot: any = null
  let halo: any = null
  let curtain: any = null
  let airflow: any = null

  const solid = (color: number, emissive = 0) =>
    track(
      new THREE.MeshStandardMaterial({
        color,
        emissive,
        // 发光强度沿用原来的 0.02~1.6 标定；Standard 的 emissive 与 Lambert 语义一致，
        // 但因为接了 NeutralToneMapping，高光会被压回来，不会像原来那样糊成白点
        emissiveIntensity: emissive ? glowStrength : 0,
        roughness: 0.52,
        metalness: 0.04,
        flatShading: true
      })
    )
  const add = (geo: any, mat: any, x = 0, y = 0, z = 0) => {
    const m = new THREE.Mesh(track(geo), mat)
    m.position.set(x, y, z)
    // 设备只接收阴影不投影：20 单位的小物件在 1024 阴影图上只有 5 个像素，
    // 投出来是一团模糊的脏影子，收益远小于「家具投在墙面/桌面上的真实阴影」
    m.receiveShadow = true
    g.add(m)
    return m
  }

  const type = inferType(item)
  if (type === 1) {
    // 灯：吸顶盘 + 发光球
    add(new THREE.CylinderGeometry(13, 15, 4, 16), solid(0xd8dde8), 0, 44)
    const bulb = add(new THREE.SphereGeometry(10, 16, 12), solid(glowColor, glowColor), 0, 38)
    glow.push(bulb)
    // 地面光斑：发光球在 1360px 画布里只有约 10px，开关灯几乎看不出。
    // 平铺在地板上的一圈柔光才是「灯亮了」最直观的信号，零逐帧成本。
    const spotMat = track(new THREE.MeshBasicMaterial({
      // 首帧强度必须与 syncDeviceStates 的目标公式一致，否则第一次播场景会先跳一下
      color: glowColor,
      transparent: true,
      opacity: on ? SPOT_BASE * (0.55 + 0.45 * Math.min(1, glowStrength / GLOW_MAX)) : 0,
      depthWrite: false,
      side: THREE.DoubleSide
    }))
    // 注意：这里不能写 `const spot`，否则只赋值给块级局部变量，deviceNodes 里存的还是 null，
    // 播场景时 syncDeviceStates 完全改不到这圈光斑（原来就踩了这个坑）。
    spot = add(new THREE.CircleGeometry(SPOT_RADIUS, 24), spotMat, 0, -0.85, 0)
    spot.rotation.x = -Math.PI / 2
    spot.renderOrder = 2
    /*
     * 光晕：发光球本身就 10 个世界单位，暗色背景上开灯只是「一个小白点」。
     * 加一层自发光球（AdditiveBlending，不受灯光影响）把整片区域提亮，
     * 开灯时给 0.25×strength 的不透明度（0.15~0.4）、关灯归零 —— 静态材质 + 补间，
     * 没有常驻 rAF。raycast 置空、且不进 pickables：点灯不能点到这团雾。
     * 半径跟着亮度/色温走（暖光略大），用 scale 补间，不重建几何。
     */
    halo = add(
      new THREE.SphereGeometry(HALO_R, 16, 12),
      track(new THREE.MeshBasicMaterial({
        color: glowColor, transparent: true, opacity: on ? HALO_OPACITY * glowStrength : 0,
        depthWrite: false, blending: THREE.AdditiveBlending
      })),
      0, 38
    )
    halo.raycast = () => {} // 铁律：光晕不参与拾取
    halo.userData.noPick = true
    halo.renderOrder = 1
    halo.scale.setScalar(haloScaleOf(glowStrength, isWarmLight(v), on))
  } else if (type === 2) {
    // 开关：墙面板 + 指示灯
    add(new THREE.BoxGeometry(18, 26, 6), solid(0xf4f6fb), 0, 25)
    const dot = add(new THREE.BoxGeometry(10, 5, 2), solid(glowColor, glowColor), 0, 28, 4)
    glow.push(dot)
  } else if (type === 3) {
    // 插座：面板 + 两个孔
    add(new THREE.BoxGeometry(20, 20, 6), solid(0xf4f6fb), 0, 18)
    add(new THREE.BoxGeometry(3, 6, 1), solid(0x9aa3b5), -4, 18, 4)
    add(new THREE.BoxGeometry(3, 6, 1), solid(0x9aa3b5), 4, 18, 4)
  } else if (type === 4) {
    // 传感器：底座 + 顶球
    add(new THREE.CylinderGeometry(9, 11, 8, 12), solid(0xe6e9f2), 0, 8)
    const tip = add(new THREE.SphereGeometry(7, 12, 10), solid(glowColor, glowColor), 0, 17)
    glow.push(tip)
  } else if (type === 5) {
    // 窗帘：杆 + 三片帘布（宽度/位置按 positionPct 渐进开合，见 applyCurtain）
    // 帘杆加长到 44（±22）：全关时帘布铺到 ±18，杆短了帘布会「挂在杆外」
    add(new THREE.CylinderGeometry(2, 2, 44, 8), solid(0x9aa3b5), 0, 34)
    const panels: any[] = []
    for (let i = -1; i <= 1; i++) {
      // 几何按「全关最宽」建一次，之后只改 scale.x / position —— 状态变化不用重建场景
      const c = add(new THREE.BoxGeometry(CURTAIN_BASE_W, 28, 3), solid(i === 0 ? glowColor : 0xb9a7e8), 0, 20)
      panels.push(c)
      if (i === 0) glow.push(c)
    }
    curtain = { panels, pos: 0 }
    applyCurtain(curtain, curtainPos(v, on))
  } else if (type === 6) {
    // 空调：横条机身 + 出风口 + 送风气流
    add(new THREE.BoxGeometry(36, 12, 12), solid(0xf4f6fb), 0, 38)
    const vent = add(new THREE.BoxGeometry(30, 2, 2), solid(glowColor, glowColor), 0, 31, 6)
    glow.push(vent)
    /*
     * 送风气流：3 片半透明薄片，**几何常驻、只用 opacity 表达状态**。
     *
     * 为什么不用逐帧动画：项目红线是「静止 0 rAF」，空调开着时如果没有其他交互，
     * 常驻 rAF 会让 3D 视图一直烧电 —— 这跟 2D 侧用 CSS 动画的代价完全不同
     * （CSS 动画走合成线程，JS 循环会抢主线程）。所以选静态分层：
     * 三片薄片在出风口下方垂直错开（0 / -3.6 / -7.2）并逐层变淡、变宽，
     * 静态看就有「一层层吹下去」的层次，风速改不透明度就有强弱差别。
     *
     * 关空调时不 hidden 也不删：opacity 补间到 0。visible 切换会让几何突然出现/消失，
     * 状态抖动时（HA 上报 on/off 跳变）画面会一顿一顿。
     */
    const airGroup = new THREE.Group()
    airGroup.position.set(0, 30, 7)
    airGroup.userData.noPick = true // 气流是「雾」，不给拾取（整组跳过后面的 pickables 收集）
    airGroup.raycast = () => {}
    g.add(airGroup)
    const airLines: any[] = []
    for (let i = 0; i < 3; i++) {
      const mat = track(
        new THREE.MeshBasicMaterial({
          color: 0xbfc8d8,
          transparent: true,
          opacity: 0,
          depthWrite: false,
          side: THREE.DoubleSide
        })
      )
      // 越往下越宽、越淡：一片一片铺开才像扩散的气流，不是三根平行的棍子
      const plane = new THREE.Mesh(track(new THREE.PlaneGeometry(24 + i * 6, 3.2)), mat)
      plane.position.set(0, -i * 3.6, i * 1.2)
      // 绕 X 轴前倾：气流从风口往房间中央斜着落
      plane.rotation.x = -0.32
      plane.raycast = () => {} // 铁律：气流不参与拾取
      plane.userData.noPick = true
      plane.userData.baseOpacity = 0.42 - i * 0.11
      airGroup.add(plane)
      airLines.push(plane)
    }
    airflow = { group: airGroup, lines: airLines }
    // 首次建场景就要是「当前状态」：状态同步只在 itemsSig 变化时跑，不等它
    const mode0 = String(v.hvacMode || '').toLowerCase()
    const active0 = on && v.available !== false && isAirflowActive(mode0)
    const fan0 = airflowFactor(v.fanSpeed)
    airLines.forEach((line: any) => {
      line.material.color.setHex(airflowColor(mode0))
      line.material.opacity = active0 ? line.userData.baseOpacity * fan0 : 0
    })
  } else if (type === 7) {
    // 面板：竖屏
    add(new THREE.BoxGeometry(24, 32, 5), solid(0x3a4256), 0, 28)
    const screen = add(new THREE.PlaneGeometry(20, 26), solid(glowColor, glowColor), 0, 28, 3)
    glow.push(screen)
  } else {
    // 其他：圆柱底座
    add(new THREE.CylinderGeometry(10, 10, 6, 16), solid(0xe2e6f0), 0, 6)
    const cap = add(new THREE.CylinderGeometry(6, 6, 10, 12), solid(glowColor, glowColor), 0, 14)
    glow.push(cap)
  }

  /*
   * 状态环常驻创建、靠 visible 切换 —— 原来只在 on 时创建，导致状态变化后无法热更新，
   * 必须重建整个场景才能反映「开/关」。
   * 加粗加大 + 更深的青绿：原 1.6 管径在默认缩放下只有约 2.8 CSS px，且 palette-0fa99a 对地板
   * 对比度仅 2.44:1（非文本要求 3:1），几乎看不见。
   */
  const ringGeo = track(new THREE.TorusGeometry(24, 2.6, 8, 32))
  /*
   * transparent: true 只为「开灯脉冲」服务（见 pulseGlowRing）：
   * 扩散瞬间要把 opacity 压到 0.55，非透明材质写 opacity 是无效的。
   * 静止时 opacity 恒为 1，观感与原来的不透明环一致；环贴地、深度测试照常，
   * 不会因为透明排序盖到设备模型上。
   */
  const ringMat = track(new THREE.MeshBasicMaterial({ color: 0x07756b, transparent: true, opacity: 1 }))
  const ring = new THREE.Mesh(ringGeo, ringMat)
  ring.rotation.x = -Math.PI / 2
  ring.position.y = 1.2
  ring.visible = on
  g.add(ring)

  g.userData.itemId = item.id
  g.userData.label =
    (item.productName || meta.label) +
    (v.stateText ? ` · ${v.stateText}` : on ? ' · 已开启' : v.available === false ? ' · 离线' : '') +
    (v.available === false ? '（离线）' : '')
  g.children.forEach((c: any) => {
    c.userData.itemId = item.id
    // 光晕是「雾」，不是模型：进 pickables 会让点灯命中一大团不可见的球
    if (c.userData.noPick) return
    pickables.push(c)
  })
  // 每个发光体记住自己的基准强度：hover 退出时要还原成这个值，不能写死 0.8
  glow.forEach((m: any) => {
    m.userData.baseGlow = glowStrength
  })
  deviceNodes.set(String(item.id), { group: g, glow, baseScale: 1, ring, spot, halo, curtain, airflow })
  /*
   * 点亮基线在建场景时就写好：否则「进页面后第一次开灯」会因为 prevLit 里没有这条
   * 记录而被当成首次同步、不播脉冲。建场景时写入当前状态，第一次同步就不会有边沿。
   */
  prevLit.set(String(item.id), on && brightnessPctOf(v) > 0)
}

/**
 * 程序化家具库：不加载任何外部模型/贴图，全部用基本几何体拼低模示意物件。
 * 数据里没有家具字段，所以按房间名推断类型、按房间矩形尺寸摆放；
 * 换主题只改材质色板，不重建家具。所有几何/材质进 disposables 统一释放。
 */
const FURNITURE_PALETTE = {
  wood: 0xc2a07c,
  woodDark: 0x96734f,
  fabric: 0x8fa2c4,
  fabricWarm: 0xd6c2ae,
  appliance: 0xeef1f6,
  metal: 0x98a2b3,
  screen: 0x1e2a3b,
  ceramic: 0xf7f9fc,
  green: 0x6fa88a
}

/** 在 group 里加一个盒体（尺寸为世界单位，x/y/z 为相对房间中心的偏移） */
const furnitureBox = (
  group: any, mat: any, w: number, h: number, d: number, x: number, y: number, z: number
) => {
  const geo = track(new THREE.BoxGeometry(w, h, d))
  const m = new THREE.Mesh(geo, mat)
  m.position.set(x, y, z)
  m.castShadow = true
  m.receiveShadow = true
  group.add(m)
  return m
}

const buildFurniture = (room: DesignerRoom, cx: number, cy: number, wallH: number) => {
  const w = num(room.rectW)
  const h = num(room.rectH)
  if (w <= 0 || h <= 0) return
  const name = String(room.name || '')
  const x0 = num(room.rectX) - cx
  const z0 = num(room.rectY) - cy
  // 家具按比例缩放，但最高不超过墙高的 0.62，免得越过切顶墙
  const unit = Math.min(w, h)
  const K = Math.min(1, Math.max(0.45, unit / 420))
  const cap = Math.min(wallH * 0.62, 92 * K)
  const P = FURNITURE_PALETTE
  // 与 buildFurnitureFromData 同一套 PBR 口径：布艺 0.9、木质 0.7、家电 0.35
  const std = (c: number, r = 0.7) =>
    track(new THREE.MeshStandardMaterial({ color: c, roughness: r, metalness: 0, flatShading: true }))
  const mats = {
    wood: std(P.wood),
    woodDark: std(P.woodDark, 0.75),
    fabric: std(P.fabric, 0.92),
    fabricWarm: std(P.fabricWarm, 0.92),
    appliance: std(P.appliance, 0.35),
    metal: std(P.metal, 0.3),
    screen: track(new THREE.MeshStandardMaterial({ color: P.screen, roughness: 0.25, metalness: 0.2 })),
    ceramic: std(P.ceramic, 0.3),
    green: std(P.green, 0.85)
  }
  const g = new THREE.Group()
  g.position.set(x0 + w / 2, 1, z0 + h / 2)
  addContent(g)
  const put = (m: any, a: number, b: number, c: number, px: number, py: number, pz: number) =>
    furnitureBox(g, m, a * K, b, c * K, px * K, py, pz * K)
  // 统一高度因子：所有家具按 cap 归一
  const H = (r: number) => cap * r
  const bed = () => {
    put(mats.wood, 150, H(0.28), 200, -w * 0.16 / K, H(0.14), -h * 0.06 / K)   // 床架
    put(mats.fabricWarm, 140, H(0.12), 185, -w * 0.16 / K, H(0.34), -h * 0.06 / K) // 床垫
    put(mats.fabric, 145, H(0.10), 42, -w * 0.16 / K, H(0.40), -h * 0.28 / K)   // 枕头
    put(mats.woodDark, 46, H(0.30), 34, -w * 0.44 / K, H(0.15), -h * 0.06 / K)   // 床头柜
  }
  const wardrobe = () => put(mats.wood, 52, H(0.95), 130, w * 0.36 / K, H(0.475), -h * 0.18 / K)
  const sofa = () => {
    put(mats.fabric, 180, H(0.32), 72, 0, H(0.16), h * 0.24 / K)
    put(mats.fabric, 180, H(0.34), 18, 0, H(0.42), h * 0.36 / K)
    put(mats.wood, 70, H(0.14), 52, -w * 0.22 / K, H(0.07), -h * 0.02 / K)       // 茶几
  }
  const tv = () => {
    put(mats.woodDark, 160, H(0.30), 42, 0, H(0.15), -h * 0.34 / K)               // 电视柜
    put(mats.screen, 130, H(0.62), 8, 0, H(0.72), -h * 0.36 / K)                  // 电视屏
    put(mats.metal, 16, H(0.18), 8, 0, H(0.36), -h * 0.36 / K)
  }
  const dining = () => {
    put(mats.wood, 150, H(0.30), 100, 0, H(0.38), 0)
    put(mats.woodDark, 10, H(0.36), 10, -w * 0.2 / K, H(0.18), 0)
    for (const [dx, dz] of [[-0.26, -0.14], [0.26, -0.14], [-0.26, 0.14], [0.26, 0.14]]) {
      put(mats.fabric, 34, H(0.30), 34, w * dx / K, H(0.15), h * dz / K)
    }
  }
  const kitchen = () => {
    put(mats.appliance, 60, H(0.85), 66, -w * 0.3 / K, H(0.425), -h * 0.3 / K)   // 冰箱
    put(mats.wood, 170, H(0.42), 46, w * 0.14 / K, H(0.21), -h * 0.34 / K)        // 橱柜
    put(mats.metal, 170, H(0.04), 48, w * 0.14 / K, H(0.44), -h * 0.34 / K)
  }
  const study = () => {
    put(mats.wood, 140, H(0.30), 64, 0, H(0.36), h * 0.1 / K)
    put(mats.woodDark, 46, H(0.90), 34, -w * 0.36 / K, H(0.45), -h * 0.24 / K)   // 书柜
    put(mats.fabric, 40, H(0.30), 40, w * 0.24 / K, H(0.15), h * 0.28 / K)
  }
  const bath = () => {
    put(mats.ceramic, 44, H(0.36), 60, -w * 0.24 / K, H(0.18), -h * 0.16 / K)
    put(mats.ceramic, 62, H(0.28), 42, w * 0.16 / K, H(0.34), -h * 0.24 / K)
    put(mats.appliance, 54, H(0.62), 54, w * 0.3 / K, H(0.31), h * 0.2 / K)      // 洗衣机
  }

  if (/主卧|次卧|卧|客房/.test(name)) { bed(); wardrobe() }
  else if (/客厅|起居|影视/.test(name)) { sofa(); tv() }
  else if (/餐厅|饭厅/.test(name)) dining()
  else if (/厨房/.test(name)) kitchen()
  else if (/书房|办公/.test(name)) study()
  else if (/卫生|浴室|洗手|卫浴/.test(name)) bath()
  else {
    // 未知房间：放一组中性软装，不留空白
    put(mats.fabric, 110, H(0.30), 60, 0, H(0.15), h * 0.1 / K)
    put(mats.green, 22, H(0.44), 22, -w * 0.34 / K, H(0.22), -h * 0.3 / K)
    put(mats.wood, 70, H(0.26), 44, w * 0.28 / K, H(0.13), h * 0.26 / K)
  }
}

/*
 * ============ 真实家具（plan_floorplan.furniture_json）============
 *
 * 后端导入户型 JSON 时把 `spec.furniture` 原样存成字符串（不映射 POJO，避免丢字段），
 * 每件家具长这样（单位 mm，平面坐标与来源设计器一致：x 向右、y 向下）：
 *   { id, key, type, name, w, d, h, color, x, y, rot }
 *
 * 坐标必须和墙/点位走同一套换算：墙体是「原图像素 - 画布中心」，
 * 而导入时后端用 `toPx(mm, minMm, scale) = (mm - minMm) / 1000 * scale`
 * 把包围盒原点平移到 (0,0)，所以家具 mm 直接 `mm / 1000 * pxPerMeter()`
 * 就落回同一套像素坐标 —— 这里复用 pxPerMeter()，不另立系数。
 */
interface PlanFurniture {
  id?: any
  key?: string
  type?: string
  name?: string
  /** 宽 / 深 / 高，mm */
  w?: number
  d?: number
  h?: number
  color?: string
  /** 平面坐标 mm */
  x?: number
  y?: number
  /** 绕 Y 轴角度，0/90/180/270（平面顺时针，与设计器一致） */
  rot?: number
}

/** 解析 furniture_json：字符串 / 数组都吃；坏数据返回 []，由调用方回退到程序化家具 */
const parseFurniture = (raw: any): PlanFurniture[] => {
  if (!raw) return []
  let arr: any = raw
  if (typeof raw === 'string') {
    try {
      arr = JSON.parse(raw)
    } catch {
      return []
    }
  }
  if (!Array.isArray(arr)) return []
  return arr.filter(
    (f: any) => f && typeof f === 'object' && Number.isFinite(Number(f.x)) && Number.isFinite(Number(f.y))
  )
}

/**
 * 家具归类：数据里的 type 由后端从设计器 key 映射而来（bed / sofa / rug …），
 * 但客户 Agent 手写 JSON 时可能只给 key 或中文 name，所以三者一起匹配；
 * 顺序有讲究 —— 「tvCabinet」必须先落 cabinet 再轮到 tv。
 */
const furnitureFamily = (f: PlanFurniture) => {
  const s = `${f.type || ''} ${f.key || ''} ${f.name || ''}`.toLowerCase()
  if (/rug|carpet|地毯|地垫/.test(s)) return 'rug'
  if (/bathtub|浴缸/.test(s)) return 'bathtub'
  if (/shower|淋浴/.test(s)) return 'shower'
  if (/toilet|\bwc\b|马桶|坐便/.test(s)) return 'toilet'
  if (/sink|basin|vanity|洗手台|台盆|浴室柜|水槽/.test(s)) return 'sink'
  if (/plant|绿植|盆栽|花艺/.test(s)) return 'plant'
  if (/wardrobe|cabinet|cupboard|shelf|sideboard|dresser|counter|nightstand|柜|橱|书柜|餐边/.test(s)) return 'cabinet'
  if (/bed|床/.test(s)) return 'bed'
  if (/sofa|couch|lounge|armchair|沙发|单椅/.test(s)) return 'sofa'
  if (/chair|stool|椅|凳/.test(s)) return 'chair'
  if (/table|desk|桌|几/.test(s)) return 'table'
  if (/washer|washing|洗衣机/.test(s)) return 'washer'
  if (/fridge|refrigerator|oven|stove|冰箱|烤箱/.test(s)) return 'appliance'
  if (/\btv\b|television|电视|屏幕/.test(s)) return 'tv'
  return 'box'
}

/** 缺省尺寸（mm）：w/d/h 缺失时兜底，否则会退化成 0 尺寸的薄片 */
const FURNITURE_SIZE: Record<string, [number, number, number]> = {
  bed: [1800, 2000, 1000],
  sofa: [2000, 900, 850],
  chair: [460, 500, 900],
  table: [1200, 750, 750],
  cabinet: [1200, 550, 2000],
  rug: [2000, 1600, 20],
  tv: [1200, 140, 800],
  toilet: [700, 700, 760],
  sink: [900, 500, 850],
  bathtub: [1600, 750, 560],
  shower: [900, 900, 2000],
  plant: [600, 600, 1200],
  washer: [600, 600, 850],
  appliance: [650, 650, 1800],
  box: [800, 600, 800]
}

/** 缺省色：数据没给 color 时按类型取，全部复用上面的 FURNITURE_PALETTE */
const FURNITURE_COLOR: Record<string, number> = {
  bed: FURNITURE_PALETTE.fabric,
  sofa: FURNITURE_PALETTE.fabric,
  chair: FURNITURE_PALETTE.wood,
  table: FURNITURE_PALETTE.wood,
  cabinet: FURNITURE_PALETTE.wood,
  rug: 0xb9c6da,
  tv: FURNITURE_PALETTE.screen,
  toilet: FURNITURE_PALETTE.ceramic,
  sink: FURNITURE_PALETTE.ceramic,
  bathtub: FURNITURE_PALETTE.ceramic,
  shower: FURNITURE_PALETTE.ceramic,
  plant: FURNITURE_PALETTE.green,
  washer: FURNITURE_PALETTE.appliance,
  appliance: FURNITURE_PALETTE.appliance,
  box: FURNITURE_PALETTE.wood
}

/**
 * 家具「材质令牌」：只携带颜色与粗糙档，不携带 three 材质。
 *
 * <p>零件构建阶段不建 Mesh、不建 Material，只记录「几何 + 世界矩阵 + 令牌」，
 * 最后统一合并 —— 这是 37 件家具从 138 次 drawcall 降到 3 次的关键。
 */
type FMatCls = 'soft' | 'semi' | 'hard' | 'glass'
interface FMat {
  hex: number
  cls: FMatCls
}
const M = (hex: number, cls: FMatCls): FMat => ({ hex, cls })

/**
 * 合并后的家具材质（4 个：布艺 / 半哑 / 硬面 / 玻璃）。
 *
 * <p>颜色全部走顶点色，材质只决定 roughness —— 逐件颜色精确保留，
 * 而 roughness 从逐件精确值（0.34 / 0.42 / 0.68 / 0.92 / +0.06）收敛到三档，
 * 这三档之间本来就肉眼不可辨（原来 sed 已经是 0.34 与 0.42 只差 0.08）。
 */
let furnMats: Record<FMatCls, any> | null = null
const furnMaterial = (cls: FMatCls) => {
  if (!furnMats) {
    furnMats = {
      soft: track(new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.92, metalness: 0, flatShading: true })),
      semi: track(new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.68, metalness: 0, flatShading: true })),
      hard: track(new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.36, metalness: 0, flatShading: true })),
      glass: track(
        new THREE.MeshStandardMaterial({
          vertexColors: true,
          roughness: 0.06,
          metalness: 0,
          transparent: true,
          opacity: 0.3,
          side: THREE.DoubleSide
        })
      )
    }
  }
  return furnMats[cls]
}

/**
 * 把家具零件按粗糙档合并成极少数 Mesh。
 *
 * <p>为什么按档而不是按材质：每件家具的颜色都不一样（来自 furniture_json 的 color），
 * 按材质合并等于不合并（37 件 → 111 个材质 → 111 次 drawcall）。
 * 颜色写进顶点色后，材质只剩「粗糙度」这一个维度，于是全场 37 件家具 = 3 次 drawcall。
 */
const flushFurniture = (parts: { geo: any; m: any; mat: FMat }[]) => {
  const buckets = new Map<FMatCls, any[]>()
  const c = new THREE.Color()
  for (const p of parts) {
    p.geo.applyMatrix4(p.m)
    const n = p.geo.attributes.position.count
    const arr = new Float32Array(n * 3)
    c.setHex(p.mat.hex)
    for (let i = 0; i < n; i++) {
      arr[i * 3] = c.r
      arr[i * 3 + 1] = c.g
      arr[i * 3 + 2] = c.b
    }
    p.geo.setAttribute('color', new THREE.BufferAttribute(arr, 3))
    const list = buckets.get(p.mat.cls)
    if (list) list.push(p.geo)
    else buckets.set(p.mat.cls, [p.geo])
  }
  for (const [cls, geos] of buckets) {
    const mat = furnMaterial(cls)
    let merged: any = null
    try {
      merged = BU ? BU.mergeGeometries(geos, false) : null
    } catch {
      merged = null
    }
    if (!merged) {
      // 合并失败退回逐块：颜色已经在顶点色里，视觉不退化，只是 drawcall 变多
      for (const g of geos) {
        const m = new THREE.Mesh(track(g), mat)
        m.castShadow = true
        m.receiveShadow = true
        m.raycast = () => {}
        m.userData.noPick = true
        addContent(m)
      }
      continue
    }
    geos.forEach((g: any) => g.dispose())
    const mesh = new THREE.Mesh(track(merged), mat)
    // 家具是唯一投影的实体：墙是半透明不投，地面只接收
    mesh.castShadow = true
    mesh.receiveShadow = true
    // 铁律：家具不进 pickables，只有设备/门/窗可拾取
    mesh.raycast = () => {}
    mesh.userData.noPick = true
    addContent(mesh)
  }
}

/**
 * 按真实家具数据建几何。
 *
 * <p>每件家具一个 Group：位移 = mm 坐标换回像素后减画布中心（与 buildWall / buildDevice 同款），
 * 旋转 = 平面顺时针角度取负（three 的 rotation.y 正方向与「y 轴向下」的平面角相反）。
 *
 * <p>高度只压竖向：真实衣柜 2.2m 比 1.2m 的切顶墙还高，等比缩小会把平面尺寸一起缩掉，
 * 摆位就和户型图对不上 —— 所以 footprint 保持原始，只有 y 方向按上限压。
 *
 * <p>压缩不是硬截断：床 1.05m / 沙发 0.85m / 桌 0.75m / 衣柜 2.2m 一刀切到同一个 cap，
 * 四类家具会变成一样高的方块，正是「几个方块」的老问题。改成软过渡 ——
 * 超出 cap*0.55 的部分按指数收敛，永远到不了 cap，但桌 < 沙发 < 床 < 衣柜的层级还在。
 */
const buildFurnitureFromData = (list: PlanFurniture[], cx: number, cy: number, wallH: number) => {
  /** mm → 世界单位：1 米 = pxPerMeter() 个单位，和墙高/门窗同一基准 */
  const k = pxPerMeter() / 1000
  /** 与程序化家具同一约束：不越过切顶墙 */
  const cap = wallH * 0.62
  const knee = cap * 0.55
  /** 全屋家具的零件汇总：最后按粗糙档合并成 3~4 个 Mesh */
  const parts: { geo: any; m: any; mat: FMat }[] = []

  for (const f of list) {
    const fam = furnitureFamily(f)
    const [defW, defD, defH] = FURNITURE_SIZE[fam] || FURNITURE_SIZE.box
    const W = (Number(f.w) > 0 ? Number(f.w) : defW) * k
    const D = (Number(f.d) > 0 ? Number(f.d) : defD) * k
    const rawH = (Number(f.h) > 0 ? Number(f.h) : defH) * k
    const H =
      rawH <= knee ? rawH : Math.max(2, Math.min(cap, knee + (cap - knee) * (1 - Math.exp(-(rawH - knee) / knee))))

    const base = colorOf(f.color, FURNITURE_COLOR[fam] ?? FURNITURE_PALETTE.wood)
    const col = new THREE.Color(base)
    /*
     * 粗糙度按家具类型给：布艺（床/沙发/椅/地毯）哑光、木质（柜/桌）半哑、
     * 白电/洁具（冰箱/洗衣机/台盆/浴缸）略带高光。全都 0.5 会让布料像塑料，
     * 全都 0.9 又会让冰箱和台面失去「硬表面」的反光线索。
     */
    const rough =
      fam === 'appliance' || fam === 'sink' || fam === 'toilet' || fam === 'bathtub'
        ? 0.34
        : fam === 'tv'
          ? 0.42
          : fam === 'bed' || fam === 'sofa' || fam === 'chair' || fam === 'rug'
            ? 0.92
            : 0.68
    /*
     * 材质不再逐件创建：全场按「粗糙档」只保留 3+1 个材质，颜色写进顶点色。
     *
     * <p>改造前 37 件家具各建 3 个材质 = 111 个材质 = 111 次 drawcall（材质不同无法合并）。
     * 现在按粗糙度分 3 档（另加 1 档玻璃），颜色逐件精确写进顶点色 ——
     * 视觉上看不出任何差别，drawcall 从三位数降到 4。
     */
    const cls: FMatCls = rough <= 0.5 ? 'hard' : rough <= 0.8 ? 'semi' : 'soft'
    const matMain = M(base, cls)
    const matLight = M(col.clone().lerp(new THREE.Color(0xffffff), 0.3).getHex(), cls)
    const matDark = M(col.clone().lerp(new THREE.Color(0x000000), 0.34).getHex(), cls)

    /*
     * 家具世界矩阵先算出来：零件几何直接烘到世界坐标，
     * 合并后一个 Mesh 承载几十件家具，不再需要 Group 层级。
     */
    const gm = new THREE.Matrix4().compose(
      // y=1.2：房间地面在 0.68、底板在 0.6，抬一点避开 z-fighting
      new THREE.Vector3(Number(f.x) * k - cx, 1.2, Number(f.y) * k - cy),
      new THREE.Quaternion().setFromEuler(new THREE.Euler(0, -((Number(f.rot) || 0) * Math.PI) / 180, 0)),
      new THREE.Vector3(1, 1, 1)
    )

    /** 盒体：x/y/z 是相对家具中心的偏移，y 从地面算 */
    const part = (w: number, h: number, d: number, x: number, y: number, z: number, mat: FMat) => {
      const geo = track(new THREE.BoxGeometry(Math.max(1, w), Math.max(1, h), Math.max(1, d)))
      // 家具是唯一投影的实体：墙是半透明不投，地面只接收 —— 见 init() 里的阴影配置说明
      parts.push({ geo, m: gm.clone().multiply(new THREE.Matrix4().makeTranslation(x, y, z)), mat })
    }
    /** 圆柱：rx 用于把轴向从 Y 扳到 Z（洗衣机门、马桶圈这类正面圆件） */
    const cyl = (r: number, h: number, x: number, y: number, z: number, mat: FMat, rx = 0) => {
      const geo = track(new THREE.CylinderGeometry(Math.max(0.6, r), Math.max(0.6, r), Math.max(1, h), 18))
      const local = new THREE.Matrix4().compose(
        new THREE.Vector3(x, y, z),
        new THREE.Quaternion().setFromEuler(new THREE.Euler(rx, 0, 0)),
        new THREE.Vector3(1, 1, 1)
      )
      parts.push({ geo, m: gm.clone().multiply(local), mat })
    }

    if (fam === 'bed') {
      part(W * 0.98, H * 0.36, D * 0.96, 0, H * 0.18, 0, matDark)            // 床架
      part(W * 0.92, H * 0.24, D * 0.86, 0, H * 0.48, D * 0.02, matMain)     // 床垫
      part(W * 0.94, H * 0.1, D * 0.55, 0, H * 0.63, D * 0.16, matLight)     // 被子
      // 两只枕头：靠床头一侧（局部 -z），与设计器里床的朝向一致
      part(W * 0.34, H * 0.12, D * 0.16, -W * 0.22, H * 0.66, -D * 0.34, matLight)
      part(W * 0.34, H * 0.12, D * 0.16, W * 0.22, H * 0.66, -D * 0.34, matLight)
      part(W * 0.98, H * 0.9, D * 0.06, 0, H * 0.45, -D * 0.48, matDark)     // 床头板
    } else if (fam === 'sofa') {
      part(W, H * 0.42, D * 0.98, 0, H * 0.21, 0, matDark)                    // 底座
      part(W * 0.9, H * 0.2, D * 0.72, 0, H * 0.52, D * 0.1, matMain)         // 坐垫
      part(W, H * 0.98, D * 0.2, 0, H * 0.49, -D * 0.39, matMain)             // 靠背
      part(W * 0.08, H * 0.66, D * 0.92, -W * 0.46, H * 0.33, 0, matDark)     // 左扶手
      part(W * 0.08, H * 0.66, D * 0.92, W * 0.46, H * 0.33, 0, matDark)      // 右扶手
    } else if (fam === 'chair') {
      part(W * 0.94, H * 0.1, D * 0.94, 0, H * 0.5, 0, matMain)               // 坐面
      part(W * 0.94, H * 0.46, D * 0.1, 0, H * 0.73, -D * 0.44, matMain)      // 靠背
      part(W * 0.07, H * 0.5, D * 0.07, -W * 0.38, H * 0.25, -D * 0.38, matDark)
      part(W * 0.07, H * 0.5, D * 0.07, W * 0.38, H * 0.25, -D * 0.38, matDark)
      part(W * 0.07, H * 0.5, D * 0.07, -W * 0.38, H * 0.25, D * 0.38, matDark)
      part(W * 0.07, H * 0.5, D * 0.07, W * 0.38, H * 0.25, D * 0.38, matDark)
    } else if (fam === 'table') {
      part(W, H * 0.1, D, 0, H * 0.95, 0, matMain)                            // 桌面
      part(W * 0.06, H * 0.9, D * 0.06, -W * 0.42, H * 0.45, -D * 0.42, matDark)
      part(W * 0.06, H * 0.9, D * 0.06, W * 0.42, H * 0.45, -D * 0.42, matDark)
      part(W * 0.06, H * 0.9, D * 0.06, -W * 0.42, H * 0.45, D * 0.42, matDark)
      part(W * 0.06, H * 0.9, D * 0.06, W * 0.42, H * 0.45, D * 0.42, matDark)
    } else if (fam === 'cabinet') {
      part(W, H * 0.94, D, 0, H * 0.47, 0, matMain)                           // 柜体
      part(W * 0.98, H * 0.06, D * 0.94, 0, H * 0.03, 0, matDark)             // 踢脚
      part(W * 1.02, H * 0.03, D * 1.02, 0, H * 0.965, 0, matLight)           // 台面
      // 深色把手线（立面竖向一条）：低模柜子全靠它读出「这是柜子不是方块」
      part(W * 0.03, H * 0.42, D * 0.06, W * 0.02, H * 0.5, D * 0.5, matDark)
    } else if (fam === 'tv') {
      part(W * 0.45, H * 0.05, D * 0.55, 0, H * 0.025, 0, matDark)            // 底座
      part(W * 0.08, H * 0.16, D * 0.3, 0, H * 0.11, 0, matDark)              // 立柱
      part(W, H * 0.62, D * 0.22, 0, H * 0.62, 0, matMain)                    // 屏幕
    } else if (fam === 'rug') {
      const t = Math.max(1.2, Math.min(6, H))
      part(W, t, D, 0, t / 2, 0, matMain)                                     // 薄板贴地
    } else if (fam === 'toilet') {
      cyl(W * 0.34, H * 0.42, 0, H * 0.21, D * 0.08, matMain)                 // 便体
      cyl(W * 0.36, H * 0.06, 0, H * 0.45, D * 0.08, matLight)                // 座圈
      part(W * 0.8, H * 0.5, D * 0.3, 0, H * 0.28, -D * 0.32, matMain)        // 水箱
    } else if (fam === 'sink') {
      part(W * 0.92, H * 0.74, D * 0.92, 0, H * 0.37, 0, matMain)             // 浴室柜
      part(W, H * 0.06, D, 0, H * 0.77, 0, matLight)                          // 台面
      cyl(W * 0.26, H * 0.08, 0, H * 0.84, 0, matLight)                       // 台盆
    } else if (fam === 'bathtub') {
      part(W, H * 0.92, D, 0, H * 0.46, 0, matMain)                           // 缸体
      part(W * 0.84, H * 0.1, D * 0.8, 0, H * 0.9, 0, matLight)               // 缸口内壁
    } else if (fam === 'shower') {
      // 玻璃走独立档：唯一需要透明排序的家具材质
      const glass = M(0xcfe6f6, 'glass')
      part(W, H * 0.05, D, 0, H * 0.025, 0, matLight)                         // 淋浴盘
      part(W, H * 0.95, 2, 0, H * 0.5, -D / 2, glass)                         // 背板玻璃
      part(2, H * 0.95, D, -W / 2, H * 0.5, 0, glass)                          // 侧板玻璃
      cyl(W * 0.1, H * 0.04, 0, H * 0.9, -D * 0.34, matDark, Math.PI / 2)      // 顶喷
    } else if (fam === 'plant') {
      cyl(W * 0.3, H * 0.34, 0, H * 0.17, 0, matDark)                         // 花盆
      const leaf = M(FURNITURE_PALETTE.green, 'soft')
      part(W * 0.5, H * 0.34, W * 0.5, 0, H * 0.5, 0, leaf)                   // 叶丛下段
      cyl(W * 0.32, H * 0.4, 0, H * 0.78, 0, leaf)                            // 叶丛上段
    } else if (fam === 'washer') {
      part(W, H * 0.94, D, 0, H * 0.47, 0, matMain)                           // 机身
      cyl(W * 0.28, D * 0.06, 0, H * 0.5, D * 0.5, matDark, Math.PI / 2)      // 滚筒门
    } else if (fam === 'appliance') {
      part(W, H * 0.98, D, 0, H * 0.49, 0, matMain)                           // 机身
      part(W * 0.98, H * 0.02, D * 0.02, 0, H * 0.62, D * 0.5, matDark)       // 分区缝
      part(W * 0.05, H * 0.3, D * 0.06, W * 0.35, H * 0.4, D * 0.53, matDark) // 拉手
    } else {
      part(W, H, D, 0, H / 2, 0, matMain)                                     // 未知类型：按尺寸给方块
    }
  }
  // 全部家具零件一次合并：37 件 → 3~4 个 Mesh
  flushFurniture(parts)
}

/**
 * 场景构建代次。
 *
 * <p>底板纹理是异步加载的，回调闭包里抓着构建时的 baseMat。
 * 慢网下「点 2 楼 → 图还没回来 → 点 1 楼」会重建场景：2 楼的回调落到已 dispose 的
 * baseMat 上（map 赋值无效），1 楼的底板永远是纯色；纹理还会被塞进新一轮 disposables，
 * 要等下次重建才释放。每次 buildScene 递增代次，回调发现代次变了就自己丢掉纹理。
 */
let buildGen = 0

/**
 * 房间提亮覆盖片（加法混合）：**全场合成 1 个 Mesh**。
 *
 * <p>灯全关时不参与合成（alpha = 0），只要该房间有一盏灯开着就抬到 0~0.40。
 * 这一层是「房间级明暗差」的唯一可靠手段：地板 emissive 抬不动整间房，家具靠环境光，
 * 没有逐房间光源也不会变。加法混合在深底上直接叠加亮度，不需要任何灯光对象。
 *
 * <p>为什么合并：8 间房原来是 8 个 Mesh + 8 个透明材质，每次 8 次 drawcall，
 * 而且透明对象还要逐个按距离排序。合并后是 1 次，逐房间的色温/亮度用
 * **RGBA 顶点色**表达（three 的 `vertexAlphas`：color 属性 itemSize=4 时自动生效）。
 * 对外接口保持不变：`roomGlowMats` 里仍是「每间房一个可写对象」，
 * 只是它写的是显存里的那一段顶点色，而不是一个材质字段。
 */
interface RoomGlowHandle {
  color: any
  opacity: number
  /** 把 (color, opacity) 写进合并几何的顶点色，并标记需要上传 */
  flush: () => void
}
/** 累积中的提亮片（构建期）→ 收尾时合成 1 个 Mesh */
let glowParts: { id: string; geo: any; m: any }[] = []
/** 合并后的顶点色缓冲与逐房间区间 */
let glowColorArr: Float32Array | null = null
let glowAttr: any = null

const addRoomGlow = (id: string, geo: any, x: number, y: number, z: number) => {
  const m = new THREE.Matrix4().makeRotationX(-Math.PI / 2)
  m.setPosition(x, y, z)
  glowParts.push({ id, geo, m })
}

/** 收尾：把所有房间的提亮轮廓合成一个 Mesh，并给每间房发一个可写句柄 */
const flushRoomGlow = () => {
  if (!glowParts.length) return
  const geos: any[] = []
  const ranges: { id: string; start: number; count: number }[] = []
  let offset = 0
  for (const p of glowParts) {
    // 与缝隙底同理：索引/非索引混在一起无法合并，统一转非索引
    const g = p.geo.index ? p.geo.toNonIndexed() : p.geo.clone()
    g.applyMatrix4(p.m)
    geos.push(g)
    const count = g.attributes.position.count
    ranges.push({ id: p.id, start: offset, count })
    offset += count
  }
  glowParts = []
  const merged = mergeGeos(geos)
  if (!merged) {
    // 合并失败：退回逐房间 Mesh（功能等价，只是每次多 7 次 drawcall）
    for (const g of geos) {
      const mat = track(
        new THREE.MeshBasicMaterial({
          color: 0xffffff,
          transparent: true,
          opacity: 0,
          depthWrite: false,
          blending: THREE.AdditiveBlending
        })
      )
      const mesh = new THREE.Mesh(track(g), mat)
      // 几何里已经烘过旋转，这里不能再转
      mesh.renderOrder = 1
      mesh.raycast = () => {}
      mesh.userData.noPick = true
      addContent(mesh)
    }
    return
  }
  geos.forEach((g: any) => g.dispose())

  const total = merged.attributes.position.count
  const arr = new Float32Array(total * 4)
  // 初始：白色 + 全透明（与改造前「材质 color 白 / opacity 0」一致）
  for (let i = 0; i < total; i++) {
    arr[i * 4] = 1
    arr[i * 4 + 1] = 1
    arr[i * 4 + 2] = 1
    arr[i * 4 + 3] = 0
  }
  glowColorArr = arr
  glowAttr = track(new THREE.BufferAttribute(arr, 4))
  merged.setAttribute('color', glowAttr)
  const mat = track(
    new THREE.MeshBasicMaterial({
      vertexColors: true,
      transparent: true,
      depthWrite: false,
      blending: THREE.AdditiveBlending
    })
  )
  const mesh = new THREE.Mesh(track(merged), mat)
  mesh.renderOrder = 1
  mesh.raycast = () => {} // 铁律：覆盖片不参与拾取
  mesh.userData.noPick = true
  addContent(mesh)

  for (const r of ranges) {
    const handle: RoomGlowHandle = {
      color: new THREE.Color(0xffffff),
      opacity: 0,
      flush: () => {
        const a = glowColorArr
        if (!a || !glowAttr) return
        const { r: cr, g: cg, b: cb } = handle.color
        for (let i = r.start; i < r.start + r.count; i++) {
          a[i * 4] = cr
          a[i * 4 + 1] = cg
          a[i * 4 + 2] = cb
          a[i * 4 + 3] = handle.opacity
        }
        glowAttr.needsUpdate = true
      }
    }
    roomGlowMats.set(r.id, handle)
  }
}

const buildScene = () => {
  const gen = ++buildGen
  const th = currentTheme()
  /*
   * 每轮重建都换一批墙体材质缓存：材质颜色由 baseColor 决定，
   * 但 themed / wallMats 里存的是「本轮」的材质引用，跨轮复用会让切主题写到上一轮的材质上。
   */
  wallMatCache = new Map()
  trimMatCache = new Map()
  edgeMatCache = new Map()
  auxMatCache = new Map()
  wallBatches.clear()
  edgeBatches.clear()
  glowParts = []
  glowColorArr = null
  glowAttr = null
  const imgW = Number(props.floorplan?.imageWidth) || 1200
  const imgH = Number(props.floorplan?.imageHeight) || 800
  const cx = imgW / 2
  const cy = imgH / 2

  // 地板
  const baseGeo = track(new THREE.PlaneGeometry(imgW, imgH))
  /*
   * 底板用 MeshBasicMaterial 而不是 Lambert。
   *
   * 底板只是「贴真实户型图」的载体，不需要参与光照：Lambert 要算法线 × 灯光，
   * 在 night 色板（ambient 1.15）下贴图会被压暗到几乎看不出纹理
   * —— 实测 3D 里只剩地台边缘一丝条纹，房间内全是纯色。
   * Basic 直接输出贴图颜色，图有多清楚就显示多清楚。
   */
  const baseMat = track(new THREE.MeshBasicMaterial({ color: th.base }))
  // key = 'base'：切主题时用色板里的 base，不是 floor —— 地台要比地板深一档才看得出边界
  themed.push({ mat: baseMat, key: 'base' })
  const base = new THREE.Mesh(baseGeo, baseMat)
  base.rotation.x = -Math.PI / 2
  /*
   * 底板抬到 y=0.42（房间地面是 0.5）。
   *
   * 原来在 -1 —— 房间地面 0.5 用不透明实色，把底图整整埋掉 1.5 个单位，
   * 3D 里看到的是 7 个白盒子，客户上传的真实户型图根本看不见。
   * 抬到 0.42 同时让房间地面半透明，底图才能透出来。
   * 0.08 的层差是为了避开 z-fighting（0.02 实测会闪）。
   */
  /*
   * 底板放在 0.6，**房间地面之上**。
   *
   * 0.42（房间地面 0.5 之下）实测看不见：正交相机 near=0.1 / far=12000，
   * 0.08 的层差在这个动态范围里被深度缓冲量化吞掉了
   * （调试确认 hasMap=true / 纹理 2848x1600 / 颜色白 / visible=true，参数全对但不出图）。
   * 抬到 0.6 后底板自己就是最上面那层，不再和房间地面抢深度。
   */
  base.position.y = 0.6
  addContent(base)

  /*
   * 家具三态，互斥，不许合并：
   *   1) furniture_json 有件      → 按真实数据建（尺寸/颜色/朝向都对得上户型图）
   *   2) 空，但 designer_json 有   → 设计器导入过、客户确实没摆家具 → **空房间**，
   *                                 不画任何家具。替他编一套「看着像他家」的家具
   *                                 属于把模拟数据当真实展示。
   *   3) 空，designer_json 也空    → 旧方案，本来就没有家具数据 → 按房间名推断
   *                                 （纯为演示观感，保留，不回归）
   *
   * designer_json 只当布尔开关用：判「这份方案是不是设计器导入的」，
   * 不读取、不解析它的内容 —— 家具数据源始终只有 furniture_json 一份。
   */
  const realFurniture = parseFurniture((props.floorplan as any)?.furnitureJson)
  /*
   * 优先用后端算好的 hasDesigner —— 分享接口下发的 designer_json 是裁剪过的，
   * 但客户页那条链路仍需要正文，所以别在这里读正文做判断。
   * 用 ?? 而不是 || —— hasDesigner 明确给了 false 时要相信 false，
   * 回退 designerJson 只是为了兼容还没带这个字段的旧响应。
   */
  const fp: any = props.floorplan || {}
  const fromDesigner = Boolean(fp.hasDesigner ?? fp.designerJson)
  /**
   * 只有第 3 态才走按房间名猜的旧逻辑。
   *
   * <p>有真实户型底图(imageUrl)时底图上已经有家具/墙体，再叠按房间名猜的 3D 方块
   * 会和底图里那套 2D 家具错位、看起来像凭空浮着的木箱（大锅小区实测）。
   * 所以「有底图」和「有家具数据/设计器数据」一样，都是不猜的条件。
   */
  const guessFurniture = !realFurniture.length && !fromDesigner && !props.floorplan?.imageUrl
  if (realFurniture.length) buildFurnitureFromData(realFurniture, cx, cy, demoWallHeight())

  // 房间地板 + 房间名标签（斜角下能认出「这是主卧」）
  /*
   * 房间地面两条完全不同的分支，不能合并：
   *  · 有真实户型底图（大锅小区那种 webp）→ 保持 5% 半透明染色。
   *    底图上已经有地面/家具/墙线，再铺砖会把客户自己的户型图盖掉，
   *    而这个 0.05 的观感是用户确认过的，**一个像素都不动**。
   *  · 无底图（设计器导入或压根没图）→ 按真实砖/板尺寸出几何（见 buildFloorTiles）。
   */
  const texturelessFloors = isTexturelessPlan(props.floorplan)
  const ppm = pxPerMeter()
  const opacityFloorMaterial = () => {
    const mat = track(
      new THREE.MeshLambertMaterial({
        color: th.room,
        side: THREE.DoubleSide,
        transparent: true,
        opacity: 0.05
      })
    )
    themed.push({ mat, key: 'room' })
    return mat
  }

  /*
   * ---- 真实铺装（无底图方案）----
   *
   * <p>改造前：一张 256² 程序纹理按「房间尺寸 / 循环长度」拉伸到整间房。
   * 真正的问题不是糊，而是**尺寸会漂**：贴图是 1.08m 一循环，3m 的房间铺 2.8 次、
   * 9m 的厅铺 8.3 次，缝宽被拉伸成 4~12mm 不等 —— 客户一眼就看出「这不是我家的砖」。
   *
   * <p>现在：房间轮廓做缝隙底（FLOOR_GROUT_HEX），上面用 InstancedMesh 按
   * 600mm 砖 / 180×1200mm 地板条逐块铺，每块 ±1.5% 色差。一间房 = 1 个 InstancedMesh，
   * 全场 8 间房 = 8 次 drawcall（改造前是 8 张拉伸贴图，砖缝随房间变大变小）。
   * 不贴任何纹理：砖缝是几何留出来的，近看远看都不会糊。
   */
  /*
   * 缝隙底色走顶点色而不是材质色：木地板要深缝（palette-7e6547）、瓷砖要浅灰缝（palette-c8c2b8），
   * 两种底色差得很远，但都只占「缝」这几百个顶点。用顶点色就能让 8 间房的缝隙底
   * 仍然合并成 1 个 Mesh —— 多一个材质就多一次 drawcall，不值得。
   */
  const groutMat = texturelessFloors
    ? track(
        new THREE.MeshStandardMaterial({
          vertexColors: true,
          roughness: 0.95,
          metalness: 0,
          side: THREE.DoubleSide
        })
      )
    : null
  /** 缝隙底跨房间合并：8 间房同材质同高度，没必要各画一次 */
  const groutGeos: any[] = []
  /** 同尺寸的砖/板共用一份 PlaneGeometry（4 个顶点，但不必每间房重建） */
  const tileGeoCache = new Map<string, any>()
  const tileGeoOf = (w: number, h: number) => {
    const key = `${Math.round(w * 100)}x${Math.round(h * 100)}`
    let g = tileGeoCache.get(key)
    if (!g) {
      g = track(new THREE.PlaneGeometry(w, h))
      tileGeoCache.set(key, g)
    }
    return g
  }

  for (const room of props.rooms || []) {
    let centerX = 0
    let centerZ = 0
    /** 房间轮廓几何（提亮片复用同一份） */
    let baseGeo: any = null
    /** 轮廓 → 世界的变换（缝隙底合并时烘进顶点） */
    let baseMtx: any = null
    /** 轮廓局部坐标（铺砖用：shape 坐标，world x = x、world z = -y） */
    let localPts: Array<{ x: number; y: number }> = []
    let posX = 0
    let posZ = 0
    if (room.shapeType === 2) {
      // ShapeGeometry 绕 X 轴转 -90° 后，Shape 的 y 会映射到 -z，
      // 所以这里先取负，否则多边形房间会镜像到户型图的另一侧
      const pts = (room.polygon || []).map(
        (p: any) => new THREE.Vector2(num(p.x) - cx, -(num(p.y) - cy))
      )
      if (pts.length < 3) continue
      baseGeo = track(new THREE.ShapeGeometry(new THREE.Shape(pts)))
      baseMtx = new THREE.Matrix4().makeRotationX(-Math.PI / 2)
      baseMtx.setPosition(0, 0.68, 0)
      localPts = pts.map((p: any) => ({ x: p.x, y: p.y }))
      centerX = pts.reduce((s: number, p: any) => s + p.x, 0) / pts.length
      // 旋转后世界 z = -shape.y，所以标签位置仍然要取负（与上面的映射保持一致）
      centerZ = -pts.reduce((s: number, p: any) => s + p.y, 0) / pts.length
      posX = 0
      posZ = 0
    } else {
      const w = num(room.rectW)
      const h = num(room.rectH)
      if (w <= 0 || h <= 0) continue
      baseGeo = track(new THREE.PlaneGeometry(w, h))
      centerX = num(room.rectX) + w / 2 - cx
      centerZ = num(room.rectY) + h / 2 - cy
      posX = centerX
      posZ = centerZ
      baseMtx = new THREE.Matrix4().makeRotationX(-Math.PI / 2)
      baseMtx.setPosition(centerX, 0.68, centerZ) // 抬到真实户型图底板(0.6)之上
      localPts = [
        { x: -w / 2, y: -h / 2 },
        { x: w / 2, y: -h / 2 },
        { x: w / 2, y: h / 2 },
        { x: -w / 2, y: h / 2 }
      ]
    }

    if (!texturelessFloors) {
      // 有底图：5% 半透明染色，与改造前完全一致
      const mat = opacityFloorMaterial()
      roomFloorMats.set(String(room.id), mat)
      const mesh = new THREE.Mesh(baseGeo, mat)
      mesh.rotation.x = -Math.PI / 2
      mesh.position.set(posX, 0.68, posZ)
      mesh.receiveShadow = true
      addContent(mesh)
    } else {
      /*
       * 缝隙底：轮廓几何烘到世界坐标后统一合并成 1 个 Mesh。
       * 多边形房间的 ShapeGeometry 是非索引的、矩形房间的 PlaneGeometry 是索引的，
       * 混在一起 mergeGeometries 会失败（要求索引一致），所以统一转成非索引。
       */
      const g = baseGeo.index ? baseGeo.toNonIndexed() : baseGeo.clone()
      g.applyMatrix4(baseMtx)
      const kind = floorKindOf(room.name)
      /*
       * 缝隙底色：瓷砖浅灰（palette-c8c2b8，用户确认过的砖缝观感），木地板深棕
       * （浅色缝夹在木板之间像「白胶条」，深色缝才是真实地板的样子）。
       */
      const groutC = new THREE.Color(kind === 'wood' ? 0x7e6547 : FLOOR_GROUT_HEX)
      const vn = g.attributes.position.count
      const vcol = new Float32Array(vn * 3)
      for (let i = 0; i < vn; i++) {
        vcol[i * 3] = groutC.r
        vcol[i * 3 + 1] = groutC.g
        vcol[i * 3 + 2] = groutC.b
      }
      g.setAttribute('color', new THREE.BufferAttribute(vcol, 3))
      groutGeos.push(g)

      const layout = buildFloorTiles(THREE, localPts, kind, ppm, Math.round(centerX * 7 + centerZ * 13 + 917))
      /*
       * 低端退路：真砖几何不是无条件上的。
       *  · props.quality === 'low'（L1 档，核显/软渲染）→ 不铺实例，退回整块纯色地面；
       *  · 单间 > TILE_MAX_INSTANCES 块（别墅/脏比例尺）→ 同上，多出来的只是矩阵运算。
       * 退路是「纯色 + 同一套 roughness」，比贴图还便宜：1 次 drawcall、0 个额外三角形。
       */
      const lowEnd = props.quality === 'low' || (layout ? layout.count > TILE_MAX_INSTANCES : false)
      if (layout && lowEnd) {
        const flatMat = track(
          new THREE.MeshStandardMaterial({
            color: kind === 'wood' ? FLOOR_PLANK_HEX : FLOOR_TILE_HEX,
            roughness: kind === 'wood' ? 0.72 : 0.42,
            metalness: 0,
            side: THREE.DoubleSide
          })
        )
        const mesh = new THREE.Mesh(baseGeo, flatMat)
        mesh.rotation.x = -Math.PI / 2
        mesh.position.set(posX, 0.78, posZ)
        mesh.receiveShadow = true
        mesh.raycast = () => {}
        mesh.userData.noPick = true
        addContent(mesh)
        roomFloorMats.set(String(room.id), flatMat)
      } else if (layout) {
        const tileMat = track(
          new THREE.MeshStandardMaterial({
            // 纯白 + instanceColor：颜色逐块不同，材质必须留白
            color: 0xffffff,
            // 木地板哑光、瓷砖略反光（配合环境贴图能看出砖面的一条亮带）
            roughness: kind === 'wood' ? 0.72 : 0.42,
            metalness: 0,
            side: THREE.DoubleSide
          })
        )
        const inst = new THREE.InstancedMesh(tileGeoOf(layout.tileW, layout.tileH), tileMat, layout.count)
        const m4 = new THREE.Matrix4()
        const c = new THREE.Color()
        for (let i = 0; i < layout.count; i++) {
          m4.makeTranslation(layout.centers[i * 2], layout.centers[i * 2 + 1], 0)
          inst.setMatrixAt(i, m4)
          // 颜色已经是线性空间（interiorLook 里由 THREE.Color 转换），直接透传
          c.setRGB(layout.colors[i * 3], layout.colors[i * 3 + 1], layout.colors[i * 3 + 2])
          inst.setColorAt(i, c)
        }
        inst.instanceMatrix.needsUpdate = true
        if (inst.instanceColor) inst.instanceColor.needsUpdate = true
        /*
         * 高度微差：相邻房间的砖会互相压到对方墙下（只判砖心是否在多边形内），
         * 同高度必然 z-fighting。0.15 的层差远小于视觉可察阈值，但足够分深度。
         * 上限 0.78+2×0.15=1.08，仍在提亮片(1.8)之下、家具底面(1.2)之下。
         */
        inst.position.set(posX, 0.78 + (props.rooms || []).indexOf(room) % 3 * 0.15, posZ)
        inst.rotation.x = -Math.PI / 2
        inst.castShadow = false
        inst.receiveShadow = true
        // 实例化几何的包围球不随实例扩张，正交相机下会被整块误剔除
        inst.frustumCulled = false
        inst.raycast = () => {}
        inst.userData.noPick = true
        addContent(inst)
        // 灯色染色只染砖面/板面（缝隙底太细，染了也看不见，还得多维护一份材质）
        roomFloorMats.set(String(room.id), tileMat)
      }
    }
    // 提亮覆盖片：压在房间地面之上，避开 z-fighting 又不遮标签
    addRoomGlow(String(room.id), baseGeo, posX, GLOW_Y, posZ)
    const label = makeLabel(room.name || '', room.areaSqm)
    if (label) {
      // 浮到切顶墙之上，depthTest 打开后仍不会被墙/家具挡住
      label.position.set(centerX, demoWallHeight() + 14, centerZ)
      addContent(label)
    }
    // 只有第 3 态（旧方案、无设计器数据）才按房间名生成家具
    if (guessFurniture) buildFurniture(room, cx, cy, demoWallHeight())
  }

  // 缝隙底合并：8 次 drawcall → 1 次
  if (groutMat && groutGeos.length) {
    const merged = mergeGeos(groutGeos)
    if (merged) {
      groutGeos.forEach((gg) => gg.dispose())
      const mesh = new THREE.Mesh(track(merged), groutMat)
      mesh.receiveShadow = true
      mesh.raycast = () => {}
      mesh.userData.noPick = true
      addContent(mesh)
    } else {
      for (const gg of groutGeos) {
        const mesh = new THREE.Mesh(track(gg), groutMat)
        mesh.receiveShadow = true
        mesh.raycast = () => {}
        mesh.userData.noPick = true
        addContent(mesh)
      }
    }
  }

  // 房间提亮片合并：8 次 drawcall（8 个透明对象各自排序）→ 1 次
  flushRoomGlow()

  // ---- 地台：整张户型图托在一块有厚度的板上，侧面立刻显出体积
  const slabGeo = track(new THREE.BoxGeometry(imgW, 24, imgH))
  // 地台侧面：PBR + 高粗糙度，斜角下能看出侧面有一点点受光变化，不再是一刀平涂
  const slabMat = track(new THREE.MeshStandardMaterial({ color: 0xdfe5f0, roughness: 0.88, metalness: 0, flatShading: true }))
  // 侧面原来硬编码 0xdfe5f0，夜景下一圈亮白边 —— 登记进 themed，跟随色板
  themed.push({ mat: slabMat, key: 'base' })
  const slab = new THREE.Mesh(slabGeo, slabMat)
  slab.position.y = -13
  addContent(slab)

  /*
   * ---- 房间边界：没有设计器墙体时不画立体矮墙（方案 A）
   *
   * 旧做法：把每个房间的矩形四条边当墙，生成 BoxGeometry 矮墙 + 顶压线 + 描边，
   * 结果 7 个房间就是 7 个互不相连的半透明玻璃盒 —— 客户投诉的「散落盒子」。
   * 即便 mergeEdges 合并了共线重叠段，剩下的仍是一圈圈封闭矩形框，视觉上还是盒子。
   *
   * 新做法：真实户型底图（imageUrl）自带清晰的黑墙线、门洞和家具，
   * 房间边界由底图自己表达，不需要再用几何体重画一遍。
   * 只有设计器真的建过墙（props.walls，走 buildWall）才画立体墙 —— 那种墙是沿真实
   * 墙体走向的连续墙面，不会围成盒子。设备 / 家具 / 拾取 / hover 全部保留。
   */
  // 三态各说各话：别让「设计器数据里 0 件」显示成「按房间推断」，那是两回事
  const furnitureText = realFurniture.length
    ? `${realFurniture.length} 件（真实数据）`
    : fromDesigner
      ? '0 件（设计器数据无家具）'
      : '按房间推断'
  specText.value = `层高 ${ceilingM().toFixed(1)} m · 比例 ${pxPerMeter().toFixed(0)} px/m · ${(props.walls || []).length ? '设计器墙体' : '户型底图原墙（不生成矮墙）'} · 家具 ${furnitureText}`

  // 墙 + 门窗（只有设计器墙体走这里）
  for (const wall of props.walls || []) buildWall(wall, cx, cy)

  // 户型底图贴到地板：真实数据（imageUrl），斜角下一眼能认出这是自己家的户型
  /*
   * designer-import://placeholder 这类假地址要提前挡掉。
   *
   * 那是设计器导入时写的「底图由矢量数据渲染」标记，不是一个地址：
   * TextureLoader 拿它去加载会在控制台抛 CORS 报错，底图也永远不会到，
   * 客户看到的是「3D 转了半天，地板还是纯色」。
   */
  const imgUrl = props.floorplan?.imageUrl
  const loadable =
    !!imgUrl &&
    (/^(https?:)?\/\//i.test(imgUrl) ||
      /^(data|blob):/i.test(imgUrl) ||
      !/^[a-z][a-z0-9+.-]*:/i.test(imgUrl))
  if (loadable) {
    new THREE.TextureLoader().load(
      imgUrl as string,
      (tex: any) => {
        // 代次不一致 = 本次构建的 baseMat 已被下一轮重建释放，贴上去也看不见
        if (disposed || gen !== buildGen) {
          tex.dispose()
          return
        }
        tex.colorSpace = THREE.SRGBColorSpace
        baseMat.map = tex
        /*
         * 必须把 color 改白：MeshLambertMaterial 最终颜色 = map × color。
         * 色板里 floor 是 0x1b2230（night）/ 0xe8ebf3（glass），
         * 留着会把真实户型图乘成一块深色抹布 —— 实测地台边缘只剩一点纹理，中间全糊。
         */
        /*
         * 压暗系数跟随主题，不再写死 0x787878。
         *
         * MeshLambert/Basic 的最终颜色 = map × color，这里给的是「乘在户型图上的色」：
         *  · 浅色主题（玻璃/卡通/奶油）用接近白的色调（baseTint），户型图保持清爽；
         *  · 夜景用中性灰蓝压暗，白底图纸不会在深色画布里变成一块发光白板。
         * 实测硬编码 0x787878 时四主题都是 RGB(120,120,120)，奶油底上发闷。
         */
        baseMat.color.setHex(th.baseTint)
        baseMat.needsUpdate = true
        track(tex)
        requestRender()
      },
      undefined,
      () => {
        /* 底图加载失败就保留纯色地板，不影响 3D 可用 */
      }
    )
  }

  // 设备
  for (const item of props.items || []) {
    if (item.posX == null || item.posY == null) continue
    buildDevice(item, cx, cy)
  }

  /*
   * 墙体合批落地：改造前 33 面墙 = 227 个 mesh（面板/踢脚/压顶各一段）+ 53 条描边线。
   * 现在按材质合成 2~3 个 Mesh + 1 条描边 LineSegments。
   * 门扇与窗玻璃逐个独立（userData.keep）：要拾取、要按 open 摆角。
   */
  mergeBatches(wallBatches)
  mergeBatches(edgeBatches, { line: true, receiveShadow: false })

  // 首帧就要反映当前灯光状态：房间地面染色 + 提亮覆盖片（否则要等第一次状态变化才亮）
  applyRoomWash()
}

const resize = () => {
  const host = hostRef.value
  if (!host || !renderer || !camera) return
  const w = host.clientWidth
  const h = host.clientHeight
  if (!w || !h) return
  renderer.setSize(w, h, false)
  const imgW = Number(props.floorplan?.imageWidth) || 1200
  const imgH = Number(props.floorplan?.imageHeight) || 800
  const span = Math.max(imgW, imgH) * 0.62
  // 容器还没布局时 aspect=Infinity/0 → zoom 变 Infinity/NaN → 相机边界永久坏掉，3D 黑屏且自愈不了
  if (!Number.isFinite(zoom) || zoom <= 0) zoom = 1
  const aspect = w / h
  camera.left = -span * aspect * zoom
  camera.right = span * aspect * zoom
  camera.top = span * zoom
  camera.bottom = -span * zoom
  camera.near = 0.1 // 必须是正数，否则 Raycaster 射线起点越过场景，永远命中不了
  camera.far = 12000
  camera.updateProjectionMatrix()
  requestRender()
}

const applyCamera = () => {
  if (!camera) return
  const r = 2000
  camera.position.set(
    r * Math.sin(phi) * Math.cos(theta) + panX,
    r * Math.cos(phi),
    r * Math.sin(phi) * Math.sin(theta) + panZ
  )
  camera.up.set(0, 1, 0)
  camera.lookAt(panX, 0, panZ)
  requestRender()
}

/**
 * 只算「适配全屋」的目标 zoom，不写回 zoom。
 *
 * 拆成两级是为了让三档视角切换能把 zoom 也做成补间：
 * setPreset 里拿目标值起补间，write 回调里 `zoom = v; resize()`。
 * 同步版 fitZoom() 仍然保留给「首帧构建 / 切楼层」用，行为与原来一致。
 */
const fitZoomTarget = (): number | null => {
  const host = hostRef.value
  if (!host) return null
  // 0 宽/0 高时算出来是 Infinity，写进 camera.left/right 后 ResizeObserver 也救不回来
  if (!host.clientWidth || !host.clientHeight) return null
  const imgW = Number(props.floorplan?.imageWidth) || 1200
  const imgH = Number(props.floorplan?.imageHeight) || 800
  const span = Math.max(imgW, imgH) * 0.62
  const kx = imgW / 2 / (span * (host.clientWidth / Math.max(1, host.clientHeight)))
  const ky = imgH / 2 / span
  /*
   * 回退：这里曾乘过 contentCoverage()（按户型占底图比例把镜头拉近）。
   * 实测后果——把镜头拉近 2.6 倍后，3D 场景里那块**带厚度的地台侧壁**被裁出画面，
   * 只剩地台顶面，客户看到的就是「一张倾斜的平面图」，立体感全丢。
   * 地台侧壁是这套参数化场景里最主要的纵深线索，不能裁。
   * 结论：取景按整张底图算，保留四周留白与地台完整边缘。
   *
   * 方向提醒：resize() 里 camera.left = -span*aspect*zoom，
   * zoom 越大视锥越宽、画面里的东西越小。
   */
  return Math.max(kx, ky) * 1.15
}



const fitZoom = () => {
  const z = fitZoomTarget()
  if (z == null) return
  zoom = z
  resize()
}

/** 三档视角的固定姿态（top 是正俯视，iso 与 3d 用同一套等轴测角度，与改造前一致） */
const CAM_ISO_THETA = -Math.PI / 4
const CAM_ISO_PHI = Math.PI * 0.36
const CAM_TOP_PHI = 0.06

/**
 * theta 最短弧：target - current 折算到 (-π, π]。
 *
 * 不处理时，用户手动转到 theta≈2.8 再点「斜视」(-0.785)，直接补间会绕 3.5rad 的大圈；
 * 折算后只走 1.35rad 的短边，视觉上是从近处转过去。
 */
const shortestThetaTarget = (current: number, target: number) => {
  let d = target - current
  d = (((d + Math.PI) % (2 * Math.PI)) + 2 * Math.PI) % (2 * Math.PI) - Math.PI
  return current + d
}

/**
 * 相机预设：正面俯视 / 等轴测 / 3D。
 *
 * 改造前是直接赋值 theta/phi + fitZoom + applyCamera，画面「啪」地跳过去。
 * 现在五个量（theta/phi/panX/panZ/zoom）各自走 640ms 补间，key 互不干扰；
 * 补间跑完 tweenMap 为空 → startTweenLoop 不再续帧，静止 rAF 回到 0。
 * prefers-reduced-motion: reduce 时 motionDur 返回 0，tweenNumber 直接写终态。
 */
const setPreset = (which: 'top' | 'iso' | '3d') => {
  const thetaTo = which === 'top' ? 0 : CAM_ISO_THETA
  const phiTo = which === 'top' ? CAM_TOP_PHI : CAM_ISO_PHI
  const zoomTo = fitZoomTarget()
  // 用户主动切视角时，正在跑的聚焦补间（cam:panX/panZ/zoom）先取消，避免两套补间抢同一变量
  stopCameraTweens()
  const dur = motionDur(PRESET_MS)
  tweenNumber(
    'cam-theta',
    theta,
    shortestThetaTarget(theta, thetaTo),
    (v) => {
      theta = v
      applyCamera()
    },
    dur
  )
  tweenNumber(
    'cam-phi',
    phi,
    phiTo,
    (v) => {
      phi = v
      applyCamera()
    },
    dur
  )
  tweenNumber(
    'cam-panx',
    panX,
    0,
    (v) => {
      panX = v
      applyCamera()
    },
    dur
  )
  tweenNumber(
    'cam-panz',
    panZ,
    0,
    (v) => {
      panZ = v
      applyCamera()
    },
    dur
  )
  // zoom 补间写的是 resize()：它重算 camera.left/right/top/bottom 并自己 requestRender
  if (zoomTo != null) {
    tweenNumber(
      'cam-zoom',
      zoom,
      zoomTo,
      (v) => {
        zoom = v
        resize()
      },
      dur
    )
  }
}

/**
 * 场景聚焦：把相机平移到某个房间的中心
 *
 * 中心点算法必须和 buildScene 里画房间地板时一致 —— 矩形用 rect 中心，
 * 多边形用顶点均值；两者都减去画布中心 (cx, cy)，因为场景里所有物体都是
 * 「户型图像素 - 画布中心」的世界坐标（见 buildDevice / buildWall）。
 * 平移走 500ms 补间，结束即停，不会留下常驻 rAF。
 *
 * 与 contentGroup 的关系：首帧进场动画会临时改 contentGroup.position.y（-26 → 0），
 * 但这里的 tx/tz 只由 room.rectX/rectY/polygon 与画布中心算出，**不含 y**，
 * 所以进场动画期间或之后聚焦房间，水平目标都不会被 group 的竖向偏移带偏。
 */
const focusRoom = (roomId: string | number) => {
  if (!camera) return
  const room = (props.rooms || []).find((r) => String(r.id) === String(roomId))
  if (!room) return
  // 正在跑的视角预设补间必须先停，否则它每帧把 panX/panZ/zoom 写回 0 / fit 值，聚焦会被拖回去
  stopCameraTweens()
  const imgW = Number(props.floorplan?.imageWidth) || 1200
  const imgH = Number(props.floorplan?.imageHeight) || 800
  const cx = imgW / 2
  const cy = imgH / 2
  let tx = 0
  let tz = 0
  let roomW = 0
  let roomH = 0
  if (room.shapeType === 2 && (room.polygon || []).length >= 3) {
    const pts = (room.polygon || []).map((p: any) => ({ x: num(p.x) - cx, y: num(p.y) - cy }))
    tx = pts.reduce((s: number, p: any) => s + p.x, 0) / pts.length
    tz = pts.reduce((s: number, p: any) => s + p.y, 0) / pts.length
    // 多边形没有 rectW/rectH，用顶点包围盒当房间尺寸
    const xs = pts.map((p: any) => p.x)
    const ys = pts.map((p: any) => p.y)
    roomW = Math.max(...xs) - Math.min(...xs)
    roomH = Math.max(...ys) - Math.min(...ys)
  } else {
    const w = num(room.rectW)
    const h = num(room.rectH)
    if (w <= 0 || h <= 0) return
    tx = num(room.rectX) + w / 2 - cx
    tz = num(room.rectY) + h / 2 - cy
    roomW = w
    roomH = h
  }
  tweenNumber('cam:panX', panX, tx, (v) => {
    panX = v
    applyCamera()
  }, 500)
  tweenNumber('cam:panZ', panZ, tz, (v) => {
    panZ = v
    applyCamera()
  }, 500)

  /*
   * 只平移不缩放的话，房间在整张户型图里本来就只占一小块，
   * 观众看不出聚焦到了哪（实测只平移时画面反而像被拉远）。
   * resize() 里 camera.top = span * zoom，zoom 与视野成反比，
   * 想让房间占视野 72% 就是 zoom = roomH / (0.72 * 2 * span)；
   * 横竖取较大值保证房间完整可见，极小房间（卫生间）clamp 到 6 防糊。
   */
  const host = hostRef.value
  if (host && host.clientWidth > 0 && roomW > 0 && roomH > 0) {
    const span2 = Math.max(imgW, imgH) * 0.62
    const aspect = host.clientWidth / Math.max(1, host.clientHeight)
    const zx = roomW / (0.72 * 2 * span2 * aspect)
    const zy = roomH / (0.72 * 2 * span2)
    const zTo = Math.min(6, Math.max(0.3, Math.max(zx, zy)))
    tweenNumber('cam:zoom', zoom, zTo, (v) => {
      zoom = v
      resize()
    }, 500)
  }
}

/**
 * 首次进场：户型从下方「浮起」并落定（720ms，只播一次）。
 *
 * 三个通道同时走 easeOutCubic：
 *  - contentGroup.scale 0.94 → 1（收一点再展开，像从远处落定）
 *  - contentGroup.position.y -26 → 0（从下方浮上来）
 *  - 相机 phi 比目标小 0.22（更平）、zoom 比目标大 22%（更远）→ 过渡到预设姿态
 *
 * 只播一次：introPlayed 是模块级（组件实例级）标记，切楼层重建不会再播。
 * prefers-reduced-motion: reduce 时直接置终态，不做任何位移（避免"缩短版"位移）。
 * 结束条件仍由 tweenMap 决定：四个补间跑完 → startTweenLoop 不再续帧。
 */
let introPlayed = false
const playIntro = () => {
  if (introPlayed || !contentGroup || !camera) return
  introPlayed = true
  const dur = motionDur(INTRO_MS)
  if (dur <= 0) {
    contentGroup.scale.setScalar(1)
    contentGroup.position.y = 0
    requestRender()
    return
  }
  const zoomTo = zoom
  const phiTo = CAM_ISO_PHI
  // 起始姿态：先同步落到位（同一帧内 applyCamera + resize，不会闪一帧旧画面）
  phi = phiTo - 0.22
  zoom = zoomTo * 1.22
  applyCamera()
  resize()
  contentGroup.scale.setScalar(0.94)
  contentGroup.position.y = -26
  requestRender()
  tweenNumber('intro-scale', 0.94, 1, (v) => contentGroup.scale.setScalar(v), dur)
  tweenNumber('intro-y', -26, 0, (v) => {
    contentGroup.position.y = v
  }, dur)
  tweenNumber('cam-phi', phi, phiTo, (v) => {
    phi = v
    applyCamera()
  }, dur)
  tweenNumber('cam-zoom', zoom, zoomTo, (v) => {
    zoom = v
    resize()
  }, dur)
}

/** 切风格：只改材质颜色，场景不重建、相机不重置 */
const setTheme = (t: 'glass' | 'cartoon' | 'cream' | 'night') => {
  const th = THEMES[t] || THEMES.glass
  if (scene) scene.background = new THREE.Color(th.bg)
  themed.forEach(({ mat, key, custom }) => {
    // 只有「用户自定义过墙色」才保留；否则跟随主题（切回玻璃主题能正常恢复）
    if (key === 'wall' && custom) return
    /*
     * 地台例外：贴了户型图时 mat.map 有值，颜色是「乘在贴图上的压暗系数」，
     * 同样要随主题换（否则切到夜景后底图还是浅色主题那档亮度）。
     */
    if (key === 'base') {
      mat.color?.setHex(mat.map ? th.baseTint : th.base)
      return
    }
    if (mat.map) return // 贴了真实户型图的底板不能用色板染色，否则图被乘暗
    mat.color?.setHex(key === 'floor' ? th.floor : key === 'wall' ? th.wall : th.room)
  })
  // 墙描边颜色随主题切换（加法混合的霓虹线）
  const edgeColor = (THEMES as any)[t]?.edge ?? THEMES.glass.edge
  edgeMats.forEach((m) => m.color.setHex(edgeColor))
  /*
   * 踢脚线/压线跟着墙色重算：墙面换色而踢脚线留着旧色，会在墙脚露出一条突兀的色带。
   * 用户自定义过墙色的那面墙（custom）保持原样 —— 与 wallMat 的处理规则一致。
   */
  if (THREE) {
    const wc = new THREE.Color(th.wall)
    trimMats.forEach(({ mat, dark, custom }) => {
      if (custom) return
      const c = wc.clone()
      if (dark) c.multiplyScalar(0.66)
      else c.lerp(new THREE.Color(0xffffff), 0.42)
      mat.color.copy(c)
    })
  }
  scene?.children?.forEach((c: any) => {
    if (c.isAmbientLight) c.intensity = th.ambient * LIGHT_GAIN
    if (c.isDirectionalLight) c.intensity = th.dir * LIGHT_GAIN
  })
  if (hemiLight) {
    hemiLight.color.setHex(th.bg)
    hemiLight.groundColor.setHex(th.floor)
    hemiLight.intensity = th.hemi * LIGHT_GAIN
  }
  /*
   * 墙体透明度回落到该主题的默认值（night 0.4 / 其它 0.55），滑块同步显示。
   * 不这么做的话，从 night 切到浅色主题时墙还是 0.4，浅色底上会显得「雾蒙蒙」。
   */
  wallOpacity.value = t === 'night' ? WALL_DEMO_OPACITY_NIGHT : WALL_DEMO_OPACITY
  applyWallOpacity(wallOpacity.value)
  applyRoomWash() // 深色主题下染色要收一点，否则会糊一层颜色
  requestRender()
}

/** Raycaster 命中：返回最上层的 itemId 或门窗文案 */
const pickAt = (clientX: number, clientY: number) => {
  const canvas = canvasRef.value
  if (!canvas || !raycaster || !camera) return null
  const r = canvas.getBoundingClientRect()
  pointer.x = ((clientX - r.left) / r.width) * 2 - 1
  pointer.y = -((clientY - r.top) / r.height) * 2 + 1
  raycaster.setFromCamera(pointer, camera)
  const hits = raycaster.intersectObjects(pickables, false)
  for (const h of hits) {
    const id = h.object.userData.itemId
    if (id != null) return { kind: 'item', id, text: h.object.parent?.userData?.label || '' }
    if (h.object.userData.openingText) return { kind: 'opening', text: h.object.userData.openingText }
  }
  return null
}

const setHover = (id: any, scale: number) => {
  if (id == null) return
  const node = deviceNodes.get(String(id))
  if (!node) return
  node.group.scale.setScalar(scale)
  node.glow.forEach((m: any) => {
    if (m.material?.emissiveIntensity == null) return
    const base = Number(m.userData.baseGlow)
    const b = Number.isFinite(base) ? base : GLOW_OFF
    // 退出时还原成构建时的真实强度（关灯 GLOW_OFF），原来写死 0.8 会把灭着的灯永久点亮
    m.material.emissiveIntensity = scale > 1 ? Math.max(b, GLOW_MAX) : b
  })
  requestRender()
}

const onDown = (e: MouseEvent) => {
  // 视角补间还在跑时用户开始拖：立即把相机交给用户，否则每帧都会被补间写回去「抢方向盘」
  stopCameraTweens()
  drag = { x: e.clientX, y: e.clientY, button: e.button, moved: 0 }
}

const onMove = (e: MouseEvent) => {
  if (drag) {
    const dx = e.clientX - drag.x
    const dy = e.clientY - drag.y
    drag.moved += Math.abs(dx) + Math.abs(dy)
    if (drag.button === 2) {
      // 右键平移：按当前朝向把屏幕位移换算到地面
      const k = 1.6 * zoom
      panX += -dx * Math.cos(theta) * k + dy * Math.sin(theta) * k
      panZ += -dx * Math.sin(theta) * k - dy * Math.cos(theta) * k
    } else {
      theta += dx * 0.006
      phi = Math.min(Math.PI * 0.48, Math.max(Math.PI * 0.08, phi - dy * 0.004))
    }
    drag.x = e.clientX
    drag.y = e.clientY
    applyCamera()
    return
  }
  // mousemove 挂在 window 上：鼠标移到左侧信息栏/设备卡片时不该再打 3D 的 hover
  if (e.target !== canvasRef.value) {
    if (hoveredId != null) {
      setHover(hoveredId, 1)
      hoveredId = null
      if (canvasRef.value) canvasRef.value.style.cursor = 'grab'
    }
    hoverText.value = ''
    return
  }
  // hover 节流：拖动/移动时不做全场景求交
  const now = performance.now()
  if (now - lastHoverAt < 32) return
  lastHoverAt = now
  const hit = pickAt(e.clientX, e.clientY)
  const id = hit?.kind === 'item' ? hit.id : null
  if (id !== hoveredId) {
    setHover(hoveredId, 1)
    hoveredId = id
    setHover(id, 1.18)
  }
  hoverText.value = hit?.text || ''
  hoverStyle.value = { left: `${e.clientX + 12}px`, top: `${e.clientY + 12}px` }
  if (canvasRef.value) canvasRef.value.style.cursor = hit ? 'pointer' : 'grab'
}

const onUp = (e: MouseEvent) => {
  const wasDrag = drag
  drag = null
  // 位移小于 5px 才算点击，避免「旋转一下就弹出卡片」
  if (!wasDrag || wasDrag.button !== 0 || wasDrag.moved > 5) return
  const hit = pickAt(e.clientX, e.clientY)
  if (hit?.kind === 'item') {
    const item = (props.items || []).find((it) => String(it.id) === String(hit.id))
    if (item) emit('pick', item, { x: e.clientX, y: e.clientY })
  }
}

const onWheel = (e: WheelEvent) => {
  e.preventDefault()
  // 滚轮缩放优先于正在跑的 zoom 补间（否则补间每帧覆盖回去，滚了没反应）
  tweenMap.delete('cam-zoom')
  tweenMap.delete('cam:zoom')
  zoom = Math.min(6, Math.max(0.25, zoom * (e.deltaY > 0 ? 1.08 : 0.92)))
  resize()
}

/* ---------- 触屏：iPad 只合成 tap 的 mouse 事件，拖动/捏合必须走 touch ---------- */
let touchPrev: { x: number; y: number; dist: number; n: number } | null = null

const onTouchStart = (e: TouchEvent) => {
  // 手指一落下就接管相机，理由同 onDown
  stopCameraTweens()
  if (e.touches.length === 1) {
    touchPrev = { x: e.touches[0].clientX, y: e.touches[0].clientY, dist: 0, n: 1 }
  } else if (e.touches.length === 2) {
    const a = e.touches[0]
    const b = e.touches[1]
    touchPrev = { x: 0, y: 0, dist: Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY), n: 2 }
  }
}

const onTouchMove = (e: TouchEvent) => {
  if (!touchPrev) return
  if (e.cancelable) e.preventDefault()
  if (e.touches.length === 1 && touchPrev.n === 1) {
    const t = e.touches[0]
    const dx = t.clientX - touchPrev.x
    const dy = t.clientY - touchPrev.y
    theta += dx * 0.006
    phi = Math.min(Math.PI * 0.48, Math.max(Math.PI * 0.08, phi - dy * 0.004))
    touchPrev.x = t.clientX
    touchPrev.y = t.clientY
    applyCamera()
  } else if (e.touches.length === 2 && touchPrev.n === 2) {
    const a = e.touches[0]
    const b = e.touches[1]
    const d = Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY)
    if (touchPrev.dist > 1 && d > 1) {
      zoom = Math.min(6, Math.max(0.25, zoom * (touchPrev.dist / d)))
      resize()
    }
    touchPrev.dist = d
  }
}

const onTouchEnd = () => {
  touchPrev = null
}

const onContextMenu = (e: Event) => e.preventDefault()
const onContextLost = (e: Event) => {
  e.preventDefault()
  fallbackReason.value = 'WebGL 上下文丢失，已退回平面图'
  emit('fallback', 'WebGL 上下文丢失')
}

/**
 * 实测渲染帧率。
 *
 * 为什么不能只数 requestAnimationFrame：本组件是**按需渲染**，静止时根本不画，
 * rAF 照样按 60Hz 触发 —— 数出来的永远是 60，测不出真实 GPU 能力。
 * 所以采样窗口内主动 render，把 GPU 实际出帧速度算出来（带超时保护，最坏 3 秒）。
 */
const probeFps = (frames = 48, timeoutMs = 3000) =>
  new Promise<number>((resolve) => {
    if (!renderer || !scene || !camera) {
      resolve(0)
      return
    }
    let n = 0
    let done = false
    const t0 = performance.now()
    const finish = (fps: number) => {
      if (done) return
      done = true
      resolve(fps)
    }
    const timer = window.setTimeout(() => {
      finish(n > 0 ? (n * 1000) / Math.max(1, performance.now() - t0) : 0)
    }, timeoutMs)
    const step = () => {
      if (done) return
      if (disposed || !renderer || !scene || !camera) {
        window.clearTimeout(timer)
        finish(0)
        return
      }
      renderer.render(scene, camera)
      n++
      if (n >= frames) {
        window.clearTimeout(timer)
        finish((n * 1000) / Math.max(1, performance.now() - t0))
        return
      }
      requestAnimationFrame(step)
    }
    requestAnimationFrame(step)
  })

const init = async () => {
  if (!supportsWebGL()) {
    fallbackReason.value = '当前浏览器不支持 WebGL'
    emit('fallback', '当前浏览器不支持 WebGL')
    return
  }
  try {
    THREE = await import('three')
  } catch {
    fallbackReason.value = '3D 引擎加载失败'
    emit('fallback', '3D 引擎加载失败')
    return
  }
  /*
   * 几何合并工具（three 官方 examples 里的纯函数，无额外依赖）。
   *
   * 加载失败不影响可用性：mergeGeos 返回 null，所有合批点都会退回逐块建 Mesh
   * （drawcall 变多但画面一致）。所以这里不让它进 fallback 分支。
   */
  try {
    BU = await import('three/examples/jsm/utils/BufferGeometryUtils.js')
  } catch {
    BU = null
  }
  const host = hostRef.value
  const canvas = canvasRef.value
  if (!host || !canvas) return

  const th = currentTheme()
  const q = props.quality || 'medium'
  scene = new THREE.Scene()
  scene.background = new THREE.Color(th.bg)
  const ambient = new THREE.AmbientLight(0xffffff, th.ambient * LIGHT_GAIN)
  const dir = new THREE.DirectionalLight(0xffffff, th.dir * LIGHT_GAIN)
  dir.position.set(600, 1200, 400)
  /*
   * 平行光是唯一投影光源。
   *
   * <p>为什么不给环境光/半球光投影：环境光没有方向，three 也不支持它投影；
   * 半球光投影会让「天空亮、地面暗」的方向感变成一片均匀软影，等于没有。
   * 一盏方向光 + 柔和 PCF 才是户型效果图的标准做法。
   *
   * <p>正交阴影相机按户型尺度设 ±2200（世界单位 = 户型图像素，典型 1200~3000）：
   * 小了会把远处房间的家具裁出阴影范围（边界上阴影突然消失），大了会浪费分辨率。
   * normalBias 2 用来消除盒体自阴影的摩尔纹（bias 单独调不出来，会自动阴影痤疮）。
   */
  dir.castShadow = q !== 'low'
  if (dir.castShadow) {
    dir.shadow.mapSize.set(q === 'high' ? 2048 : 1024, q === 'high' ? 2048 : 1024)
    const sc = dir.shadow.camera
    sc.left = -SHADOW_EXTENT
    sc.right = SHADOW_EXTENT
    sc.top = SHADOW_EXTENT
    sc.bottom = -SHADOW_EXTENT
    sc.near = 1
    sc.far = SHADOW_EXTENT * 2.8
    sc.updateProjectionMatrix()
    dir.shadow.bias = -0.0006
    dir.shadow.normalBias = 2
  }
  // 半球光：天空色/地面色分开，低模盒体才不会在均匀环境光下「浮」在场景表面。
  // 颜色按主题取，没有 envMap / PMREM 的贴图开销。
  hemiLight = new THREE.HemisphereLight(th.bg, th.floor, th.hemi * LIGHT_GAIN)
  scene.add(ambient, dir, hemiLight)

  camera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.1, 12000)
  raycaster = new THREE.Raycaster()
  pointer = new THREE.Vector2()
  applyCamera()

  /*
   * 画质档只调「像素比 + 抗锯齿 + 阴影」三个真正影响填充率的东西。
   * 阴影在 low 档关闭（N100 核显共享内存，shadow map 每帧重算是大头）；
   * antialias 只能在创建时决定，运行时降档只改像素比（足够解决填充率问题）。
   */
  const maxDpr = q === 'high' ? 2 : q === 'medium' ? 1.5 : 1.25
  /*
   * three 0.181 只创建 WebGL2 上下文（three.module.js 里直接 new WebGL2RenderingContext，
   * 失败就抛 "Error creating WebGL context."）。只有 WebGL1 的设备会在这里抛错，
   * 而 init() 是 async —— 不接住的话异常变成 unhandledrejection，fallback 永不触发，画布永久黑屏。
   */
  try {
    renderer = new THREE.WebGLRenderer({ canvas, antialias: q !== 'low', alpha: false })
  } catch {
    fallbackReason.value = '当前浏览器不支持 WebGL2'
    emit('fallback', '当前浏览器不支持 WebGL2')
    return
  }
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, maxDpr))
  /*
   * 色调映射：Neutral（Khronos PBR Neutral）而不是 ACES。
   *
   * <p>ACES 会把低饱和暖色（奶油风墙面、木地板）压成灰绿，整屏发灰；
   * Neutral 在 0.8 以下接近线性，只压高光，能保住米色/木色的色相 —— 户型效果图要的是
   * 「干净通透」，不是电影感。曝光保持 1.0，亮度靠 LIGHT_GAIN 控制，两者职责分开。
   */
  renderer.toneMapping = THREE.NeutralToneMapping
  renderer.toneMappingExposure = 1
  // 静态场景不每帧重算阴影：needsUpdate 由 requestRender 打标记（见那里的注释）
  renderer.shadowMap.enabled = q !== 'low'
  renderer.shadowMap.type = THREE.PCFSoftShadowMap
  renderer.shadowMap.autoUpdate = false

  /*
   * 环境反射（PBR 的「质感」有一半来自这里）。
   *
   * <p>没有 envMap 时 MeshStandardMaterial 的高光只来自那一盏平行光，
   * 桌面/瓷砖/玻璃会像哑光塑料。用一张 256×128 的程序化等距柱状图（上亮下暗 + 一条窗光）
   * 走 PMREM 卷积成环境贴图，代价是一次初始化（约 30ms）和一张 256² 的 cubemap，
   * 比引入 three/examples 的 RoomEnvironment 更省依赖、更可控。
   * low 档跳过：软渲染设备上 PMREM 初始化会明显卡一下。
   */
  if (q !== 'low') {
    try {
      const envCv = document.createElement('canvas')
      envCv.width = 256
      envCv.height = 128
      const eg = envCv.getContext('2d')!
      const grad = eg.createLinearGradient(0, 0, 0, 128)
      grad.addColorStop(0, PALETTE['ffffff'])
      grad.addColorStop(0.52, PALETTE['dfe6f2'])
      grad.addColorStop(0.56, PALETTE['b6bdc9'])
      grad.addColorStop(1, PALETTE['6f7684'])
      eg.fillStyle = grad
      eg.fillRect(0, 0, 256, 128)
      // 一条横向高光带：模拟窗户进光，给瓷砖/桌面一条能看出「反射」的亮条
      eg.fillStyle = 'rgba(255,255,255,0.85)'
      eg.fillRect(0, 30, 256, 14)
      const envTex = new THREE.CanvasTexture(envCv)
      envTex.mapping = THREE.EquirectangularReflectionMapping
      envTex.colorSpace = THREE.SRGBColorSpace
      const pmrem = new THREE.PMREMGenerator(renderer)
      scene.environment = pmrem.fromEquirectangular(envTex).texture
      // 强度压到 0.4：环境光只负责「补高光」，主光仍然是平行光，否则阴影会被环境光冲淡
      scene.environmentIntensity = 0.4
      envTex.dispose()
      pmrem.dispose()
    } catch {
      /* 环境贴图生成失败不影响主流程，退回纯灯光照明 */
    }
  }

  // 内容容器：灯光已经在 scene 上，所有户型内容挂这里（见 addContent / playIntro）
  contentGroup = new THREE.Group()
  scene.add(contentGroup)

  buildScene()
  /*
   * 调试钩子：只有 URL 带 debug3d=1 时才挂，正常访问零开销（一次正则判断）。
   * 为什么用 window 而不是 provide/inject：验证脚本要在页面里直接读场景对象做
   * raycast / 逐对象遍历，走 Vue 注入拿不到 three 的实例。
   */
  if (typeof window !== 'undefined' && /[?&]debug3d=1/.test(window.location.search)) {
    ;(window as any).__stage3d = {
      THREE,
      contentGroup,
      scene,
      renderer,
      camera,
      requestRender,
      applyRoomWash,
      buildScene,
      resize,
      setTheme,
      fitZoom,
      props
    }
  }
  fitZoom()
  requestRender()
  // 首次进场「浮起」：必须在 fitZoom 之后（要用适配后的 zoom 当目标值）
  playIntro()

  // 用 mouse 事件：CDP / headless 自动化下 pointer 事件不稳定，mouse 是原生通道
  canvas.addEventListener('mousedown', onDown)
  window.addEventListener('mousemove', onMove)
  window.addEventListener('mouseup', onUp)
  canvas.addEventListener('wheel', onWheel, { passive: false })
  canvas.addEventListener('contextmenu', onContextMenu)
  canvas.addEventListener('touchstart', onTouchStart, { passive: false })
  canvas.addEventListener('touchmove', onTouchMove, { passive: false })
  canvas.addEventListener('touchend', onTouchEnd)
  canvas.addEventListener('touchcancel', onTouchEnd)
  canvas.addEventListener('webglcontextlost', onContextLost)

  if (typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(() => resize())
    observer.observe(host)
  } else {
    window.addEventListener('resize', resize)
  }
}

onMounted(() => {
  try {
    showSpec.value = new URLSearchParams(location.search).get('debug') === '1'
  } catch {
    showSpec.value = false
  }
  try {
    if (window.matchMedia('(pointer: coarse)').matches) {
      hintText.value = '单指旋转 · 双指缩放 · 点击设备'
    }
  } catch {
    /* matchMedia 不可用时保持桌面文案 */
  }
  init()
})

onBeforeUnmount(() => {
  const canvas = canvasRef.value
  canvas?.removeEventListener('mousedown', onDown)
  window.removeEventListener('mousemove', onMove)
  window.removeEventListener('mouseup', onUp)
  canvas?.removeEventListener('wheel', onWheel)
  canvas?.removeEventListener('contextmenu', onContextMenu)
  canvas?.removeEventListener('touchstart', onTouchStart)
  canvas?.removeEventListener('touchmove', onTouchMove)
  canvas?.removeEventListener('touchend', onTouchEnd)
  canvas?.removeEventListener('touchcancel', onTouchEnd)
  canvas?.removeEventListener('webglcontextlost', onContextLost)
  window.removeEventListener('resize', resize)
  dispose()
})

/**
 * 设备状态签名。
 *
 * 父级（onControlChanged / useScenePlay）改的是 `items[i].deviceVisual` 这个**嵌套字段**，
 * 数组引用不变 → 原来的 `watch([...props.items])` 不会触发 → 3D 里点灯、播场景画面一帧都不动
 * （2D 舞台正常，因为模板里直接读 deviceVisual 是响应式的）。
 * 这里用签名监听，只走轻量的状态同步，不重建场景。
 */
const itemsSig = computed(() =>
  (props.items || [])
    .map((i) => {
      const v: any = i.deviceVisual
      /*
       * 色温/RGB 必须进签名：播场景会改 colorTempK，少了这几项 3D 灯色永远不更新。
       * positionPct（窗帘开合度）、fanSpeed / hvacMode（空调送风）同理 ——
       * 它们不在签名里的话，改窗帘开度、调风速时 syncDeviceStates 根本不会被触发。
       */
      return `${i.id}:${v?.on ? 1 : 0}:${v?.brightnessPct ?? ''}:${v?.available === false ? 0 : 1}:${v?.colorTempK ?? ''}:${v?.rgbHex ?? ''}:${v?.positionPct ?? ''}:${v?.fanSpeed ?? ''}:${v?.hvacMode ?? ''}`
    })
    .join('|')
)

/**
 * 按房间聚合亮灯的色温与亮度，给地板叠一层染色 + 给房间盖一层提亮片。
 *
 * <p>色温走真实映射（见 washColorFor）：<3500K 暖橙 → >5000K 冷蓝，中间连续插值，
 * 所以把灯从 2700K 调到 4500K，地面颜色是真的会变，不是两档跳。
 *
 * <p>强度 = 色偏程度 × 亮度因子，上限浅色 0.8 / 夜间 0.28。色偏 0 的位置（中性 4000K）
 * 保留 0.35 的底，否则「开了盏 4000K 的灯」在地面上完全看不出来。
 *
 * <p>全部走 400ms 补间，静止时 rAF 归零。
 */
/**
 * 场景明暗：用补间改三盏灯强度，基准值记在色板里（applyTheme 会重置）。
 * 不直接写 intensity —— 那会和 applyTheme 的 th.ambient/th.dir 打架。
 */
const applySceneMood = (mood: number) => {
  if (!scene || disposed) return
  const th: any = !props.theme ? THEMES.night : (THEMES as any)[props.theme] || THEMES.glass
  scene.children.forEach((c: any) => {
    if (c.isAmbientLight) {
      tweenNumber('mood:amb', c.intensity, th.ambient * LIGHT_GAIN * mood, (n) => { c.intensity = n })
    } else if (c.isDirectionalLight) {
      tweenNumber('mood:dir', c.intensity, th.dir * LIGHT_GAIN * mood, (n) => { c.intensity = n })
    }
  })
  if (hemiLight) {
    tweenNumber('mood:hemi', hemiLight.intensity, th.hemi * LIGHT_GAIN * mood, (n) => { hemiLight.intensity = n })
  }
  requestRender()
}

const applyRoomWash = () => {
  if (!roomFloorMats.size && !roomGlowMats.size) return
  const byRoom = new Map<string, { k: number; w: number; lum: number }>()
  for (const it of props.items || []) {
    const v: any = (it as any).deviceVisual
    if (!v || !v.on || v.available === false) continue
    /*
     * 用 inferType 而不是只看 v.domain：真实方案里 deviceVisual.domain 常常缺失，
     * 但 pointType / productName 有值。原来只认 domain === 'light'，
     * 结果「3D 里灯是亮的、房间地面却不染色」—— 现象很难查。
     * inferType 和 buildDevice 用同一套推断，判灯的标准必须只有一处。
     */
    if (inferType(it) !== 1) continue
    // 不支持调光的灯不报亮度：brightnessPctOf 已按满亮兜底
    const lum = brightnessPctOf(v) / 100
    // 加权用开方压缩：10% 的灯视觉上不等于「没开」，也不该把整屋色温拉偏
    const w = Math.max(0.12, Math.sqrt(lum))
    const key = String((it as any).roomId)
    const acc = byRoom.get(key) || { k: 0, w: 0, lum: 0 }
    acc.k += (Number(v.colorTempK) || 3000) * w
    acc.w += w
    acc.lum += lum
    byRoom.set(key, acc)
  }
  const cap = washCap()

  /* 整屋明暗：按亮灯数/总灯数调环境光，全灭时压暗、全亮时略提。
   * 用补间而不是直接赋值，保持静止时 rAF=0 的约束。 */
  const lightItems = (props.items || []).filter((it: any) => inferType(it) === 1)
  if (lightItems.length && scenePlayed) {
    const lit = lightItems.filter((it: any) => {
      const lv: any = (it as any).deviceVisual
      return lv?.on && lv?.available !== false
    }).length
    const ratio = Math.min(1, lit / lightItems.length)
    // sqrt 压缩：33% 亮灯（会客只亮客厅）也有 0.57 的权重，整屋能明显提亮，
    // 而不是线性映射到 0.61 让客户觉得「会客和全屋关闭差不多」。
    const mood = MOOD_DARK + (MOOD_BRIGHT - MOOD_DARK) * Math.sqrt(ratio)
    applySceneMood(mood)
  }

  for (const [id, mat] of roomFloorMats) {
    const acc = byRoom.get(id)
    const lit = !!acc && acc.w > 0
    const avgK = lit && acc ? acc.k / acc.w : 4000
    const lum = lit && acc ? acc.lum : 0
    const hex = lit ? washColorFor(avgK) : 0x000000
    let target = 0
    if (lit) {
      // 色偏程度 0~1（3500K 以下、5000K 以上都封顶）
      const chroma = Math.min(1, Math.abs(avgK - 4000) / (avgK < 4000 ? 1500 : 2000))
      const bright = Math.min(1, lum / 1.2)
      target = (0.35 + 0.65 * chroma) * (0.55 + 0.45 * bright) * cap
    }
    if (mat.emissive) {
      tweenColor(`rwc:${id}`, mat.emissive.getHex(), hex, (c) => mat.emissive.copy(c))
      tweenNumber(`rwi:${id}`, mat.emissiveIntensity, target, (n) => {
        mat.emissiveIntensity = n
      })
    }
    /*
     * 房间提亮覆盖片：开灯 0~0.40，全关归 0。
     * 这是「一开灯这间屋子整体亮了」最直接的信号 —— 只靠地板 emissive
     * （材质本身 opacity 0.15）和家具的 Lambert 环境光，明暗差是看不出来的。
     * 原上限 0.18 在浅色 ambient 1.55 下被压住，语义相反的两个场景平均亮度差仅 1.7。
     */
    const glow = roomGlowMats.get(id)
    if (glow) {
      const lift = lit ? Math.min(0.40, 0.06 + 0.34 * Math.min(1, lum / 1.5)) : 0
      // 合并后写的是顶点色（RGBA），所以每次写值都要 flush 一次
      tweenColor(`rgc:${id}`, glow.color.getHex(), hex, (c) => {
        glow.color.copy(c)
        glow.flush()
      })
      tweenNumber(`rgo:${id}`, glow.opacity, lift, (n) => {
        glow.opacity = n
        glow.flush()
      })
    }
  }
}

/**
 * 同步空调送风：模式决定颜色、开关决定是否有气、风速决定浓度。
 * 只改 opacity / color（补间），几何常驻，不 hidden 不重建。
 */
const syncAirflow = (id: string, node: any, v: any, on: boolean) => {
  const air = node.airflow
  if (!air) return
  const mode = String(v.hvacMode || '').toLowerCase()
  const active = on && v.available !== false && isAirflowActive(mode)
  const hex = airflowColor(mode)
  const fan = airflowFactor(v.fanSpeed)
  air.group.visible = true
  air.lines.forEach((line: any, i: number) => {
    tweenColor(`ac:${id}:${i}`, line.material.color.getHex(), hex, (c) => line.material.color.copy(c))
    const target = active ? Number(line.userData.baseOpacity || 0.3) * fan : 0
    tweenNumber(`ao:${id}:${i}`, line.material.opacity, target, (n) => {
      line.material.opacity = n
    })
  })
}

/**
 * 开灯脉冲：状态环一圈「扩散—回落」（一次性，600ms）。
 *
 * 为什么要它：开灯时原来只有发光强度 / 光斑 / 地面染色的颜色补间，
 * 是一个「渐变变亮」，客户在投屏上看不出「刚刚按了开关」这个动作。
 * 加一次性的环扩散，瞬间反馈明确。
 *
 * 实现约束：
 *  - 只动 ring 的瞬时 scale 与 material.opacity，**不碰 userData.baseGlow**
 *    （hover 还原依赖它，见 setHover），也不碰 group.scale（hover 也占用）。
 *  - 两段用不同补间 key：前半 240ms 放大 + 降透明，后半 360ms 回落；
 *    后半在前半的写回调里检测到「已到 1.22」时启动（不引入 setTimeout，
 *    因为组件 dispose 后 timer 还会回调已释放的 mesh）。
 *  - 播完把 scale 与 opacity 精确还原成基准值 1 / 1 —— 环平时就是这个状态。
 *  - 同一设备已有脉冲在跑就直接忽略，避免两段补间抢同一个 ring 造成抖动。
 *  - prefers-reduced-motion: 直接跳过（脉冲是动效本身，终态就是"不脉冲"）。
 */
const pulseGlowRing = (id: string, node: any) => {
  const ring = node?.ring
  if (!ring?.material || pulsing.has(id)) return
  const dur = motionDur(PULSE_MS)
  if (dur <= 0) return
  pulsing.add(id)
  const up = motionDur(240)
  const down = motionDur(360)
  let phase2 = false
  const settle = () => {
    ring.scale.setScalar(1)
    ring.material.opacity = 1
    pulsing.delete(id)
    requestRender()
  }
  tweenNumber(
    `pulse-s1:${id}`,
    1,
    1.22,
    (v) => {
      ring.scale.setScalar(v)
      // 到达峰值才启动回落段：easeOutCubic 最后一帧写入的就是目标值本身
      if (!phase2 && v >= 1.219) {
        phase2 = true
        tweenNumber(
          `pulse-s2:${id}`,
          1.22,
          1,
          (n) => {
            ring.scale.setScalar(n)
            if (n <= 1.0001) settle()
          },
          down
        )
        tweenNumber(
          `pulse-o2:${id}`,
          0.55,
          1,
          (n) => {
            ring.material.opacity = n
          },
          down
        )
      }
    },
    up
  )
  tweenNumber(
    `pulse-o1:${id}`,
    1,
    0.55,
    (n) => {
      ring.material.opacity = n
    },
    up
  )
}

/**
 * 状态同步：只改材质发光强度/颜色、窗帘开合、送风可见性，不重建几何。
 * 所有可见量的变化都走补间（400ms easeOutCubic），连续变化时以当前插值作为新起点。
 */
const syncDeviceStates = () => {
  /*
   * 脉冲预算：场景切换会一次改十几个设备，全部一起扩散既吵又卡（每个脉冲 4 条补间）。
   * 一次同步里最多给前 12 个设备播脉冲，其余照常做颜色/亮度补间。
   */
  let pulseBudget = 12
  for (const item of props.items || []) {
    const node = deviceNodes.get(String(item.id))
    if (!node) continue
    const v: any = item.deviceVisual || {}
    const on = Boolean(v.on)
    const strength = glowStrengthOf(on, brightnessPctOf(v))
    /*
     * 点亮边沿检测：当前「亮着」= on 且亮度 > 0（亮度 0 的灯在画面上等同熄灭）。
     * prev 为 undefined 表示本设备第一次同步（刚进页面 / 刚换楼层）——
     * 只写基线不播脉冲，否则首屏所有已开灯设备会集体闪一下。
     */
    const litNow = on && brightnessPctOf(v) > 0
    const prev = prevLit.get(String(item.id))
    prevLit.set(String(item.id), litNow)
    // 色温/RGB 变化时重算发光色（原来只改强度，播场景后 3D 灯色不变）
    const parsed = parseInt(lightGlowColor(v).slice(1), 16)
    const hex = Number.isFinite(parsed) ? parsed : 0xffd9a0
    node.glow.forEach((m: any, gi: number) => {
      const em = m.material?.emissive
      if (!em || m.material?.emissiveIntensity == null) return
      // hover 退出要还原的是「最新目标强度」，所以基准值立刻更新，补间只管画面过渡
      m.userData.baseGlow = strength
      tweenColor(`gc:${item.id}:${gi}`, em.getHex(), hex, (c) => em.copy(c))
      tweenNumber(`gi:${item.id}:${gi}`, m.material.emissiveIntensity, strength, (n) => {
        m.material.emissiveIntensity = n
      })
    })
    if (node.spot?.material) {
      const sm = node.spot.material
      tweenColor(`sc:${item.id}`, sm.color.getHex(), hex, (c) => sm.color.copy(c))
      // 满亮 = SPOT_BASE；低亮度按 strength 线性收，最暗仍有 55%（否则一盏 20% 的灯等于没开）
      const spotTarget = on ? SPOT_BASE * (0.55 + 0.45 * Math.min(1, strength / GLOW_MAX)) : 0
      tweenNumber(`so:${item.id}`, sm.opacity, spotTarget, (n) => {
        sm.opacity = n
      })
    }
    // 光晕跟着灯的开关/亮度/色温一起走：关灯直接归零，不然灭着的灯还顶着一团雾
    if (node.halo?.material) {
      const hm = node.halo.material
      tweenColor(`hc:${item.id}`, hm.color.getHex(), hex, (c) => hm.color.copy(c))
      tweenNumber(`ho:${item.id}`, hm.opacity, on ? HALO_OPACITY * strength : 0, (n) => {
        hm.opacity = n
      })
      // 半径跟着亮度/色温走：亮灯更大、暖光更大，灭灯缩回去
      const hs = haloScaleOf(strength, isWarmLight(v), on)
      tweenNumber(`hs:${item.id}`, node.halo.scale.x, hs, (n) => node.halo.scale.setScalar(n))
    }
    if (node.ring) node.ring.visible = on
    if (node.curtain) {
      const target = curtainPos(v, on)
      tweenNumber(`cv:${item.id}`, node.curtain.pos, target, (p) => applyCurtain(node.curtain, p))
    }
    syncAirflow(String(item.id), node, v, on)
    // 关灯不脉冲：只有「上次不亮、这次亮了」才播，且受一次同步内的 12 个预算限制
    if (prev === false && litNow && pulseBudget > 0) {
      pulseBudget--
      pulseGlowRing(String(item.id), node)
    }
  }
  applyRoomWash()
  requestRender()
}

watch(itemsSig, () => syncDeviceStates())

/** 数据变化（换楼层/编辑后重进）重建场景；清空旧资源防显存泄漏 */
watch(
  () => [props.floorplan, props.walls, props.rooms, props.items],
  () => {
    if (!scene || !THREE) return
    // 旧几何/材质马上被 dispose，进行中的补间必须一起停掉，否则会写已释放的对象
    stopTweens()
    disposables.forEach((d) => {
      try {
        d.dispose?.()
      } catch {}
    })
    disposables.length = 0
    pickables.length = 0
    themed.length = 0
    edgeMats.length = 0
    wallMats.length = 0
    trimMats.length = 0
    deviceNodes.clear()
    /*
     * roomFloorMats 必须一起清：它的键是房间 id，换楼层后同一个 id 会被新材质覆盖，
     * 旧材质却还留在这张表里 —— 实测切 10 次楼层后 7 条涨到 70 条，
     * 之后每播一步场景 applyRoomWash 就给这 70 个已释放材质各起 2 个补间。
     * 提亮覆盖片 roomGlowMats 同理，两张表必须一起清。
     */
    roomFloorMats.clear()
    roomGlowMats.clear()
    // 设备开关状态基线：换了场景/楼层，旧基线不再代表任何设备，必须一起清
    prevLit.clear()
    hoveredId = null
    // 换楼层后旧的 tooltip 文案必须一起清，否则会挂在新场景上
    hoverText.value = ''
    /*
     * 只清内容，不清 scene。
     *
     * 改造前是 `while (scene.children.length) scene.remove(...)` 再补回灯光；
     * 现在灯光与 contentGroup 都是 scene 的常驻子节点，直接摘掉 contentGroup 会丢引用
     * （addContent 之后全加到 null 上 → 场景空白）。所以这里遍历删除「除灯光与内容容器
     * 之外」的子节点，再单独清 contentGroup 的子节点。
     */
    for (const c of scene.children.slice()) {
      if (c.isLight || c === contentGroup) continue
      scene.remove(c)
    }
    if (contentGroup) {
      while (contentGroup.children.length) contentGroup.remove(contentGroup.children[0])
      // 上一轮进场动画的残留（正常已经归位，这里兜底到基准值）
      contentGroup.scale.setScalar(1)
      contentGroup.position.y = 0
    }
    buildScene()
    fitZoom()
  },
  { deep: false }
)

watch(
  () => props.theme,
  (t) => setTheme(t || 'glass'),
)

/** 墙体透明度滑块：只改所有墙体材质的 opacity + 重绘一帧，不重建场景 */
watch(wallOpacity, (v) => applyWallOpacity(v))

/** 运行时降档：只改像素比，不重建 renderer（antialias 无法热改，也不值得重建） */
watch(
  () => props.quality,
  (q) => {
    if (!renderer) return
    const maxDpr = q === 'high' ? 2 : q === 'medium' ? 1.5 : 1.25
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, maxDpr))
    resize()
  },
)

defineExpose({
  fit: fitZoom,
  /**
   * 复位：回到 3D 预设姿态。
   * 改造前是 setPreset('iso') 的瞬跳；'iso' 与 '3d' 的姿态常量相同，这里直接用 '3d'
   * 表达「复位到 3D 视角」的语义，内部走同一套 640ms 相机补间。
   */
  reset: () => setPreset('3d'),
  setPreset,
  setTheme,
  probeFps,
  focusRoom,
  /** 场景播放/复位：切换整屋明暗基线（未播场景时保持默认观感） */
  markScene: (active: boolean) => {
    scenePlayed = active
    if (!active) applySceneMood(1) // 复位回基准亮度
    else requestRender()
  }
})
</script>

<style lang="scss" scoped>
.v3d {
  position: relative;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: var(--color-palette-f5f6fa);
}

.v3d__canvas {
  display: block;
  width: 100%;
  height: 100%;
  /* 必须禁掉浏览器手势，否则双指是整页缩放、单指拖动会被滚动接管 */
  touch-action: none;
  cursor: grab;

  &:active {
    cursor: grabbing;
  }
}

.v3d__spec {
  position: absolute;
  /* 左下角是唯一空位：右上/顶部被场景条占，右下被「演示效果」按钮压住约 96px */
  left: 16px;
  bottom: 52px;
  padding: 6px 12px;
  font-size: 11px;
  color: var(--color-palette-e8eef8);
  background: rgb(20 28 44 / 66%);
  border: 1px solid rgb(255 255 255 / 14%);
  border-radius: 10px;
  backdrop-filter: blur(10px);
  pointer-events: none;
}

.v3d__hint {
  position: absolute;
  left: 16px;
  bottom: 16px;
  padding: 4px 12px;
  /*
   * 12px 起：11px 在 1080p 投屏上看不清（实测是客户最常问的一句「怎么转？」的答案）。
   * 配色按底色分两套：浅底（玻璃/卡通/奶油）用深色字，
   * 原来统一用 var(--color-palette-cfd8e8) —— 在 var(--color-palette-eef1f7) 上只有 1.27:1，等于没写。
   */
  font-size: 12px;
  color: var(--color-palette-cfd8e8);
  background: rgb(20 28 44 / 60%);
  border: 1px solid rgb(255 255 255 / 12%);
  border-radius: 12px;
  backdrop-filter: blur(10px);
  pointer-events: none;
}

/*
 * 浅色主题的浮层配色：浅底上用深字 + 近白底。
 *
 * 同一份 token（var(--color-palette-cfd8e8) / rgb(20 28 44 / 60%)）在浅底上对比度不足 ——
 * 实测 hint 1.27:1（玻璃）、1.32:1（奶油），夜景 12.15:1 才是正常的。
 * 这里给浅底一套：文字 var(--color-palette-3a4763) 对 var(--color-palette-eef1f7) 约 8.1:1，浮层底色用白 78% 保住底图可见。
 */
.v3d.is-glass,
.v3d.is-cartoon,
.v3d.is-cream {
  .v3d__hint,
  .v3d__spec,
  .v3d__wallctl {
    color: var(--color-palette-3a4763);
    background: rgb(255 255 255 / 84%);
    border-color: rgb(28 27 46 / 12%);
  }

  /* 滑块轨道等原生控件在浅底上要压一档，否则白得看不见 */
  .v3d__wallctl-range {
    accent-color: var(--color-palette-2157ac);
  }
}

/*
 * 墙体透明度滑块。
 *
 * 位置：画布右上角，但要同时避开两块浮层 ——
 *  - 顶部场景条 .pv-scenes（top:14，高约 47，左右都占满）
 *  - 楼层切换 .floor-switcher（演示页里被下移到 top:76 / right:14，竖排宽约 48）
 * 所以落在 top:76 / right:74：紧贴楼层切换左侧，仍在右上角区域，互不遮挡。
 * z-index 7 与楼层切换同级、低于左侧信息栏（9），不与父级浮层抢层级。
 */
.v3d__wallctl {
  display: flex;
  position: absolute;
  top: 76px;
  right: 74px;
  z-index: 7;
  gap: 8px;
  align-items: center;
  padding: 6px 10px;
  font-size: 11px;
  color: var(--color-palette-cfd8e8);
  background: rgb(20 28 44 / 62%);
  border: 1px solid rgb(255 255 255 / 12%);
  border-radius: 10px;
  backdrop-filter: blur(10px);
  /* 允许拖动：父级 hint/spec 都是 pointer-events:none，这里必须显式打开 */
  pointer-events: auto;
  user-select: none;
}

.v3d__wallctl-label {
  letter-spacing: 1px;
  opacity: 0.85;
}

.v3d__wallctl-range {
  width: 92px;
  height: 14px;
  cursor: pointer;
  accent-color: var(--color-palette-6ea8ff);
  /* 触屏上滑块容易被画布手势吃掉，这里单独声明 */
  touch-action: none;
}

.v3d__wallctl-val {
  min-width: 30px;
  font-variant-numeric: tabular-nums;
  text-align: right;
  opacity: 0.75;
}

.v3d__hover {
  position: fixed;
  z-index: 30;
  max-width: 220px;
  padding: 5px 10px;
  font-size: 12px;
  color: var(--color-palette-e8eef8);
  background: rgb(20 28 44 / 82%);
  border: 1px solid rgb(255 255 255 / 16%);
  border-radius: 8px;
  box-shadow: 0 6px 20px rgb(8 14 28 / 28%);
  backdrop-filter: blur(10px);
  pointer-events: none;
}

.v3d__fallback {
  position: absolute;
  /* 场景条高约 47px 且 z-index 6，原来 top:14 完全被它盖住 */
  top: 72px;
  z-index: 8;
  left: 50%;
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--color-palette-ffd591);
  background: rgb(48 34 16 / 82%);
  border: 1px solid rgb(255 190 90 / 30%);
  border-radius: 8px;
  transform: translateX(-50%);
}
</style>
