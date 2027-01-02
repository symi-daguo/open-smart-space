<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="designer-toolbar">
    <div class="tb-left">
      <el-button link @click="emit('back')">
        <Icon icon="ep:arrow-left" class="mr-4px" />返回
      </el-button>
      <div class="tb-title">
        <div class="t-name">{{ planName || '未命名方案' }}</div>
        <div class="t-sub">
          {{ planNo || '—' }}
          <span class="dot">·</span>
          {{ customerName || '未关联客户' }}
        </div>
      </div>
    </div>

    <div class="tb-mid">
      <el-select
        :model-value="activeFloorplanId"
        placeholder="选择户型图"
        class="w-190px"
        :disabled="!floorplans.length"
        @update:model-value="(v) => emit('floorplan-change', v)"
      >
        <el-option
          v-for="f in floorplans"
          :key="f.id"
          :label="floorplanLabel(f)"
          :value="f.id"
        />
      </el-select>
      <el-button @click="openNewFloorplan">
        <Icon icon="ep:plus" class="mr-4px" />添加户型图
      </el-button>
      <!--
        楼层设置：改当前楼层的名字/比例尺/层高/裁剪。
        原来只有「添加户型图」，层高和裁剪建完就再也改不了 ——
        客户要改层高只能删了重传，点位全丢。
      -->
      <el-button :disabled="!activeFloorplanId" @click="openFloorSettings">
        <Icon icon="ep:setting" class="mr-4px" />楼层设置
      </el-button>
      <!-- 标定比例尺：在图上拉一条已知长度的线，比让用户凭猜填一个数字靠谱得多。
           没标定时房间面积永远是空的（toSquareMeters 要求 scaleRatio > 0）。 -->
      <el-button :disabled="!activeFloorplanId" title="在图上拉一条已知长度的线，自动算出比例尺"
                 @click="emit('start-calibrate')">
        <Icon icon="ep:aim" class="mr-4px" />标定比例尺
      </el-button>
      <el-button :disabled="!activeFloorplanId" title="删除当前户型图" @click="emit('delete-floorplan', activeFloorplanId)">
        <Icon icon="ep:delete" />
      </el-button>

      <el-divider direction="vertical" />

      <!-- 专业分析：照度 / WiFi / 回路面板 -->
      <el-button
        data-testid="btn-analysis"
        :type="analysisActive ? 'primary' : 'default'"
        :disabled="!activeFloorplanId"
        title="照度模拟 / WiFi 热力图 / 自动回路"
        @click="emit('toggle-analysis')"
      >
        <Icon icon="ep:data-analysis" class="mr-4px" />分析
      </el-button>
      <!-- 尺寸标注：两点落一条标注 -->
      <el-button
        data-testid="btn-dimension"
        :type="mode === 'draw-dimension' ? 'primary' : 'default'"
        :disabled="!activeFloorplanId"
        title="在图上两点落一条尺寸标注"
        @click="emit('toggle-dimension')"
      >
        <Icon icon="ep:scale-to-original" class="mr-4px" />标注
      </el-button>
      <!-- 快捷键一览 -->
      <el-button
        data-testid="btn-shortcuts"
        title="查看全部快捷键（?）"
        @click="emit('open-shortcuts')"
      >
        <Icon icon="ep:keyboard" class="mr-4px" />快捷键
      </el-button>
      <!-- 3D 剖切视图：直达孪生场景并开启剖切 -->
      <el-button
        data-testid="btn-3d-section"
        :disabled="!activeFloorplanId"
        title="打开 3D 数字孪生（剖切视图）"
        @click="emit('open-3d-section')"
      >
        <Icon icon="ep:cut" class="mr-4px" />3D 剖切
      </el-button>
      <!-- 风格：用 el-select 而不是弹层。
           实测在这个工具栏位置，el-dialog 与 el-popover 都渲染不出来（点了无反应、无报错），
           换成原生表单控件一次就通 —— 少一层浮层就少一个坑，操作也更快（少一次点击）。 -->
      <el-select
        v-model="styleKey"
        placeholder="底图风格"
        class="w-140px"
        :disabled="!activeFloorplanId"
        :loading="styleLoading"
        @change="applyStyle"
        @visible-change="onStyleOpen"
      >
        <el-option v-for="v in styleOptions" :key="v.style" :label="v.name" :value="v.style">
          <span class="style-opt">
            <img v-if="v.imageUrl" :src="v.imageUrl" alt="" class="style-opt-img" />
            <span>{{ v.name }}</span>
          </span>
        </el-option>
        <template #empty>
          <div class="style-empty">还没有生成风格</div>
        </template>
      </el-select>
      <el-button :disabled="!activeFloorplanId" :loading="styleGenerating" title="生成蓝图/手绘/暖色/深色"
                 @click="generateStyles">
        <Icon icon="ep:magic-stick" />
      </el-button>

      <el-divider direction="vertical" />

      <el-button-group class="zoom-group">
        <el-button
          data-testid="undo-btn"
          :disabled="!canUndo"
          title="撤销（Ctrl/⌘ + Z）"
          @click="emit('undo')"
        >
          <Icon icon="ep:back" />
        </el-button>
        <el-button
          data-testid="redo-btn"
          :disabled="!canRedo"
          title="重做（Ctrl/⌘ + Shift + Z / Ctrl + Y）"
          @click="emit('redo')"
        >
          <Icon icon="ep:right" />
        </el-button>
      </el-button-group>
      <el-button-group class="zoom-group">
        <el-button title="缩小" @click="emit('zoom-out')"><Icon icon="ep:zoom-out" /></el-button>
        <el-button title="放大" @click="emit('zoom-in')"><Icon icon="ep:zoom-in" /></el-button>
      </el-button-group>
      <span class="zoom-text">{{ Math.round(zoom * 100) }}%</span>
      <el-button @click="emit('fit')">适应窗口</el-button>

      <el-divider direction="vertical" />

      <!-- 画墙：墙是结构数据，光照遮挡与 WiFi 衰减都吃这份几何，所以入口放在工具栏一级 -->
      <el-button
        :type="mode === 'draw-wall' ? 'primary' : 'default'"
        :disabled="!activeFloorplanId"
        title="连续点击落墙段，端点自动吸附；双击或 Esc 结束"
        @click="emit('toggle-wall-mode')"
      >
        <Icon icon="ep:edit-pen" class="mr-4px" />{{ mode === 'draw-wall' ? '结束画墙' : '画墙' }}
      </el-button>
      <template v-if="mode === 'draw-wall'">
        <el-select
          :model-value="wallMaterial"
          class="w-140px"
          placeholder="墙体材质"
          @update:model-value="(v) => emit('update:wallMaterial', v as string)"
        >
          <el-option v-for="m in WALL_MATERIALS" :key="m.value" :label="m.label" :value="m.value" />
        </el-select>
        <el-input-number
          :model-value="wallThickness"
          :min="2"
          :max="24"
          :step="1"
          size="default"
          controls-position="right"
          class="w-100px"
          title="画布显示厚度（视觉用，不代表真实厚度）"
          @update:model-value="(v) => emit('update:wallThickness', Number(v) || 6)"
        />
      </template>
    </div>

    <div class="tb-right">
      <span
        data-testid="save-status"
        :data-state="saveStatus"
        class="save-status mr-8px"
        :class="`is-${saveStatus}`"
      >
        {{ saveStatusText }}
      </span>
      <!--
        装修效果图：单独入口
        先布点、后生成图是常见顺序（图要拿底图去生成），所以编辑已有户型图时
        必须能补传 —— 只在「添加户型图」弹窗里给入口等于逼用户删了重建。
      -->
      <el-button
        v-if="activeFloorplanId"
        title="为当前户型图上传/更换装修效果图"
        @click="openRenderDialog"
      >
        <Icon icon="ep:picture" class="mr-4px" />效果图
      </el-button>
      <!-- 演示视图：只读展示 + 就地控设备，视角可在正面/斜视之间切 -->
      <el-button title="只读演示视图：视角可切、点设备就地控制" @click="emit('open-viewer')">
        <Icon icon="ep:view" class="mr-4px" />演示
      </el-button>
      <!-- 演示册（HTML 静态页）：自动取/建分享 token 后新窗口打开 -->
      <el-button title="打开 HTML 演示册（含 3D 快照，可下载离线版）" @click="emit('open-deck')">
        <Icon icon="ep:reading" class="mr-4px" />演示册
      </el-button>
      <!--
        3D 户型设计器（独立静态页 public/plan-studio/index.html）
        上游开源项目 house-plan-designer（MIT），本仓库只做品牌主色适配；
        它自带 2D 施工图 / 3D 鸟瞰 / 漫游 / 家具库 / 水电 / 报价，方案存在浏览器本地。
      -->
      <el-button
        title="打开 3D 户型设计器（独立页面，含 2D 施工图 / 3D 漫游 / 家具库）"
        @click="openPlanStudio"
      >
        <Icon icon="ep:box" class="mr-4px" />3D 设计器
      </el-button>
      <!-- 导入：把外部设计器导出的 .json 落库到本方案，数据进我们的库才能和产品/报价/设备关联 -->
      <el-button
        :loading="importing"
        title="导入 3D 设计器导出的方案文件（.json），写入本方案的房间与点位"
        @click="pickImportFile"
      >
        <Icon icon="ep:upload" class="mr-4px" />导入方案
      </el-button>
      <input
        ref="importInputRef"
        type="file"
        accept=".json,application/json"
        style="display: none"
        @change="onImportFileChange"
      />
      <el-button type="primary" :loading="saving" @click="emit('save')">保存</el-button>
    </div>

    <!-- 风格画廊挂在本组件内：与「添加户型图」弹窗同一层，
         不用跨组件传事件 —— 之前挂在页面级靠 emit 触发，实测点了没反应。 -->
    <!-- 添加户型图：先上传底图，拿到原图尺寸后再入库。
         尺寸必须在入库前拿到 —— 所有点位坐标都以原图像素为准，尺寸错了整张图的点位都会偏。 -->
    <el-dialog v-model="dialogVisible" :title="editingId ? '楼层设置' : '添加户型图'" width="520px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="图层名称">
          <el-input v-model="form.name" placeholder="如：一层平面图" />
        </el-form-item>
        <el-form-item label="底图">
          <UploadImg v-model="form.imageUrl" :limit="1" :is-show-tip="false" />
        </el-form-item>
        <el-form-item label="原图尺寸">
          <span class="size-text">
            {{ form.imageWidth && form.imageHeight ? `${form.imageWidth} × ${form.imageHeight} px` : '上传后自动识别' }}
          </span>
        </el-form-item>
        <el-form-item label="比例尺">
          <el-input-number v-model="form.scaleRatio" :min="0" :precision="2" :step="1" controls-position="right" />
          <span class="size-text ml-8px">像素 / 米（留空则不计算实际面积）</span>
        </el-form-item>
        <!--
          楼层净高：决定灯的光斑多大

          光斑直径 = 2 × 层高 × tan(光束角/2)。老房 2.4~2.6m、平层 2.8~2.9m、别墅挑高 3.2m+，
          层高差 0.4m 光斑就差 15~30%。以前写死 2.8，客户看到的光圈和现场对不上。
          留空按 2.8 处理（也是改造前的默认值）。
        -->
        <el-form-item label="楼层净高">
          <el-input-number
            v-model="form.ceilingHeight"
            :min="1.8"
            :max="6"
            :precision="2"
            :step="0.1"
            controls-position="right"
          />
          <span class="size-text ml-8px">米 · 决定光斑直径，留空按 2.8</span>
        </el-form-item>

        <!--
          平面图裁剪：切掉效果图自带的背景框

          上传的渲染图四周有一圈纯色背景，那是**图片内容**不是页面背景 ——
          改画布颜色永远去不掉，只能裁。平时靠前端按像素自动识别建筑范围，
          但浅色地板 / 带阴影的图 / 扫描件会留边或切多，这里给一个手动兜底。
          留空 = 自动检测；填了就按填的裁（原图像素坐标）。
        -->
        <el-form-item label="平面图裁剪">
          <div class="crop-row">
            <el-input-number
              v-model="form.cropX"
              :min="0"
              :precision="0"
              :controls="false"
              placeholder="X"
              class="!w-70px"
            />
            <el-input-number
              v-model="form.cropY"
              :min="0"
              :precision="0"
              :controls="false"
              placeholder="Y"
              class="!w-70px"
            />
            <el-input-number
              v-model="form.cropW"
              :min="0"
              :precision="0"
              :controls="false"
              placeholder="宽"
              class="!w-80px"
            />
            <el-input-number
              v-model="form.cropH"
              :min="0"
              :precision="0"
              :controls="false"
              placeholder="高"
              class="!w-80px"
            />
            <el-button size="small" @click="autoDetectCrop">自动识别</el-button>
            <el-button size="small" type="primary" plain @click="cropDialog = true">可视化调整</el-button>
            <el-button size="small" text @click="clearCrop">清除</el-button>
          </div>
          <span class="size-text">原图像素；留空 = 自动识别建筑范围</span>
        </el-form-item>

        <!--
          装修效果图：平台**不生成图片**，只接收导入

          云服务器跑不动图像模型，而且每家客户的审美和常用工具都不同。
          门店用任意工具（AI 生图、设计师出图、外包美工）生成好，在这里传进来即可。
          有自有生图 API 的客户也可以配好 key 由平台代为调用（另见「生图配置」）。
        -->
        <el-form-item label="装修效果图">
          <div class="render-upload">
            <div class="render-upload__item">
              <span class="render-upload__label">浅色版</span>
              <UploadImg v-model="form.renderImageLight" :limit="1" :is-show-tip="false" />
            </div>
            <div class="render-upload__item">
              <span class="render-upload__label">深色版</span>
              <UploadImg v-model="form.renderImageDark" :limit="1" :is-show-tip="false" />
            </div>
          </div>
        </el-form-item>
        <el-form-item label=" ">
          <p class="render-hint">
            不传也能用 —— 册子会退到按房间矩形现画的平面图（没有家具和地板质感）。
            <br />
            <b>布局必须与底图一致</b>：点位是按底图算的百分比，墙/门/家具位置一变，
            点位就会跑到别的房间，而这个错不报错、只能眼看。
            <br />
            深色版请<b>以浅色版为底图</b>生成（只改配色），不要拿线稿重新画一遍。
          </p>
        </el-form-item>
      </el-form>
      <!-- 隐藏的预览图：只用来量原图像素尺寸，不参与展示 -->
      <img
        v-if="form.imageUrl"
        :src="form.imageUrl"
        class="hidden-preview"
        alt=""
        @load="onPreviewLoad"
      />
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitFloorplan">确定</el-button>
      </template>
    </el-dialog>

    <!--
      可视化裁剪：把图铺开、框拖给你看

      四个数字能精确微调，但门店不知道「填 320 到底切掉多少」——
      只能保存、回画布看、不对再改回来，一轮四五次往返。
      拖框一次到位，数字仍然保留给最后 1px 的修正。
    -->
    <el-dialog v-model="cropDialog" title="调整平面图裁剪范围" width="820px" append-to-body>
      <CropSelector
        :image-url="cropImageUrl"
        :crop-x="form.cropX"
        :crop-y="form.cropY"
        :crop-w="form.cropW"
        :crop-h="form.cropH"
        @change="onCropChanged"
      />
      <template #footer>
        <span class="crop-footer-tip">拖框调整后点「确定」，再点上一步的保存才会写进方案</span>
        <el-button @click="cropDialog = false">确定</el-button>
      </template>
    </el-dialog>

    <!-- 装修效果图：只换两张图，不动底图、房间、点位 -->
    <el-dialog v-model="renderDialogVisible" title="装修效果图" width="560px" append-to-body>
      <p class="render-hint mb-12px">
        平台<b>不生成图片</b> —— 门店用任意工具（AI 生图 / 设计师出图 / 外包美工）生成好再传进来。
        <br />
        <b>布局必须与底图一致</b>：点位坐标是按底图算的百分比，墙/门/家具位置一变，
        点位就会跑到别的房间，而这个错不报错、只能眼看。
        <br />
        深色版请<b>以浅色版为底图</b>生成（只改配色），不要拿线稿重新画一遍 ——
        两版布局不同时，切主题点位会整体错位。
      </p>
      <div class="render-upload">
        <div class="render-upload__item">
          <span class="render-upload__label">浅色版（默认主题用）</span>
          <UploadImg v-model="renderForm.renderImageLight" :limit="1" :is-show-tip="false" />
        </div>
        <div class="render-upload__item">
          <span class="render-upload__label">深色版（深色主题用，可留空）</span>
          <UploadImg v-model="renderForm.renderImageDark" :limit="1" :is-show-tip="false" />
        </div>
      </div>
      <p class="render-hint mt-10px">
        只传浅色版也可以：深色主题下会用它加一层压暗滤镜，至少结构是对的。
      </p>
      <template #footer>
        <el-button @click="renderDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="renderSaving" @click="submitRenderImages">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/** 设计器顶部工具条：方案名 / 户型图切换 / 缩放 / 保存状态 */
