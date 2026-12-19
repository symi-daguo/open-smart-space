<template>
  <!--
    没有方案 id 时不要渲染画布。

    改之前：从侧边栏「方案设计器」直接进来，界面会显示成「未命名方案 + 0 房间」——
    看起来像一个正常的空方案，实际 planId 是空的。用户会继续点保存/演示/新建房间，
    每个动作都在 useDesigner/useDesignerEdit 里各自弹一条「缺少方案 id」的 toast，
    3 秒后消失，人完全不知道下一步该干什么。

    现在：整页替换成引导，只留「去方案列表」一个动作，不给任何会失败的按钮。
  -->
  <PlanRequiredGuide v-if="!planId" subject="方案设计器" entry-name="设计器 / 继续设计" />

  <div v-else class="designer-page" v-loading="loading">
    <DesignerToolbar
      :plan-name="data?.planName"
      :plan-no="data?.planNo"
      :customer-name="data?.customerName"
      :plan-id="planId"
      :floorplans="data?.floorplans || []"
      :active-floorplan-id="activeFloorplanId"
      :zoom="zoom"
      :dirty="dirty"
      :saving="saving"
      :mode="mode"
      v-model:wall-material="wallMaterial"
      v-model:wall-thickness="wallThickness"
      @floorplan-change="switchFloorplan"
      @zoom-in="canvasRef?.zoomBy(1.2)"
      @zoom-out="canvasRef?.zoomBy(1 / 1.2)"
      @fit="canvasRef?.fit()"
      @save="saveAll"
      @back="back"
      @add-floorplan="addFloorplan"
      @delete-floorplan="removeFloorplan"
      @toggle-wall-mode="toggleWallMode"
      @start-calibrate="startCalibrate"
      @open-viewer="openViewer"
      @open-deck="openDeck"
    />

    <div class="designer-body">
      <PointPalette v-model:pointType="pointType" :pending-items="pendingItems" />

      <div class="canvas-wrap">
        <DesignerCanvas
          ref="canvasRef"
          :floorplan="activeFloorplan"
          :rooms="activeRooms"
          :items="activeItems"
          :walls="activeWalls"
          :wall-preview="wallPreview"
          :wall-anchor-point="wallAnchorPoint"
          :wall-material="wallMaterial"
          :wall-thickness="wallThickness"
          :current-floorplan-id="activeFloorplanId"
          @select-wall="selectWall"
          :selected-type="selection.type"
          :selected-id="selection.id"
          :mode="mode"
          v-model:zoom="zoom"
          v-model:pan="pan"
          @select="select"
          @clear-select="clearSelect"
          @drop-point="dropPoint"
          @move-item="moveItem"
          @move-room="moveRoom"
          @shape-done="shapeDone"
          @calibrate-done="edit.calibrateDone"
          @wall-segment="wallSegment"
          @cancel-draw="exitDraw"
          @image-loaded="imageLoaded"
        />

        <!-- 楼层切换器：竖排 3F/2F/1F/B1/ALL，比顶部下拉少一次点击且能一眼看到有几层 -->
        <FloorSwitcher
          :floorplans="data?.floorplans || []"
          :active-id="activeFloorplanId"
          :show-all="showAllFloors"
          @pick="pickFloor"
          @pick-all="pickAllFloors"
        />
      </div>

      <DesignerInspector
        :selected-item="selectedItem"
        :selected-room="selectedRoom"
        :selected-wall="selectedWall"
        :creating="creating"
        :mode="mode"
        :suggested-area="suggestedArea"
        :room-count="roomCount"
        :item-count="itemCount"
        :pending-count="pendingItems.length"
        :unplaced-rooms="unplacedRooms"
        :type-stats="typeStats"
        :room-name="itemRoomName"
        :item-domain="selectedItem?.deviceDomain"
        v-model:rotation="rotationDraft"
        @rotation-change="rotationChange"
        @room-save="roomSave"
        @room-draw="roomDraw"
        @delete-room="removeRoom"
        @delete-item="removeItem"
        @style-applied="load(false)"
        @render-applied="load(false)"
        @imported="load(true)"
        @bind-device="bindDevice"
        @item-style="saveStyle"
        @device-changed="refreshDevices"
        @cancel-create="cancelCreate"
        @start-create="startCreate"
        @attach-room="attachRoom"
        @wall-update="updateWall"
        @wall-delete="removeSelectedWall"
        @opening-add="addOpening"
        @opening-toggle="toggleOpening"
        @opening-delete="removeOpening"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 方案设计器（户型图 + 点位布置）
 *
 * 这个文件只做布局与事件转发：状态与写操作在 useDesigner.ts，
 * 画布渲染在 DesignerCanvas.vue，指针交互在 useCanvasPointer.ts。
 *
 * 缩放/平移放在页面级状态而不是画布内部：切换楼层、增删房间后重新拉数据时
 * 视图不能被重置 —— 用户刚调好的视角，一存盘就跳回原点是最烦的体验。
 */
