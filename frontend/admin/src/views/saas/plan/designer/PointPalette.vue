<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <aside class="point-palette">
    <!-- 一、点位类型：决定了拖上去的点位长什么样、算哪一类 -->
    <div class="pp-section">
      <div class="pp-title">点位类型</div>
      <div class="type-grid">
        <div
          v-for="t in POINT_TYPES"
          :key="t.value"
          class="type-chip"
          :class="{ 'is-active': pointType === t.value }"
          @click="emit('update:pointType', t.value)"
        >
          <el-icon :size="15" :color="t.color">
            <component :is="pointIcon(t.value)" />
          </el-icon>
          <span>{{ t.label }}</span>
        </div>
      </div>
    </div>

    <!-- 二、点位图标：从「点位图标库」读，不再用写死的 8 个 Element 图标。
         选中的 icon_key 会随拖拽 payload 一起落库（plan_item.icon_key） -->
    <div class="pp-section">
      <div class="pp-title">
        点位图标
        <span class="pp-hint">不选则用类型默认图标</span>
      </div>
      <PointIconPicker v-model="selectedIconKey" :point-type="pointType" />
    </div>

    <!-- 三、产品列表：拖到画布 = 新增明细 + 落点 -->
    <div class="pp-section pp-grow">
      <div class="pp-title">
        产品
        <span class="pp-hint">拖到画布放置</span>
      </div>
      <el-input v-model="keyword" size="small" placeholder="搜索名称 / 型号" clearable>
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <div v-loading="loading" class="prod-list">
        <div
          v-for="p in products"
          :key="p.id"
          class="prod-item"
          draggable="true"
          :title="`${p.name}${p.model ? ' · ' + p.model : ''}`"
          @dragstart="onDragStart($event, {
            kind: 'product',
            productId: p.id,
            pointType,
            iconKey: selectedIconKey || undefined,
            // 产品名一起带上：落点时要按名字匹配图标（「吸顶灯」→ mdi:ceiling-light）
            productName: p.name
          })"
        >
          <!-- 缩略图：设计师是靠看图选设备的，纯文字列表在原平台是没有的。
               图片可能没导入（本机 12102 条产品目前 image_url 全空），
               无图时给一个占位，避免卡片高度跳动 -->
          <div class="pi-thumb">
            <img v-if="p.imageUrl" :src="p.imageUrl" alt="" loading="lazy" />
            <Icon v-else icon="ep:picture" class="pi-thumb-empty" />
          </div>
          <div class="pi-main">
            <div class="pi-name">{{ p.name }}</div>
            <div class="pi-sub">{{ p.model || '无型号' }} · ¥{{ money(p.marketPrice) }}</div>
          </div>
          <Icon icon="ep:rank" class="pi-grip" />
        </div>
        <el-empty v-if="!loading && !products.length" description="没有匹配的产品" :image-size="48" />
      </div>
      <!-- 分页条常驻底部：产品上万条，没有它就只能靠改关键字一页页试 -->
      <div v-if="total > PAGE_SIZE" class="pp-pager">
        <span class="pp-total">共 {{ total }} 条</span>
        <el-pagination
          :current-page="pageNo"
          :page-size="PAGE_SIZE"
          :total="total"
          layout="prev, pager, next"
          size="small"
          :pager-count="5"
          background
          @current-change="onPageChange"
        />
      </div>
    </div>

    <!-- 四、待放置：方案明细里已经有、但还没在图上定位的点位 -->
    <div v-if="pendingItems.length" class="pp-section">
      <div class="pp-title">
        待放置
        <span class="pp-badge">{{ pendingItems.length }}</span>
      </div>
      <div class="pending-list">
        <div
          v-for="it in pendingItems"
          :key="it.id"
          class="pending-item"
          draggable="true"
          @dragstart="onDragStart($event, { kind: 'item', itemId: it.id })"
        >
          <el-icon :size="13" :color="pointTypeMeta(it.pointType).color">
            <component :is="pointIcon(it.pointType)" />
          </el-icon>
          <span class="pend-name">{{ it.productName || '未命名产品' }}</span>
          <span class="pend-qty">×{{ it.quantity || 1 }}</span>
        </div>
      </div>
    </div>
  </aside>
</template>

