<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <aside class="designer-inspector">
    <!-- 〇、选中墙段：材质 / 厚度 / 门窗 -->
    <template v-if="selectedWall">
      <div class="ins-title">墙段</div>

      <div class="ins-row">
        <span class="ins-label">材质</span>
        <el-select
          :model-value="selectedWall.material || 'drywall'"
          size="small"
          class="ins-select"
          @update:model-value="(v) => emit('wall-update', { material: v as string })"
        >
          <el-option v-for="m in WALL_MATERIALS" :key="m.value" :label="m.label" :value="m.value" />
        </el-select>
      </div>

      <div class="ins-row">
        <span class="ins-label">类型</span>
        <el-select
          :model-value="selectedWall.wallType ?? 1"
          size="small"
          class="ins-select"
          @update:model-value="(v) => emit('wall-update', { wallType: Number(v) })"
        >
          <el-option v-for="t in WALL_TYPES" :key="t.value" :label="t.label" :value="t.value" />
        </el-select>
      </div>

      <div class="ins-row">
        <span class="ins-label">厚度</span>
        <el-slider
          :model-value="selectedWall.thicknessPx ?? 6"
          :min="2"
          :max="24"
          :step="1"
          class="ins-slider"
          @change="(v) => emit('wall-update', { thicknessPx: Number(v) })"
        />
        <span class="ins-value">{{ selectedWall.thicknessPx ?? 6 }}px</span>
      </div>

      <!-- 颜色：默认跟随材质，可覆盖。原来颜色写死在代码里且是深灰近黑，用户说「墙体设计有问题」 -->
      <div class="ins-row">
        <span class="ins-label">颜色</span>
        <el-color-picker
          :model-value="selectedWall.color || wallMaterialColor"
          size="small"
          :predefine="WALL_PRESET_COLORS"
          @change="(v) => emit('wall-update', { color: (v as string) || '' })"
        />
        <el-button
          v-if="selectedWall.color"
          link
          size="small"
          title="清掉自定义颜色，回到材质的建议色"
          @click="emit('wall-update', { color: '' })"
        >
          跟随材质
        </el-button>
        <span v-else class="ins-value">跟随材质</span>
      </div>

      <!-- 透明度：半透明能看穿到下层墙与底图线条，多楼层叠放时特别有用 -->
      <div class="ins-row">
        <span class="ins-label">透明度</span>
        <el-slider
          :model-value="Math.round((selectedWall.opacity ?? 1) * 100)"
          :min="10"
          :max="100"
          :step="5"
          class="ins-slider"
          @change="(v) => emit('wall-update', { opacity: Number(v) / 100 })"
        />
        <span class="ins-value">{{ Math.round((selectedWall.opacity ?? 1) * 100) }}%</span>
      </div>

      <!-- 墙高与真实厚度：2D 不用，等轴测 3D 挤墙体和热力图算衰减要用 -->
      <div class="ins-row">
        <span class="ins-label">墙高</span>
        <el-input-number
          :model-value="Number(selectedWall.heightM ?? 1.3)"
          :min="0.6"
          :max="3.2"
          :step="0.05"
          :precision="2"
          size="small"
          controls-position="right"
          class="w-100px"
          @change="(v) => emit('wall-update', { heightM: Number(v) || 1.3 })"
        />
        <span class="ins-value">m</span>
      </div>

      <div class="ins-row">
        <span class="ins-label">真实厚度</span>
        <el-input-number
          :model-value="selectedWall.realThicknessM == null ? undefined : Number(selectedWall.realThicknessM)"
          :min="0.02"
          :max="0.6"
          :step="0.01"
          :precision="2"
          size="small"
          controls-position="right"
          placeholder="未标定"
          class="w-100px"
          @change="(v) => emit('wall-update', { realThicknessM: v == null ? null : Number(v) })"
        />
        <span class="ins-value">m</span>
      </div>

      <div class="ins-hint">
        长度 {{ wallLength }} px｜显示厚度 {{ selectedWall.thicknessPx ?? 6 }}px 只决定画布上多粗，
        <strong>真实厚度</strong>才参与热力图衰减计算；材质选错，热力图结论就会错。
      </div>

      <div class="ins-sub">门窗开口（{{ (selectedWall.openings || []).length }}）</div>
      <div v-if="(selectedWall.openings || []).length" class="opening-list">
        <div v-for="op in selectedWall.openings" :key="op.id" class="opening-item">
          <span class="op-type">{{ openingLabel(op.openingType) }}</span>
          <!-- 点状态标签直接切换开合：这是改「光会不会透过去」最快的一条路 -->
          <el-tag
            size="small"
            :type="op.open ? 'success' : 'info'"
            class="op-state"
            :title="op.deviceId ? '已绑门磁，开合以门磁实际状态为准' : '点击切换手动开合'"
            @click="emit('opening-toggle', op)"
          >
            {{ op.stateText || (op.open ? '开' : '关') }}
          </el-tag>
          <el-button link size="small" type="danger" @click="emit('opening-delete', op)">
            <Icon icon="ep:delete" />
          </el-button>
        </div>
      </div>
      <div v-else class="ins-hint">这段墙上还没有门窗。门的开合决定灯的光能不能照进隔壁房间。</div>

      <div class="ins-op-btns">
        <el-button size="small" @click="emit('opening-add', 1)">
          <Icon icon="ep:plus" class="mr-4px" />门
        </el-button>
        <el-button size="small" @click="emit('opening-add', 2)">
          <Icon icon="ep:plus" class="mr-4px" />窗
        </el-button>
        <el-button size="small" @click="emit('opening-add', 3)">
          <Icon icon="ep:plus" class="mr-4px" />洞
        </el-button>
      </div>

      <el-button type="danger" plain size="small" class="ins-block mt-8px" @click="emit('wall-delete')">
        删除墙段
      </el-button>
    </template>

    <!-- 一、选中点位：产品信息 + 旋转 + 删除 -->
    <template v-else-if="selectedItem">
      <div class="ins-title">
        <el-icon :size="14" :color="pointTypeMeta(selectedItem.pointType).color">
          <component :is="pointIcon(selectedItem.pointType)" />
        </el-icon>
        <span>{{ selectedItem.productName || '未命名产品' }}</span>
      </div>

      <el-descriptions :column="1" size="small" border>
        <el-descriptions-item label="型号">{{ selectedItem.productModel || '—' }}</el-descriptions-item>
        <el-descriptions-item label="数量">
          {{ selectedItem.quantity || 1 }} {{ selectedItem.unit || '个' }}
        </el-descriptions-item>
        <el-descriptions-item label="折后单价">¥{{ money(selectedItem.finalPrice) }}</el-descriptions-item>
        <el-descriptions-item label="类型">{{ pointTypeMeta(selectedItem.pointType).label }}</el-descriptions-item>
        <el-descriptions-item label="坐标">
          {{ Math.round(Number(selectedItem.posX) || 0) }}, {{ Math.round(Number(selectedItem.posY) || 0) }}
        </el-descriptions-item>
      </el-descriptions>

      <!--
        图标：放在基础信息之后的第一屏位置。
        原来它排在「关联设备」和状态控制面板下面，用户滚不到就以为「没有换图标这回事」。

        绑了设备的点位不显示选择器：画布此时画的是 DeviceVisual2D 的状态图形，
        图标不参与渲染，给个假入口只会让人点了没反应。这里直接说明原因。
      -->
      <div class="ins-row">
        <span class="ins-label">图标</span>
        <PointIconPicker
          v-if="!selectedItem.deviceId"
          :model-value="selectedItem.iconKey || ''"
          :point-type="selectedItem.pointType ?? 8"
          class="ins-icon-picker"
          @update:model-value="(v) => emit('item-style', { iconKey: v })"
        />
        <span v-else class="ins-value">已绑定设备</span>
      </div>
      <div v-if="!selectedItem.deviceId" class="ins-hint">
        点选图标即更换并自动保存；不选则按「类型」使用默认图标。绑定的设备若显示状态图形，需先解绑才能换图标。
      </div>

      <div class="ins-row">
        <span class="ins-label">旋转</span>
        <el-slider
          :model-value="rotation"
          :min="0"
          :max="350"
          :step="10"
          class="ins-slider"
          @update:model-value="(v) => emit('update:rotation', Number(v))"
          @change="emit('rotation-change')"
        />
        <span class="ins-value">{{ rotation }}°</span>
      </div>

      <!--
        关联真实设备：绑定后画布上这个点位会显示设备真实状态

        默认**只列这个房间里的实体** —— 一户上百个实体，全列出来要在一堆
        「light.xxx」「switch.xxx」里翻，而实际要绑的几乎总是同房间那一台。
        房间里的都列完了还没找到（有些 HA 实体没归房间），再点「全部设备」。
      -->
      <div class="ins-row">
        <span class="ins-label">关联设备</span>
        <el-select
          :model-value="selectedItem.deviceId ?? null"
          filterable
          remote
          clearable
          size="small"
          :placeholder="deviceScope === 'room' ? '搜索本房间的设备' : '搜索全部设备'"
          :remote-method="searchDevices"
          :loading="deviceLoading"
          class="ins-select"
          @update:model-value="(v) => emit('bind-device', (v as number) ?? null)"
          @visible-change="(v: boolean) => v && searchDevices('')"
        >
          <el-option
            v-if="roomEmptyFallback"
            key="__room-empty"
            label="本房间没有实体，已列出全部设备"
            value="__room-empty"
            disabled
          />
          <el-option
            v-for="d in deviceOptions"
            :key="d.id"
            :label="d.friendlyName || d.entityId"
            :value="d.id"
          >
            <span class="ins-device-name">{{ d.friendlyName || d.entityId }}</span>
            <span class="ins-device-domain">{{ d.domain }}</span>
            <!--
              不兼容的实体也允许选（HA 的建模千差万别，硬拦会让人明明有实体却绑不上），
              但要当场说清后果：绑上去会少哪些能力。
            -->
            <span
              v-if="compatibilityHint(itemDomain, d.domain)"
              class="ins-device-warn"
              :title="compatibilityHint(itemDomain, d.domain)"
            >
              {{ compatibility(itemDomain, d.domain) === COMPAT_NONE ? '不匹配' : '能力降级' }}
            </span>
          </el-option>
        </el-select>
      </div>

      <div class="ins-row ins-row--tight">
        <span class="ins-label" />
        <div class="ins-scope">
          <el-radio-group v-model="deviceScope" size="small" @change="searchDevices('')">
            <el-radio-button value="room">本房间{{ roomName ? `（${roomName}）` : '' }}</el-radio-button>
            <el-radio-button value="all">全部设备</el-radio-button>
          </el-radio-group>
        </div>
      </div>
      <div v-if="selectedItem.deviceVisual" class="ins-device-state">
        <el-tag :type="selectedItem.deviceVisual.available === false ? 'info' : 'success'" size="small">
          {{ selectedItem.deviceVisual.stateText || '—' }}
        </el-tag>
        <span v-if="selectedItem.deviceVisual.unavailableReason" class="ins-device-reason">
          {{ selectedItem.deviceVisual.unavailableReason }}
        </span>
      </div>
      <div v-else-if="selectedItem.deviceId" class="ins-device-state">
        <el-tag type="warning" size="small">设备已删除或不可读</el-tag>
      </div>
      <div v-else class="ins-device-state">
        <el-tag type="info" size="small" title="没有绑定 HA 实体，控制在本地生效">
          本地模拟（未绑定实体）
        </el-tag>
      </div>

      <!-- 设备参数：开关 / 亮度 / 色温 / 开合 / 温度，直接下发到 HA -->
      <!-- 没绑实体也能控（HA 是可选能力）：source=local 时走后端本地状态接口 -->
      <DeviceControlPanel
        v-if="selectedItem.deviceVisual"
        :visual="selectedItem.deviceVisual"
        :device-id="selectedItem.deviceId"
        :item-id="selectedItem.id"
        :source="selectedItem.deviceVisual.source || (selectedItem.deviceId ? 'ha' : 'local')"
        @changed="emit('device-changed')"
      />

      <!-- 图标已上移到基础信息区，见前面的「图标」行 -->

      <div class="ins-row">
        <span class="ins-label">尺寸</span>
        <el-slider
          :model-value="selectedItem.pointSize ?? 22"
          :min="16"
          :max="64"
          :step="2"
          class="ins-slider"
          @change="(v) => emit('item-style', { pointSize: Number(v) })"
        />
        <span class="ins-value">{{ selectedItem.pointSize ?? 22 }}px</span>
      </div>

      <!-- 灯点位：照明参数覆盖（光通量 / 功率 / 光束角 / 色温） -->
      <template v-if="isLamp">
        <div class="ins-sub">
          照明参数
          <el-tag size="small" :type="lampSourceTag" class="ml-4px">{{ lampSourceLabel }}</el-tag>
        </div>
        <div class="ins-row">
          <span class="ins-label">光通量</span>
          <el-input-number
            v-model="draft.fluxLm"
            :min="0"
            :step="50"
            controls-position="right"
            size="small"
            class="w-100px"
            @change="commitLampParams"
          />
          <span class="ins-value">lm</span>
        </div>
        <div class="ins-row">
          <span class="ins-label">功率</span>
          <el-input-number
            v-model="draft.powerW"
            :min="0"
            :step="1"
            controls-position="right"
            size="small"
            class="w-100px"
            @change="commitLampParams"
          />
          <span class="ins-value">W</span>
        </div>
        <div class="ins-row">
          <span class="ins-label">光束角</span>
          <el-input-number
            v-model="draft.beamAngleDeg"
            :min="5"
            :max="180"
            :step="5"
            controls-position="right"
            size="small"
            class="w-100px"
            @change="commitLampParams"
          />
          <span class="ins-value">°</span>
        </div>
        <div class="ins-row">
          <span class="ins-label">色温</span>
          <el-input-number
            v-model="draft.colorTempK"
            :min="2000"
            :max="10000"
            :step="100"
            controls-position="right"
            size="small"
            class="w-100px"
            @change="commitLampParams"
          />
          <span class="ins-value">K</span>
        </div>
        <el-button link size="small" @click="resetLampParams">恢复产品默认</el-button>
      </template>

      <!-- AP 点位：WiFi 参数（发射功率 / 频段 / 信道 / 天线增益） -->
      <template v-if="isAp">
        <div class="ins-sub">WiFi 参数</div>
        <div class="ins-row">
          <span class="ins-label">发射功率</span>
          <el-input-number
            v-model="draft.txPowerDbm"
            :min="-10"
            :max="30"
            :step="1"
            controls-position="right"
            size="small"
            class="w-100px"
            @change="commitApParams"
          />
          <span class="ins-value">dBm</span>
        </div>
        <div class="ins-row">
          <span class="ins-label">频段</span>
          <el-select v-model="draft.band" size="small" class="ins-select" @update:model-value="commitApParams">
            <el-option label="2.4 GHz" value="2.4" />
            <el-option label="5 GHz" value="5" />
          </el-select>
        </div>
        <div class="ins-row">
          <span class="ins-label">信道</span>
          <el-input-number
            v-model="draft.channel"
            :min="1"
            :max="161"
            :step="1"
            controls-position="right"
            size="small"
            class="w-100px"
            placeholder="自动"
            @change="commitApParams"
          />
          <span class="ins-value">号</span>
        </div>
        <div class="ins-row">
          <span class="ins-label">天线增益</span>
          <el-input-number
            v-model="draft.antennaGainDbi"
            :min="0"
            :max="12"
            :step="1"
            controls-position="right"
            size="small"
            class="w-100px"
            @change="commitApParams"
          />
          <span class="ins-value">dBi</span>
        </div>
        <el-button link size="small" @click="resetApParams">恢复默认</el-button>
      </template>

      <el-button type="danger" plain size="small" class="ins-block" @click="emit('delete-item')">
        删除点位
      </el-button>
    </template>

    <!-- 二、房间（选中或新建） -->
    <RoomEditor
      v-else-if="selectedRoom || creating"
      :room="selectedRoom"
      :creating="creating"
      :drawing="mode !== 'view'"
      :suggested-area="suggestedArea"
      @save="(v) => emit('room-save', v)"
      @draw="(v) => emit('room-draw', v)"
      @delete="emit('delete-room')"
      @cancel="emit('cancel-create')"
      @room-type="(v) => emit('room-type', v)"
    />

    <!-- 三、什么都没选：方案统计 -->
    <template v-else>
      <div class="ins-title">方案统计</div>
      <div class="stat-row">
        <div class="stat-cell">
          <div class="stat-num">{{ roomCount }}</div>
          <div class="stat-lbl">房间</div>
        </div>
        <div class="stat-cell">
          <div class="stat-num">{{ itemCount }}</div>
          <div class="stat-lbl">点位</div>
        </div>
        <div class="stat-cell">
          <div class="stat-num">{{ pendingCount }}</div>
          <div class="stat-lbl">待放置</div>
        </div>
      </div>

      <div class="ins-sub">按类型</div>
      <div v-if="typeStats.length" class="type-stats">
        <div v-for="t in typeStats" :key="t.value" class="type-stat">
          <el-icon :size="13" :color="t.color"><component :is="pointIcon(t.value)" /></el-icon>
          <span class="ts-label">{{ t.label }}</span>
          <span class="ts-num">{{ t.count }}</span>
        </div>
      </div>
      <div v-else class="ins-hint">还没有点位</div>

      <!-- 未放置房间：PlanEditor 建好的房间没有 floorplan_id，画布上看不见。
           点一下进入绘制模式，画完就把这间房挂到当前楼层上。 -->
      <template v-if="unplacedRooms.length">
        <div class="ins-sub">未放置房间（{{ unplacedRooms.length }}）</div>
        <div class="unplaced-list">
          <div
            v-for="r in unplacedRooms"
            :key="r.id"
            class="unplaced-item"
            @click="emit('attach-room', r)"
          >
            <span class="u-name">{{ r.name }}</span>
            <span class="u-act">放到本层</span>
          </div>
        </div>
      </template>

      <el-button class="ins-block" size="small" @click="emit('start-create')">
        <Icon icon="ep:plus" class="mr-4px" />新建房间
      </el-button>
      <div class="ins-hint">
        从左侧拖产品到画布即可落点。点位靠房间挂到户型图上，所以先选中房间再拖。
      </div>
    </template>
  </aside>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