import { computed, onMounted, onBeforeUnmount, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import DesignerToolbar from './DesignerToolbar.vue'
import DesignerCanvas from './DesignerCanvas.vue'
import DesignerInspector from './DesignerInspector.vue'
import PointPalette from './PointPalette.vue'
import FloorSwitcher from './FloorSwitcher.vue'
import {
  bindItemDevice,
  deleteOpening,
  deleteWall,
  saveItemStyle,
  saveOpening,
  saveWall
} from '@/api/saas/plan/designer'
import PlanRequiredGuide from '../PlanRequiredGuide.vue'
import { openPlanDeck } from '../openPlanDeck'
import { useDesigner } from './useDesigner'
import { useDesignerEdit } from './useDesignerEdit'

defineOptions({ name: 'SaasPlanDesigner' })

const designer = useDesigner()
const edit = useDesignerEdit(designer)
const message = useMessage()
const router = useRouter()

/**
 * 进入「标定比例尺」模式
 *
 * 进模式后画布光标变十字，用户拉一条线，松开时 calibrateDone 会弹出「这条线实际多少米」。
 * 直接填数字（原来的做法）用户不知道该填什么，结果就是面积永远空着、只能手填。
 */
const startCalibrate = () => {
  if (!activeFloorplanId.value) {
    message.warning('请先添加户型图，再标定比例尺')
    return
  }
  mode.value = 'calibrate'
  message.info('请在图上拉一条你知道实际长度的线（例如一堵 3.6 米的墙）')
}

const {
  loading,
  data,
  planId,
  activeFloorplanId,
  zoom,
  pan,
  selection,
  mode,
  pointType,
  creating,
  dirty,
  saving,
  rotationDraft,
  canvasRef,
  activeFloorplan,
  activeRooms,
  activeWalls,
  activeItems,
  pendingItems,
  selectedRoom,
  selectedItem,
  selectedWall,
  unplacedRooms,
  roomCount,
  itemCount,
  typeStats,
  suggestedArea,
  load,
  switchFloorplan,
  showAllFloors,
  pickFloor,
  pickAllFloors,
  select,
  clearSelect,
  startCreate,
  cancelCreate,
  exitDraw,
  addFloorplan,
  removeFloorplan,
  imageLoaded,
  back
} = designer

const {
  attachRoom,
  dropPoint,
  moveItem,
  moveRoom,
  roomDraw,
  shapeDone,
  roomSave,
  removeRoom,
  removeItem,
  rotationChange,
  saveAll
} = edit

/**
 * 选中点位所在的房间名
 *
 * 绑定设备时要按它过滤实体。选中的是房间时 roomId 为空，
 * 这时不传，绑定面板退回「全部设备」—— 房间本身不绑实体。
 */
const itemRoomName = computed(() => {
  const roomId = selectedItem.value?.roomId
  if (!roomId) {
    return ''
  }
  return activeRooms.value.find((r) => r.id === roomId)?.name || ''
})

/**
 * 绑定 / 解绑真实设备
 *
 * 绑定后立刻重拉一次数据，让后端算好的 deviceVisual 生效 ——
 * 不重拉的话画布上还是旧状态，用户会以为没绑上。
 */
const bindDevice = async (deviceId: number | null) => {
  const item = selectedItem.value
  if (!item?.id) {
    return
  }
  await bindItemDevice(item.id, deviceId)
  await load(false)
  ElMessage.success(deviceId ? '已关联设备' : '已取消关联')
}

/** 保存点位外观（图标 / 尺寸） */
const saveStyle = async (style: { iconKey?: string; pointSize?: number }) => {
  const item = selectedItem.value
  if (!item?.id) {
    return
  }
  try {
    await saveItemStyle(item.id, style.iconKey, style.pointSize)
    await load(false)
  } catch (err: any) {
    // 不吞异常：图标换失败时用户必须知道「这次改没存上」，否则刷新后图标会变回去
    ElMessage.error(err?.message || '图标/尺寸保存失败，请重试')
  }
}

/**
 * 设备参数下发后刷新
 *
 * 不重拉整张图（会打断当前选中），只重拉数据并保持选中 —— load(false) 内部
 * 就是「静默刷新」，选中态由 id 维持。
 */
const refreshDevices = async () => {
  await load(false)
}

/** 用方法而不是模板里直接赋值：ref 在模板中赋值的行为随版本有差异，显式写最稳 */

/**
 * 键盘快捷键：+ / - 缩放、0 适应窗口
 *
 * 只在画布页生效，且输入框里不拦（否则在改房间名时打 0 会被吃掉）。
 * 这是"缩放后快速操作"的成本最低一环 —— 不用每次都去点按钮。
 */
const onKeydown = (e: KeyboardEvent) => {
  const target = e.target as HTMLElement
  const tag = target?.tagName?.toLowerCase()
  if (tag === 'input' || tag === 'textarea' || target?.isContentEditable) {
    return
  }
  if (e.metaKey || e.ctrlKey) {
    // Ctrl/⌘ + 0 交给浏览器重置缩放，不抢
    return
  }
  if (e.key === '+' || e.key === '=') {
    canvasRef.value?.zoomBy(1.2)
    e.preventDefault()
  } else if (e.key === '-' || e.key === '_') {
    canvasRef.value?.zoomBy(1 / 1.2)
    e.preventDefault()
  } else if (e.key === '0') {
    canvasRef.value?.fit()
    e.preventDefault()
  }
}

// ==================== 画墙 ====================

/** 新墙的材质与厚度（工具栏当前选择） */
const wallMaterial = ref('drywall')
const wallThickness = ref(6)

/** 预览线：锚点 → 鼠标，由画布内部状态驱动 */
const wallPreview = computed(() => {
  const anchor = canvasRef.value?.wallAnchor
  const cursor = canvasRef.value?.wallCursor
  if (!anchor || !cursor) {
    return null
  }
  return { x1: anchor.x, y1: anchor.y, x2: cursor.x, y2: cursor.y }
})

const wallAnchorPoint = computed(() => canvasRef.value?.wallAnchor || null)

/**
 * 点墙：走通用 selection（同一时刻只选中一个对象）
 *
 * 不用独立的 ref：独立 ref 和 selection 会不同步 —— 点了墙再点房间，
 * 属性面板会同时拿到 selectedWall 和 selectedRoom，显示哪一个全看模板顺序。
 */
const selectWall = (wall: any) => select({ type: 'wall', id: wall.id })

/** 退出画墙模式并清掉锚点（锚点在画布内部，模式切走后必须显式清） */
const stopWall = () => {
  canvasRef.value?.endWall()
  exitDraw()
}

/**
 * 工具栏「画墙」开关
 *
 * 再点一次退出，而不是只负责进入 —— 连续画墙时鼠标一直在画布上，
 * 手上不想为了退出再跑一趟工具栏；快捷键 Esc 也走同一条路。
 */
/** 打开演示视图（同一份数据，只读 + 就地控） */
const openViewer = () => {
  const id = String(data.value?.planId || '')
  if (!id) {
    ElMessage.warning('缺少方案 id')
    return
  }
  router.push({ path: '/plan/viewer', query: { id } })
}

/** 打开 HTML 演示册：自动取/建分享 token 后新窗口打开 */
const openDeck = () => openPlanDeck(data.value?.planId || planId.value)

/** 无 id 时的唯一出口：把用户送到能选方案的地方 */

const goPlanList = () => router.push({ path: '/plan/plan' })


const toggleWallMode = () => {
  if (mode.value === 'draw-wall') {
    stopWall()
    return
  }
  exitDraw()
  clearSelect()
  mode.value = 'draw-wall'
}

/**
 * 落一段墙：立刻写库
 *
 * 不攒着等「保存全部」——墙是结构数据，攒到最后一次性写，
 * 中途误操作或关页面就全丢了，而且用户看不到自己画的东西。
 */
const wallSegment = async (seg: { x1: number; y1: number; x2: number; y2: number }) => {
  const fpId = activeFloorplanId.value
  if (!fpId || !data.value) {
    return
  }
  try {
    await saveWall({
      planId: data.value.planId,
      floorplanId: fpId,
      x1: seg.x1,
      y1: seg.y1,
      x2: seg.x2,
      y2: seg.y2,
      wallType: 1,
      material: wallMaterial.value,
      thicknessPx: wallThickness.value,
      // 新墙默认不透明、1.3m 矮墙高（等轴测 3D 会用它挤墙体）；颜色留空 = 跟随材质
      opacity: 1,
      heightM: 1.3
    })
    await load(false)
  } catch (err: any) {
    ElMessage.error(err?.message || '墙体保存失败')
  }
}

/** 改选中墙的材质 / 厚度 / 类型：只传改动的字段，坐标原样回传（后端要求必填） */
const updateWall = async (patch: {
  material?: string
  thicknessPx?: number
  wallType?: number
  color?: string
  opacity?: number
  heightM?: number
  realThicknessM?: number | null
}) => {
  const wall = selectedWall.value
  if (!wall || !data.value) {
    return
  }
  try {
    await saveWall({
      id: wall.id,
      planId: data.value.planId,
      floorplanId: wall.floorplanId,
      x1: wall.x1,
      y1: wall.y1,
      x2: wall.x2,
      y2: wall.y2,
      wallType: patch.wallType ?? wall.wallType ?? 1,
      material: patch.material ?? wall.material ?? 'drywall',
      thicknessPx: patch.thicknessPx ?? wall.thicknessPx ?? 6,
      // 「清空」必须能写进去：后端 update 分支用 UpdateWrapper 显式 set，
      // 所以这里 realThicknessM 可以传 null（updateById 会跳过 null 导致清不掉）
      realThicknessM: patch.realThicknessM !== undefined ? patch.realThicknessM : (wall.realThicknessM ?? null),
      color: patch.color !== undefined ? patch.color : (wall.color ?? ''),
      opacity: patch.opacity ?? Number(wall.opacity ?? 1),
      heightM: patch.heightM ?? Number(wall.heightM ?? 1.3)
    })
    await load(false)
  } catch (err: any) {
    ElMessage.error(err?.message || '墙体更新失败')
  }
}

const removeSelectedWall = async () => {
  const wall = selectedWall.value
  if (!wall) {
    return
  }
  try {
    await message.delConfirm('删除这段墙？墙上的门窗开口会一起删除，但点位不受影响。')
  } catch {
    return
  }
  try {
    await deleteWall(wall.id)
    clearSelect()
    await load(false)
    ElMessage.success('墙段已删除')
  } catch (err: any) {
    ElMessage.error(err?.message || '删除失败')
  }
}

/** 在选中墙的中点加一个门/窗/洞（offsetRatio 0.5 = 居中，之后可以拖位置） */
const addOpening = async (openingType: 1 | 2 | 3) => {
  const wall = selectedWall.value
  if (!wall || !data.value) {
    return
  }
  try {
    await saveOpening({
      planId: data.value.planId,
      wallId: wall.id,
      openingType,
      offsetRatio: 0.5,
      // 宽度按墙长取 1/4，夹在 28~80px：太窄看不出，太宽会把整段墙吃成洞
      widthPx: Math.min(80, Math.max(28, Math.round(Math.hypot(Number(wall.x2) - Number(wall.x1), Number(wall.y2) - Number(wall.y1)) / 4))),
      // 门默认关着：光照与热力图都按「关」算，这是更保守也更容易解释的默认值
      manualState: 0
    })
    await load(false)
  } catch (err: any) {
    ElMessage.error(err?.message || '添加门窗失败')
  }
}

/** 手开门 / 手关门：只改 manualState，绑了门磁时后端以门磁为准 */
const toggleOpening = async (op: any) => {
  const wall = selectedWall.value
  if (!wall || !data.value) {
    return
  }
  try {
    await saveOpening({
      id: op.id,
      planId: data.value.planId,
      wallId: wall.id,
      openingType: op.openingType ?? 1,
      offsetRatio: op.offsetRatio ?? 0.5,
      widthPx: op.widthPx ?? 40,
      deviceId: op.deviceId ?? null,
      manualState: op.open ? 0 : 1
    })
    await load(false)
  } catch (err: any) {
    ElMessage.error(err?.message || '开合切换失败')
  }
}

const removeOpening = async (op: any) => {
  try {
    await deleteOpening(op.id)
    await load(false)
  } catch (err: any) {
    ElMessage.error(err?.message || '删除门窗失败')
  }
}

onMounted(() => {
  load(true)
  window.addEventListener('keydown', onKeydown)
})
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<style lang="scss" scoped>
.designer-page {
  display: flex;
  flex-direction: column;
  /* 高度必须扣掉「框架顶栏 85px + 内容区上下 padding 20px」= 105px。
     原来写 84px 是凭感觉估的，实测少扣 21px：
     designer-page 高 816、top 105、bottom 921，比视口 900 多出 21——
     于是外层 el-scrollbar（高 815）被撑出滚动条，
     整页跟着滚，左侧产品面板的分页器就掉到视口外了。
     顶栏是固定高度（不随视口变化），所以这个 105 在各分辨率下都成立。
     用 height 而不是 max-height：设计器本来就该占满内容区，
     三栏各自内部滚动，整页永远不滚。 */
  height: calc(100vh - 105px);
  max-height: calc(100vh - 105px);
  overflow: hidden;
  background: var(--surface-subtle);
}

.designer-body {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

/* 左右两栏都必须 min-height:0（否则内容会把它们撑出父容器），
   但 overflow 只在这里管左侧：
   左侧 PointPalette 是「flex column + 内部 .prod-list 滚动」的双层结构，
   外层再给 auto 会形成两条滚动条，内层列表滚不到底、分页器被挤出视口。
   右侧 DesignerInspector 自己写了 overflow-y:auto，
   这里若也写 overflow 会因选择器优先级更高而覆盖掉它 —— 房间一多就滚不动。
   所以右侧只给 min-height:0，overflow 交还给它自己。 */
.designer-body > :first-child {
  flex-shrink: 0;
  overflow: hidden;
  min-height: 0;
}

.designer-body > :last-child {
  flex-shrink: 0;
  min-height: 0;
}

.canvas-wrap {
  position: relative;
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}

/* ============ 窄屏适配（手机 / 竖屏平板） ============
   实测 500px 宽时的惨状：
     左栏 208 + 右栏 240 = 448，画布只剩 12px —— 等于没有画布
     工具栏内容 520+118 宽，跑到 698，整段在屏幕外被 overflow 裁掉
   设计器在手机上确实不适合精细绘图，但至少要「能看、能加房间、能缩放」，
   所以窄屏的策略是：砍掉右侧统计（信息性内容），保住画布与产品列表。 */
@media (max-width: 900px) {
  /* 右侧「方案统计」在手机上直接隐藏：
     它是辅助信息（房间/点位计数、未放置清单），而它的宽度正好等于画布需要的宽度 */
  .designer-body > :last-child {
    display: none;
  }

  /* 左栏收窄到能看清产品名的最小宽度，把省下的都留给画布 */
  .point-palette {
    width: 168px;
    min-width: 168px;
    max-width: 168px;
    padding: 8px;
  }

  /* 三栏变两栏后，画布拿到剩余全部宽度 */
  .canvas-wrap {
    flex: 1;
    min-width: 120px;
  }
}

/* 极窄（< 640）：产品列表也很挤，退化成可横滑的两段式——
   这一档只保证「能操作」，不追求好看 */
@media (max-width: 640px) {
  .point-palette {
    width: 148px;
    min-width: 148px;
    max-width: 148px;
  }
}
</style>