<script setup lang="ts">
/**
 * 点位面板（拖拽源）
 *
 * 拖拽用原生 HTML5 DnD：dragstart 时把 payload 写进 dataTransfer，
 * 画布在 drop 里读回来。payload 只有两种：
 *   { kind: 'product', productId, pointType } → 新建明细并落点
 *   { kind: 'item', itemId }                  → 已有明细，只补坐标
 * 不用 mousedown 自绘"拖影"的原因：那样要么引库，要么得自己处理跨容器坐标，
 * 而 HTML5 DnD 的 drop 事件直接给 clientX/clientY，正好喂给 screenToImage。
 */
import { onBeforeUnmount, ref, watch } from 'vue'
import type { DesignerItem } from '@/api/saas/plan/designer'
import { getProductPage } from '@/api/saas/product'
import { POINT_TYPES, pointIcon, pointTypeMeta } from './constants'
import PointIconPicker from './PointIconPicker.vue'

defineProps<{
  pointType: number
  pendingItems: DesignerItem[]
}>()
const emit = defineEmits<{
  (e: 'update:pointType', v: number): void
}>()

/**
 * 当前选中的图标标识（来自图标库）
 *
 * 空字符串 = 不指定，后端按 point_type 兜底，与历史方案的行为一致。
 * 它只在「从产品列表拖新点位」时生效；「待放置」的已有明细不覆盖自己的图标。
 */
const selectedIconKey = ref('')

/**
 * 产品库有上万条 SKU（实测 12102 条），面板必须真分页。
 *
 * 之前是「只拉前 60 条 + 提示输入关键字缩小范围」——这在产品库上万条时等于
 * 把发现能力砍掉了：不知道名字的用户根本翻不到想要的设备。
 * 现在走分页接口，配合关键字搜索，两种找法都能用。
 */
const PAGE_SIZE = 20

const keyword = ref('')
const loading = ref(false)
const products = ref<any[]>([])
const total = ref(0)
const pageNo = ref(1)

const money = (v: any) => Number(v || 0).toFixed(2)

const loadProducts = async () => {
  loading.value = true
  try {
    const data: any = await getProductPage({
      keyword: keyword.value.trim() || undefined,
      pageNo: pageNo.value,
      pageSize: PAGE_SIZE,
    })
    products.value = data?.list || []
    total.value = data?.total || 0
  } finally {
    loading.value = false
  }
}

/** 翻页时回到列表顶部，否则停在上一页的滚动位置会让人以为没翻成功 */
const onPageChange = (p: number) => {
  pageNo.value = p
  loadProducts()
  requestAnimationFrame(() => {
    document.querySelector('.prod-list')?.scrollTo({ top: 0 })
  })
}

let timer: ReturnType<typeof setTimeout> | undefined
watch(keyword, () => {
  if (timer) clearTimeout(timer)
  // 改关键字必须回到第一页，否则可能停在超出新结果集的页号上显示空列表
  timer = setTimeout(() => {
    pageNo.value = 1
    loadProducts()
  }, 300)
})

onBeforeUnmount(() => {
  if (timer) clearTimeout(timer)
})

loadProducts()

const onDragStart = (e: DragEvent, payload: any) => {
  if (!e.dataTransfer) {
    return
  }
  e.dataTransfer.setData('application/x-plan-point', JSON.stringify(payload))
  e.dataTransfer.effectAllowed = 'copy'
}
</script>

<style lang="scss" scoped>
.point-palette {
  display: flex;
  flex-direction: column;
  /* 宽度响应式：窄屏（1366 及以下）给 208px 保住画布空间，
     宽屏（2K/4K）给到 280px，产品名不被截成一两个字。
     clamp 兜住中间连续变化，媒体查询只调上下限与内部排布。 */
  width: clamp(208px, 15vw, 280px);
  min-width: 208px;
  max-width: 280px;
  /* 不要写 height: 100%。
     父级 .designer-body 的高度是 flex:1 算出来的（不是显式值），
     此时百分比高度会被当成 auto，整个面板按内容撑开——
     实测撑到 1372px（父容器只有 731px），分页器直接掉到视口外。
     正确做法是靠 flex 的 align-items:stretch 撑满交叉轴 + min-height:0 允许压缩。 */
  align-self: stretch;
  min-height: 0;
  padding: 12px;
  background: var(--surface-card);
  border-right: 1px solid var(--border-color, var(--color-palette-ebeef5));
  overflow: hidden;
}