/** 右侧属性面板：选中点位看属性、选中房间看轮廓、什么都没选看统计 */
import { computed, reactive, ref, watch } from 'vue'
import type { DesignerItem, DesignerOpening, DesignerRoom, DesignerWall } from '@/api/saas/plan/designer'
import { getDevicePage } from '@/api/saas/iot/device'
import { COMPAT_NONE, compatibility, compatibilityHint } from './domainCompat'
import { pointIcon, pointTypeMeta, type PointTypeMeta } from './constants'
import { isApItem, isLampItem, resolveLampParams } from './analysis'
import RoomEditor from './RoomEditor.vue'
import PointIconPicker from './PointIconPicker.vue'
import DeviceControlPanel from './DeviceControlPanel.vue'

const deviceLoading = ref(false)
const deviceOptions = ref<
  { id: number; friendlyName?: string; entityId?: string; domain?: string; roomName?: string }[]
>([])

/** 搜索范围：本房间 / 全部。默认本房间 */
const deviceScope = ref<'room' | 'all'>('room')

/** 本房间查不到实体、已退回全部设备时为 true（下拉里要说明原因） */
const roomEmptyFallback = ref(false)

/**
 * 远程搜索设备
 *
 * 只搜「已同步进系统的真实设备」，不搜虚拟设备 —— 画布上要显示的是这户实际装了的东西。
 *
 * 默认带 roomName 过滤：一户动辄上百个实体，全列出来要在一堆
 * light.xxx / switch.xxx 里翻，而实际要绑的几乎总是同房间那一台。
 * 房间名从点位所属房间来（点位没挂房间时退回全部）。
 */