import { reactive, ref, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { importDesignerJson } from '@/api/saas/plan/designer'
import {
  applyFloorplanVariant,
  generateFloorplanVariants,
  listFloorplanVariants,
  saveFloorplanRenderImages,
  type DesignerFloorplan
} from '@/api/saas/plan/designer'
import { detectContentBounds } from '../viewer/imageBounds'
import CropSelector from './CropSelector.vue'

const props = defineProps<{
  planName?: string
  planNo?: string
  customerName?: string
  /** 当前方案 ID：导入外部设计器 JSON 时必填，用于把房间/点位写入本方案 */
  planId?: any
  floorplans: DesignerFloorplan[]
  activeFloorplanId: any
  zoom: number
  dirty: boolean
  saving: boolean
  canUndo: boolean
  canRedo: boolean
  saveStatus: string
  saveStatusText: string
  /** 当前绘制模式：draw-wall 时工具栏要显示材质/厚度，并把按钮切成「结束画墙」 */
  mode?: string
  /** 分析面板是否展开（点亮「分析」按钮） */
  analysisActive?: boolean
  wallMaterial?: string
  wallThickness?: number
}>()
const emit = defineEmits<{
  (e: 'floorplan-change', v: any): void
  (e: 'zoom-in'): void
  (e: 'zoom-out'): void
  (e: 'fit'): void
  (e: 'save'): void
  (e: 'undo'): void
  (e: 'redo'): void
  (e: 'back'): void
  (e: 'add-floorplan', v: any): void
  (e: 'delete-floorplan', id: any): void
  (e: 'style-applied'): void
  (e: 'render-applied'): void
  (e: 'toggle-wall-mode'): void
  /** 进入标定比例尺模式（画布上拉线） */
  (e: 'start-calibrate'): void
  (e: 'open-viewer'): void
  (e: 'open-deck'): void
  (e: 'update:wallMaterial', v: string): void
  (e: 'update:wallThickness', v: number): void
  /** 导入外部设计器 JSON 成功，父组件需重拉方案数据 */
  (e: 'imported'): void
  (e: 'toggle-analysis'): void
  (e: 'toggle-dimension'): void
  (e: 'open-shortcuts'): void
  (e: 'open-3d-section'): void
}>()

/**
 * 可用墙体材质
 *
 * 这 6 种是与后端衰减表对齐的子集（`materials` 配置里的 low_e / wood_door / metal_door
 * 是给「门窗开口」用的，墙本身不该选门窗材质）。
 */
const WALL_MATERIALS = [
  { value: 'drywall', label: '轻钢龙骨隔墙' },
  { value: 'brick', label: '砖墙' },
  { value: 'concrete', label: '混凝土' },
  { value: 'rc', label: '钢筋混凝土' },
  { value: 'glass', label: '玻璃隔断' },
  { value: 'low_e', label: 'Low-E 玻璃' }
]

const message = useMessage()

const dialogVisible = ref(false)

// ==================== 底图风格 ====================
const styleKey = ref<string>('')
const styleOptions = ref<{ style: string; name: string; imageUrl?: string }[]>([])
const styleLoading = ref(false)
const styleGenerating = ref(false)

const loadStyles = async () => {
  if (!props.activeFloorplanId) {
    return
  }
  styleLoading.value = true
  try {
    const data: any = await listFloorplanVariants(props.activeFloorplanId)
    styleOptions.value = data || []
    const active = styleOptions.value.find((v: any) => v.active)
    styleKey.value = active?.style || ''
  } finally {
    styleLoading.value = false
  }
}

/** 下拉展开时顺手拉一次，用户不用先点生成也能看到已有的 */
const onStyleOpen = (open: boolean) => {
  if (open) {
    loadStyles()
  }
}

const generateStyles = async () => {
  if (!props.activeFloorplanId) {
    return
  }
  styleGenerating.value = true
  try {
    const data: any = await generateFloorplanVariants(props.activeFloorplanId, 'all')
    styleOptions.value = data || []
    const active = styleOptions.value.find((v: any) => v.active)
    styleKey.value = active?.style || ''
    ElMessage.success('风格已生成，可从下拉里选')
  } finally {
    styleGenerating.value = false
  }
}

const applyStyle = async (styleKeyValue: string) => {
  const hit = styleOptions.value.find((v) => v.style === styleKeyValue)
  if (!hit || !props.activeFloorplanId) {
    return
  }
  const anyHit: any = hit
  await applyFloorplanVariant(props.activeFloorplanId, anyHit.id)
  ElMessage.success(`已切换为「${hit.name}」`)
  emit('style-applied')
}


const form = reactive({
  name: '一层平面图',
  imageUrl: '',
  imageWidth: 0,
  imageHeight: 0,
  scaleRatio: undefined as number | undefined,
  ceilingHeight: undefined as number | undefined,
  cropX: undefined as number | undefined,
  cropY: undefined as number | undefined,
  cropW: undefined as number | undefined,
  cropH: undefined as number | undefined,
  // 装修效果图：可选，不传就退回 SVG 现画
  renderImageLight: '',
  renderImageDark: ''
})

/**
 * 把楼层表单恢复到「新建」状态
 *
 * <p>新建入口必须清干净：上一次可能是「楼层设置」里编辑某个楼层留下的值，
 * 不清就会把旧楼层的图、层高、裁剪带进新楼层里，保存后两个楼层长得一模一样。
 */
const resetForm = () => {
  form.name = '一层平面图'
  form.imageUrl = ''
  form.imageWidth = 0
  form.imageHeight = 0
  form.scaleRatio = undefined
  form.ceilingHeight = undefined
  form.cropX = undefined
  form.cropY = undefined
  form.cropW = undefined
  form.cropH = undefined
  form.renderImageLight = ''
  form.renderImageDark = ''
}

const floorplanLabel = (f: DesignerFloorplan) =>
  f.name || `第 ${f.floorIndex || 1} 层平面图`

const onPreviewLoad = (e: Event) => {
  const img = e.target as HTMLImageElement
  form.imageWidth = img.naturalWidth
  form.imageHeight = img.naturalHeight
}

/**
 * 效果图上传（编辑已有户型图）
 *
 * 只调 floorplan/save 的 update 分支：传 id + 两张图，其余字段不传。
 * 后端 updateById 跳过 null，所以底图、尺寸、比例尺、房间、点位都不会被动到。
 */
const renderDialogVisible = ref(false)
const renderSaving = ref(false)
const renderForm = reactive({
  renderImageLight: '',
  renderImageDark: ''
})

const activeFloorplan = () =>
  (props.floorplans || []).find((f) => String(f.id) === String(props.activeFloorplanId))

/**
 * 打开独立的 3D 户型设计器（public/plan-studio/index.html，上游 house-plan-designer / MIT）。
 * 该页自带方案存档（浏览器 localStorage），与本 SaaS 的方案数据互不影响，
 * 用于「先在设计器里把户型/家具/水电排好，再导出配置回传平台」。
 */
const openPlanStudio = () => {
  const base = (import.meta.env.VITE_BASE_PATH || '/').replace(/\/$/, '')
  window.open(`${base}/plan-studio/index.html`, '_blank', 'noopener')
}

/* ---------------- 导入设计器方案 JSON ---------------- */
const importInputRef = ref<HTMLInputElement>()
const importing = ref(false)

const pickImportFile = () => {
  if (!props.planId) {
    ElMessage.warning('当前还没有方案，先保存一次再导入')
    return
  }
  importInputRef.value?.click()
}

const onImportFileChange = async (e: Event) => {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = '' // 允许重复选同一个文件
  if (!file) return
  if (file.size > 20 * 1024 * 1024) {
    ElMessage.error('文件超过 20MB，请确认选的是设计器导出的方案文件')
    return
  }
  importing.value = true
  try {
    const fileJson = await file.text()
    const res = await importDesignerJson({
      planId: props.planId,
      floorplanId: props.activeFloorplanId || null,
      fileJson
    })
    const w = res?.warnings || []
    ElMessage.success(
      `导入完成：房间 ${res?.roomsCreated ?? 0} 个、点位 ${res?.itemsCreated ?? 0} 个` +
        (res?.itemsSkipped ? `，跳过 ${res.itemsSkipped} 个` : '')
    )
    if (w.length) {
      // 警告必须让用户看见：房间框是近似算的、跳过点位是产品没匹配上
      ElMessageBox.alert(w.slice(0, 12).join('\n'), '导入提示', {
        confirmButtonText: '知道了',
        customStyle: { whiteSpace: 'pre-line' }
      })
    }
    emit('imported')
  } catch (err: any) {
    ElMessage.error(err?.message || '导入失败，请确认文件是设计器「导出方案文件(.json)」产物')
  } finally {
    importing.value = false
  }
}

const openRenderDialog = () => {
  const fp = activeFloorplan()
  renderForm.renderImageLight = (fp as any)?.renderImageLight || ''
  renderForm.renderImageDark = (fp as any)?.renderImageDark || ''
  renderDialogVisible.value = true
}

const submitRenderImages = async () => {
  const fp = activeFloorplan()
  if (!fp?.id) {
    message.warning('请先选择一张户型图')
    return
  }
  if (!renderForm.renderImageLight && !renderForm.renderImageDark) {
    message.warning('两张都留空就清掉效果图了，册子会退回现画的平面图。确认要清空请直接点保存。')
  }
  renderSaving.value = true
  try {
    // 专用接口：只改这两列，底图/房间/点位一个都不碰
    await saveFloorplanRenderImages({
      id: fp.id,
      // null = 清空（后端用 UpdateWrapper 显式 set，不走跳过 null 的 updateById）
      renderImageLight: renderForm.renderImageLight || null,
      renderImageDark: renderForm.renderImageDark || null
    })
    message.success('效果图已保存')
    renderDialogVisible.value = false
    // 让父组件重拉一次：设计器画布上的底图/风格缩略图都靠后端数据渲染
    emit('render-applied')
  } catch (e: any) {
    message.error(e?.message || '保存效果图失败')
  } finally {
    renderSaving.value = false
  }
}

const submittingFloorplan = ref(false)
const submitFloorplan = () => {
  // ★ 防连点：原来是 emit 后立刻关弹窗 + resetForm，而父组件的 addFloorplan 是异步的。
  // 用户看不到结果，以为失败会再点一次 —— 实测建出两个都叫「1F」的楼层。
  // 后端已加「同名+同底图」幂等兜底，这里再从交互层挡一次。
  if (submittingFloorplan.value) {
    return
  }
  if (!form.imageUrl) {
    message.warning('请先上传户型图底图')
    return
  }
  submittingFloorplan.value = true
  emit('add-floorplan', {
    // 带 id = 更新已有楼层；不带 = 新建
    id: editingId.value || undefined,
    name: form.name?.trim() || '未命名户型图',
    imageUrl: form.imageUrl,
    imageWidth: form.imageWidth || undefined,
    imageHeight: form.imageHeight || undefined,
    scaleRatio: form.scaleRatio || undefined,
    ceilingHeight: form.ceilingHeight || undefined,
    cropX: form.cropX ?? undefined,
    cropY: form.cropY ?? undefined,
    cropW: form.cropW || undefined,
    cropH: form.cropH || undefined,
    renderImageLight: form.renderImageLight || undefined,
    renderImageDark: form.renderImageDark || undefined
  })
  dialogVisible.value = false
  editingId.value = null
  resetForm()
  // 给父组件的异步请求留出时间窗，期间再点无效
  window.setTimeout(() => {
    submittingFloorplan.value = false
  }, 800)
}

/**
 * 自动识别平面图的建筑范围
 *
 * <p>和演示页用的是**同一个检测函数**（按饱和度 + 亮度区分建筑与背景），
 * 所以这里识别出来的结果和画布上看到的裁剪完全一致 —— 不会「识别一套、显示另一套」。
 *
 * <p>识别只是把四个数填进表单，**点保存才写库生效**，避免把误识别直接写进方案。
 */
const autoDetectCrop = async () => {
  const fp = props.floorplans.find((f) => String(f.id) === String(props.activeFloorplanId))
  const url = (fp as any)?.imageUrl
  if (!url) {
    ElMessage.warning('这个楼层还没有上传平面图')
    return
  }
  const box = await detectContentBounds(url)
  if (!box) {
    ElMessage.warning('这张图识别不出建筑范围（可能是纯色或跨域），请手动填四个数值')
    return
  }
  form.cropX = Math.max(0, Math.round(box.x))
  form.cropY = Math.max(0, Math.round(box.y))
  form.cropW = Math.round(box.w)
  form.cropH = Math.round(box.h)
  ElMessage.success('已识别建筑范围，点保存后生效')
}

/** 清空裁剪 → 回到自动检测 */
const clearCrop = () => {
  form.cropX = undefined
  form.cropY = undefined
  form.cropW = undefined
  form.cropH = undefined
}


/** 可视化裁剪弹窗 */
const cropDialog = ref(false)

/** 裁剪弹窗用的图片：优先当前编辑的楼层图，退回表单里的底图 */
const cropImageUrl = computed(() => {
  if (form.imageUrl) {
    return form.imageUrl
  }
  const fp = props.floorplans.find((f) => String(f.id) === String(props.activeFloorplanId))
  return (fp as any)?.imageUrl || ''
})

/** 拖完回填四个数（null = 不裁） */
const onCropChanged = (v: { x: number; y: number; w: number; h: number } | null) => {
  if (!v) {
    form.cropX = undefined
    form.cropY = undefined
    form.cropW = undefined
    form.cropH = undefined
    return
  }
  form.cropX = v.x
  form.cropY = v.y
  form.cropW = v.w
  form.cropH = v.h
}


/** 正在编辑的楼层 id；null = 新建 */
const editingId = ref<any>(null)

/** 新建：清空表单 */
const openNewFloorplan = () => {
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

/**
 * 编辑当前楼层
 *
 * <p>把已有值全部填进表单，包括层高和裁剪 —— 这两项以前建完就改不了，
 * 客户想调层高只能删掉重传，点位跟着一起没。
 */
const openFloorSettings = () => {
  const fp: any = props.floorplans.find((f) => String(f.id) === String(props.activeFloorplanId))
  if (!fp) {
    message.warning('请先选择一个楼层')
    return
  }
  editingId.value = fp.id
  form.name = fp.name || ''
  form.imageUrl = fp.imageUrl || ''
  form.imageWidth = fp.imageWidth || 0
  form.imageHeight = fp.imageHeight || 0
  form.scaleRatio = fp.scaleRatio ?? undefined
  form.ceilingHeight = fp.ceilingHeight ?? undefined
  form.cropX = fp.cropX ?? undefined
  form.cropY = fp.cropY ?? undefined
  form.cropW = fp.cropW ?? undefined
  form.cropH = fp.cropH ?? undefined
  form.renderImageLight = fp.renderImageLight || ''
  form.renderImageDark = fp.renderImageDark || ''
  dialogVisible.value = true
}

</script>

<style lang="scss" scoped>
/* 效果图上传：两个并排，浅色在左深色在右（和册子里主题切换的顺序一致） */
.render-upload {
  display: flex;
  gap: 14px;
}

.render-upload__item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.render-upload__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

/* 提示文案：说清「为什么」而不只是「要什么」，否则用户会随便传一张导致点位错位 */
.render-hint {
  margin: 0;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.designer-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  background: var(--surface-card);
  border-bottom: 1px solid var(--border-color, var(--color-palette-ebeef5));
}

.tb-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.tb-title {
  min-width: 0;
}

.t-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-1c1b2e));
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 260px;
}