.pp-section {
  margin-bottom: 12px;
}

.pp-grow {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}

.pp-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.pp-hint {
  font-weight: 400;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.pp-badge {
  padding: 0 8px;
  font-size: 11px;
  color: var(--accent-text);
  background: var(--state-info-bg);
  border-radius: 8px;
}

.type-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
}

.type-chip {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 8px 0;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-6b7280));
  cursor: pointer;
  border: 1px solid var(--border-color, var(--color-palette-ebeef5));
  border-radius: 8px;
  transition: all 0.12s ease;
}

.type-chip:hover {
  border-color: var(--color-palette-c7d2fe);
  background: var(--state-info-bg);
}

.type-chip.is-active {
  color: var(--accent-text);
  background: var(--state-info-bg);
  border-color: var(--accent-text);
}

.prod-list {
  flex: 1;
  margin-top: 8px;
  overflow-y: auto;
  min-height: 120px;
}

/* 产品缩略图：原平台这个位置是一张接近卡片高度的大图，设计师就是靠图选设备的。
   尺寸写死 40x40 —— 有图无图都不让卡片高度跳动，否则列表滚动时会一直抖。
   颜色全部走 Element Plus 变量，不写十六进制（项目 P0 规则）。 */
.pi-thumb {
  flex: 0 0 40px;
  width: 40px;
  height: 40px;
  border-radius: 8px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--el-fill-color-light);
}

.pi-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.pi-thumb-empty {
  font-size: 18px;
  color: var(--el-text-color-placeholder);
}

.prod-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 8px;
  margin-bottom: 4px;
  cursor: grab;
  background: var(--surface-subtle);
  border: 1px solid transparent;
  border-radius: 8px;
}

.prod-item:hover {
  background: var(--state-info-bg);
  border-color: var(--color-palette-c7d2fe);
}

.prod-item:active {
  cursor: grabbing;
}

.pi-main {
  flex: 1;
  min-width: 0;
}

.pi-name {
  font-size: 12px;
  color: var(--text-primary, var(--color-palette-1c1b2e));
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pi-sub {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  /* 型号可能很长（如 ZX-CG-3000-PRO），不截断会把行撑高、把价格挤出去 */
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pi-grip {
  color: var(--color-palette-c0c4cc);
}

/* 分页条：常驻底部，不随列表滚动。产品上万条，没有它就只能改关键字一页页试。 */
.pp-pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-shrink: 0;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--border-color, var(--color-palette-ebeef5));

  /* Element 的分页器在 208px 宽的容器里默认会换行并顶出边界，
     这里压小间距、隐藏多余的页码，只留「上/下页 + 当前页」。 */
  :deep(.el-pagination) {
    padding: 0;
    font-size: 11px;
    display: flex;
    align-items: center;
    gap: 4px;
  }

  :deep(.el-pager li) {
    min-width: 20px;
    height: 20px;
    line-height: 20px;
    font-size: 11px;
    padding: 0 4px;
    margin: 0 4px;
  }

  :deep(.btn-prev),
  :deep(.btn-next) {
    width: 20px;
    height: 20px;
    min-width: 20px;
  }
}

.pp-total {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  white-space: nowrap;
}

/* 窄屏（1366×768 及以下，笔记本最常见）：隐藏总数只留页码，
   优先保画布宽度——设计器的主战场是画布，不是侧栏。
   注意用 1439 而不是 1440：1440 是最常见的笔记本逻辑宽度，
   写 1440 会让这批用户在标准分辨率上就被砍掉总数显示。 */
@media (max-width: 1439px) {
  .pp-total {
    display: none;
  }

  .pp-pager :deep(.el-pager li) {
    min-width: 18px;
    padding: 0 4px;
  }
}

/* 宽屏（1920 以上）：面板上层留白加大，列表一行能看全产品名与型号 */
@media (min-width: 1921px) {
  .point-palette {
    padding: 16px;
  }

  .prod-item {
    padding: 8px 12px;
  }
}

.pending-list {
  max-height: 132px;
  overflow-y: auto;
}

.pending-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 8px;
  margin-bottom: 4px;
  font-size: 12px;
  cursor: grab;
  background: var(--state-warning-bg);
  border: 1px dashed var(--color-palette-f5c98b);
  border-radius: 8px;
}

.pend-name {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}

.pend-qty {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