const searchDevices = async (keyword: string) => {
  deviceLoading.value = true
  roomEmptyFallback.value = false
  try {
    const useRoom = deviceScope.value === 'room' && !!props.roomName
    const data: any = await getDevicePage({
      keyword: keyword?.trim() || undefined,
      roomName: useRoom ? props.roomName! : undefined,
      pageNo: 1,
      pageSize: 50
    })
    let list = data?.list || []
    /*
     * 本房间一条都没有 → 自动退回全部，并标出来
     *
     * HA 同步过来的实体很多**没归房间**（现场部署时没在 HA 里分 area），
     * 这种情况下「本房间」永远是空的。空下拉看起来就是「功能坏了」，
     * 用户不会想到是 HA 没配房间。所以这里自动兜底，并说明原因。
     */
    if (!list.length && useRoom) {
      const all: any = await getDevicePage({
        keyword: keyword?.trim() || undefined,
        pageNo: 1,
        pageSize: 50
      })
      list = all?.list || []
      roomEmptyFallback.value = list.length > 0
    }
    deviceOptions.value = list
  } finally {
    deviceLoading.value = false
  }
}

const props = defineProps<{
  selectedItem: DesignerItem | null
  selectedRoom: DesignerRoom | null
  /** 选中的墙段（含 openings）；与点位/房间互斥，同时只会有一个是非空 */
  selectedWall?: DesignerWall | null
  creating: boolean
  mode: string
  rotation: number
  suggestedArea: number | null
  roomCount: number
  itemCount: number
  pendingCount: number
  unplacedRooms: DesignerRoom[]
  typeStats: (PointTypeMeta & { count: number })[]
  /**
   * 选中点位所在房间名
   *
   * 绑定设备默认按它过滤 —— 实际要绑的几乎总是同房间那一台，
   * 让用户在上百个实体里翻是设计问题，不是用户的耐心问题。
   */
  roomName?: string
  /** 选中点位的设备域（由产品类目推出），用于判断实体是否兼容 */
  itemDomain?: string
}>()