.t-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  white-space: nowrap;
}

.dot {
  margin: 0 4px;
}

.tb-mid {
  display: flex;
  align-items: center;
  gap: 8px;
  /* 这里是工具栏的主体（户型图选择 + 增删 + 缩放 + 适应窗口），
     内容本身就有 520px 左右。窄屏上必须允许它换行，
     否则会整段跑到容器外面被 overflow 裁掉，用户根本点不到。 */
  flex-wrap: wrap;
  min-width: 0;
}

.zoom-text {
  min-width: 46px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  text-align: center;
}

.save-status {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  white-space: nowrap;

  &.is-conflict,
  &.is-error {
    color: var(--danger-text, var(--color-palette-f56c6c));
  }

  &.is-offline {
    color: var(--warning-text, var(--color-palette-e6a23c));
  }
}

/* Element Plus 打进来的 .el-button-group 规则只有 `{margin:4px}`，没有 display 声明。
   没有 display 就是 block，里面两个 el-button（本身也是 block）各自换行 ——
   于是放大缩小变成竖排、高度翻倍到 64px，比工具栏其他控件（32px）高出一截，
   而 2560 这类宽屏上第一眼就看得出来「跟别的不一样」。
   这里显式声明 inline-flex，恢复成横排连体按钮组。 */