const emit = defineEmits<{
  (e: 'update:rotation', v: number): void
  (e: 'rotation-change'): void
  (e: 'room-save', v: { name: string; areaSqm: number | null }): void
  (e: 'room-draw', v: { shapeType: number; name: string }): void
  (e: 'delete-room'): void
  (e: 'delete-item'): void
  (e: 'bind-device', deviceId: number | null): void
  (e: 'item-style', v: { iconKey?: string; pointSize?: number }): void
  (e: 'device-changed'): void
  (e: 'cancel-create'): void
  (e: 'start-create'): void
  (e: 'attach-room', v: DesignerRoom): void
  (e: 'wall-update', v: {
    material?: string
    thicknessPx?: number
    wallType?: number
    color?: string
    opacity?: number
    heightM?: number
    realThicknessM?: number | null
  }): void
  (e: 'wall-delete'): void
  (e: 'opening-add', openingType: 1 | 2 | 3): void
  (e: 'opening-toggle', op: DesignerOpening): void
  (e: 'opening-delete', op: DesignerOpening): void
  /** 点位级专业参数覆盖（照度 / WiFi）；空对象 = 清空覆盖 */
  (e: 'item-params', v: Record<string, any>): void
  /** 房间功能类型；空串 = 清空手动类型，回到自动匹配 */
  (e: 'room-type', v: string): void
}>()

const WALL_MATERIALS = [
  { value: 'drywall', label: '轻钢龙骨隔墙' },
  { value: 'brick', label: '砖墙' },
  { value: 'concrete', label: '混凝土' },
  { value: 'rc', label: '钢筋混凝土' },
  { value: 'glass', label: '玻璃隔断' },
  { value: 'low_e', label: 'Low-E 玻璃' }
]

const WALL_TYPES = [
  { value: 1, label: '内墙' },
  { value: 2, label: '外墙' },
  { value: 3, label: '承重墙' },
  { value: 4, label: '隔断' }
]

/** 常用墙色：白墙、暖灰、水泥、木饰面、深色点缀 */
const WALL_PRESET_COLORS = [PALETTE['b8b4ac'], PALETTE['dcd9d3'], PALETTE['9ca3af'], PALETTE['6b7280'], PALETTE['c8a882'], PALETTE['3f3b36']]

/**
 * 材质建议色（与 DesignerCanvas 的 WALL_MATERIAL_COLORS 保持一致）
 *
 * 这里重复一份是为了「颜色」那一行在没自定义色时能显示真实生效的颜色；
 * 没有把它做成跨文件常量是因为画布要用它渲染，属性面板只是展示，
 * 抽成公共文件的收益小于多一层间接。
 */