.zoom-group {
  display: inline-flex;
  flex-shrink: 0;
}

/* ============ 窄屏适配 ============
   500px 实测：tb-mid 内容 520px + tb-right 118px 远超容器 460px，
   整段跑到屏幕外（x 到 698）被裁掉，用户看不到也点不到保存按钮。
   策略：工具栏改为纵向堆叠——第一行留返回+标题+保存状态，
   第二行把户型图与缩放控件整段铺开并可换行。 */
@media (max-width: 900px) {
  /* 效果图上传：两个并排，浅色在左深色在右（和册子里主题切换的顺序一致） */
.render-upload {
  display: flex;
  gap: 14px;
}

.render-upload__item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.render-upload__label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

/* 提示文案：说清「为什么」而不只是「要什么」，否则用户会随便传一张导致点位错位 */
.render-hint {
  margin: 0;
  font-size: 12px;
  line-height: 1.7;
  color: var(--el-text-color-secondary);
}

.designer-toolbar {
    flex-wrap: wrap;
    gap: 8px;
    padding: 8px 12px;
  }

  /* 返回 + 标题占一行（标题允许省略号，不能把行撑破） */
  .tb-left {
    flex: 1 1 100%;
    min-width: 0;
  }

  .tb-title {
    min-width: 0;
  }

  /* 操作区整段换到下一行，内部自己 wrap */
  .tb-mid {
    flex: 1 1 100%;
    order: 3;
  }

  /* 保存状态与保存按钮靠右，与操作区同一视觉区但独立换行 */
  .tb-right {
    flex: 0 0 auto;
    order: 2;
  }

  /* 户型图下拉在窄屏固定 190px 太占宽，收到 140 */
  .tb-mid :deep(.w-190px) {
    width: 140px !important;
  }
}

.tb-right {
  display: flex;
  align-items: center;
}

.size-text {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.hidden-preview {
  display: none;
}

.style-opt {
  display: flex;
  align-items: center;
  gap: 8px;
}

.style-opt-img {
  width: 32px;
  height: 22px;
  object-fit: cover;
  border-radius: 4px;
  background: var(--el-fill-color-light);
}

.style-empty {
  padding: 12px;
  text-align: center;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.crop-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.crop-footer-tip {
  margin-right: 12px;
  font-size: 12px;
  color: var(--text-secondary);
}
</style>