const MATERIAL_COLORS: Record<string, string> = {
  drywall: PALETTE['b8b4ac'],
  brick: PALETTE['b45309'],
  concrete: PALETTE['9ca3af'],
  rc: PALETTE['6b7280'],
  glass: PALETTE['7dd3fc'],
  low_e: PALETTE['38bdf8']
}
const wallMaterialColor = computed(
  () => MATERIAL_COLORS[props.selectedWall?.material || 'drywall'] || MATERIAL_COLORS.drywall
)

const OPENING_LABELS: Record<number, string> = { 1: '门', 2: '窗', 3: '洞' }
const openingLabel = (t?: number) => OPENING_LABELS[Number(t) || 1] || '门'

/** 墙长（原图像素）：只做参考值，真实米数要靠比例尺换算，没标定就不显示米 */
const wallLength = computed(() => {
  const w = props.selectedWall
  if (!w) {
    return 0
  }
  return Math.round(Math.hypot(Number(w.x2) - Number(w.x1), Number(w.y2) - Number(w.y1)))
})

const money = (v: any) => Number(v || 0).toFixed(2)

// ==================== 点位专业参数（照度 / WiFi） ====================

const NUM = (v: any) => (v == null || v === '' || !Number.isFinite(Number(v)) ? undefined : Number(v))

const draft = reactive({
  fluxLm: undefined as number | undefined,
  powerW: undefined as number | undefined,
  beamAngleDeg: undefined as number | undefined,
  colorTempK: undefined as number | undefined,
  txPowerDbm: undefined as number | undefined,
  band: '2.4' as '2.4' | '5',
  channel: undefined as number | undefined,
  antennaGainDbi: undefined as number | undefined
})

watch(
  () => props.selectedItem,
  (it) => {
    const p = it?.params || {}
    const d = it?.lightingDefaults || {}
    draft.fluxLm = NUM(p.fluxLm) ?? NUM(d.fluxLm)
    draft.powerW = NUM(p.powerW) ?? NUM(d.powerW)
    draft.beamAngleDeg = NUM(p.beamAngleDeg) ?? NUM(d.beamAngleDeg)
    draft.colorTempK = NUM(p.colorTempK) ?? NUM(d.colorTempK)
    draft.txPowerDbm = NUM(p.txPowerDbm)
    draft.band = p.band === '5' ? '5' : '2.4'
    draft.channel = NUM(p.channel)
    draft.antennaGainDbi = NUM(p.antennaGainDbi)
  },
  { immediate: true }
)

const isLamp = computed(() => (props.selectedItem ? isLampItem(props.selectedItem) : false))
const isAp = computed(() => (props.selectedItem ? isApItem(props.selectedItem) : false))

const resolvedLamp = computed(() => (props.selectedItem ? resolveLampParams(props.selectedItem) : null))
const LAMP_SOURCE_LABEL: Record<string, string> = {
  params: '点位参数',
  product: '产品默认',
  fallback: '兜底估算'
}
const lampSourceLabel = computed(() => LAMP_SOURCE_LABEL[resolvedLamp.value?.source || 'fallback'] || '兜底估算')
const lampSourceTag = computed(() => {
  const s = resolvedLamp.value?.source
  return s === 'params' ? 'success' : s === 'product' ? 'info' : 'warning'
})

const lampParams = () => {
  const out: Record<string, any> = {}
  if (draft.fluxLm != null) out.fluxLm = draft.fluxLm
  if (draft.powerW != null) out.powerW = draft.powerW
  if (draft.beamAngleDeg != null) out.beamAngleDeg = draft.beamAngleDeg
  if (draft.colorTempK != null) out.colorTempK = draft.colorTempK
  return out
}
const commitLampParams = () => emit('item-params', lampParams())
/** 清空点位覆盖：回到产品默认（无默认则内核兜底） */
const resetLampParams = () => emit('item-params', {})

const apParams = () => {
  const out: Record<string, any> = { band: draft.band }
  if (draft.txPowerDbm != null) out.txPowerDbm = draft.txPowerDbm
  if (draft.channel != null) out.channel = draft.channel
  if (draft.antennaGainDbi != null) out.antennaGainDbi = draft.antennaGainDbi
  return out
}
const commitApParams = () => emit('item-params', apParams())
const resetApParams = () => emit('item-params', {})
</script>

<style lang="scss" scoped>
.designer-inspector {
  /* 与左侧 PointPalette 同一套响应式策略：窄屏收窄保画布，宽屏放开让属性值不被截断。
     之前固定 264px，2560 的分辨率上仍然只有 264，把画布剩得过大、属性挤成一列。 */
  width: clamp(240px, 17vw, 320px);
  min-width: 240px;
  max-width: 320px;
  padding: 12px;
  background: var(--surface-card);
  border-left: 1px solid var(--border-color, var(--color-palette-ebeef5));
  overflow-y: auto;
}

.ins-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.ins-sub {
  margin: 12px 0 8px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.ins-select {
  flex: 1;
  min-width: 0;
}

.ins-icon-picker {
  flex: 1;
  min-width: 0;
}

.ins-device-warn {
  padding: 0 4px;
  margin-left: 6px;
  font-size: 10px;
  line-height: 15px;
  color: var(--el-color-warning);
  background: var(--state-warning-bg);
  border-radius: 3px;
}

.ins-row--tight {
  margin-top: -4px;
}

.ins-scope {
  display: flex;
  flex: 1;
  justify-content: flex-end;
}

/*
 * 下拉项改 flex 布局
 *
 * 原来 domain 用 float:right，实体名一长就把右侧的域和兼容标签挤出可视区，
 * 表现是「witch」「en or」—— 首字母被裁掉，看着像数据坏了。
 * 改成 flex 之后让「实体名」单独收缩，域和标签固定宽度不被裁。
 */
:deep(.el-select-dropdown__item) {
  display: flex;
  gap: 8px;
  align-items: center;
}

/* 实体名：允许收缩 + 省略号，保住右侧的域和兼容标签 */
.ins-device-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ins-device-domain {
  flex: none;
  color: var(--el-text-color-secondary);
  font-size: 11px;
}

.ins-device-state {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 8px 0 12px;
}

.ins-device-reason {
  color: var(--el-text-color-secondary);
  font-size: 11px;
}

.ins-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
}

.ins-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.ins-slider {
  flex: 1;
}

.ins-value {
  min-width: 34px;
  font-size: 12px;
  color: var(--text-primary, var(--color-palette-1c1b2e));
  text-align: right;
}

.ins-block {
  width: 100%;
  margin-top: 12px;
}

.ins-hint {
  margin-top: 8px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.stat-row {
  display: flex;
  gap: 8px;
  margin-bottom: 4px;
}

.stat-cell {
  flex: 1;
  padding: 8px 0;
  text-align: center;
  background: var(--surface-subtle);
  border-radius: 8px;
}

.stat-num {
  font-size: 18px;
  font-weight: 600;
  color: var(--accent-text);
}

.stat-lbl {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.unplaced-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 4px;
}

.unplaced-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 8px;
  font-size: 12px;
  cursor: pointer;
  background: var(--state-warning-bg);
  border: 1px dashed var(--state-warning-border);
  border-radius: 8px;
}

.unplaced-item:hover {
  background: var(--state-warning-bg);
}

.u-name {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.u-act {
  font-size: 11px;
  color: var(--color-palette-b45309);
}

.type-stats {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.type-stat {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px;
  font-size: 12px;
  background: var(--surface-subtle);
  border-radius: 4px;
}

.ts-label {
  flex: 1;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.ts-num {
  font-weight: 600;
  color: var(--text-secondary, var(--color-palette-6b7280));
}

/* ============ 墙段属性 ============ */
.opening-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.opening-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 8px;
  font-size: 12px;
  background: var(--surface-subtle);
  border-radius: 4px;
}

.op-type {
  min-width: 24px;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

/* 状态标签做成可点的：这是「关门 → 开灯看还漏不漏光」的验证入口 */
.op-state {
  flex: 1;
  cursor: pointer;
  user-select: none;
}

.ins-op-btns {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}
</style>
