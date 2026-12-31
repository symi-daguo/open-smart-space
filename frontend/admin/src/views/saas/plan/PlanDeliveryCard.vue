<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    方案交付卡片

    与表格视图的分工：表格是财务视角（金额 / 毛利 / 折扣），这张卡片是交付视角
    （图传了没、点位布了没、设备绑了没、链接发出去没）。
    同一行数据，两种人看不同的东西 —— 财务不用在卡片里找毛利，设计也不用在表格里找点位数。
  -->
  <div class="pdc" :class="{ 'is-active': active }" @click="$emit('open', item)">
    <!-- 户型图缩略图：有图就显示，没图明确说「缺户型图」，不要留一块空白让人猜 -->
    <div class="pdc__thumb">
      <img
        v-if="item.floorplanUrl && !brokenCovers[item.planId]"
        :src="item.floorplanUrl"
        alt=""
        loading="lazy"
        @error="markBroken(item.planId)"
      />
      <div v-else class="pdc__thumb-empty">
        <Icon icon="ep:picture-outline" :size="22" />
        <span>缺户型图</span>
      </div>
      <span v-if="item.shareCount" class="pdc__badge" :title="`${item.shareCount} 条有效分享链接`">
        <Icon icon="mdi:share-variant-outline" :size="11" />
        {{ item.shareCount }}
      </span>
    </div>

    <div class="pdc__main">
      <div class="pdc__title-row">
        <span class="pdc__name" :title="item.planName">{{ item.planName }}</span>
        <el-tag :type="stageMeta.type" effect="light" size="small" round>{{ item.stageName }}</el-tag>
      </div>

      <div class="pdc__sub">
        <span v-if="item.planNo" class="tabular-nums">{{ item.planNo }}</span>
        <span v-if="item.customerName">{{ item.customerName }}</span>
        <span v-else class="pdc__warn">未关联客户</span>
        <span v-if="item.projectName" :title="item.projectName">{{ item.projectName }}</span>
      </div>

      <!-- 四个计数是交付进度的骨架：少一个都说明这一步没走完 -->
      <div class="pdc__stats">
        <span class="pdc__stat" :class="{ 'is-zero': !item.roomCount }">
          <Icon icon="mdi:floor-plan" :size="13" />{{ item.roomCount || 0 }} 房间
        </span>
        <span class="pdc__stat" :class="{ 'is-zero': !item.placedCount }">
          <Icon icon="mdi:map-marker-radius-outline" :size="13" />{{ item.placedCount || 0 }} 点位
        </span>
        <span class="pdc__stat" :class="{ 'is-zero': !item.boundCount }">
          <Icon icon="mdi:access-point" :size="13" />{{ item.boundCount || 0 }} 绑设备
        </span>
        <span v-if="unplaced > 0" class="pdc__stat is-warn">
          <Icon icon="mdi:alert-outline" :size="13" />{{ unplaced }} 未放置
        </span>
      </div>

      <div class="pdc__foot">
        <span class="pdc__amount tabular-nums">{{ formatMoney(item.finalAmount) }}</span>
        <span v-if="item.todo" class="pdc__todo" :title="item.todo">{{ item.todo }}</span>
        <span v-else-if="item.lastViewTime" class="pdc__todo is-ok">
          客户最近打开：{{ formatDate(item.lastViewTime, 'MM-DD HH:mm') }}
        </span>
      </div>

      <!--
        下一步动作跟阶段走：阶段不同，该干的事本来就不同。

        四个按钮**样式必须一致**（同尺寸 + 同边框 + 同底色）。
        之前「更多」用了 text 类型：它没有边框也没有底色，视觉上比旁边三个矮一截、
        文字还往下掉半个基线，一排按钮看着像没对齐。
        下拉菜单用普通按钮承载，视觉就齐了。
      -->
      <div class="pdc__actions" @click.stop>
        <el-button size="small" type="primary" plain @click="$emit('design', item)">
          <Icon :icon="needsDesign ? 'ep:edit-pen' : 'ep:view'" class="mr-3px" />
          {{ needsDesign ? '继续设计' : '设计器' }}
        </el-button>
        <el-button size="small" @click="$emit('view', item)">演示</el-button>
        <el-button size="small" @click="$emit('share', item)">分享</el-button>
        <el-dropdown trigger="click" @command="(cmd: string) => $emit('action', cmd, item)">
          <el-button size="small">
            更多<Icon icon="ep:arrow-down" class="ml-2px" />
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-hasPermi="['saas:plan:create']" command="copy">另存为新方案</el-dropdown-item>
              <el-dropdown-item command="deck">演示册（HTML）</el-dropdown-item>
              <el-dropdown-item command="doc">方案交付册</el-dropdown-item>
              <el-dropdown-item command="export">导出清单</el-dropdown-item>
              <el-dropdown-item command="cost">成本核算</el-dropdown-item>
              <el-dropdown-item command="material">材料</el-dropdown-item>
              <el-dropdown-item v-if="aiEnabled" command="ai" v-hasPermi="['saas:plan:update']">
                AI 生成（调 A）
              </el-dropdown-item>
              <el-dropdown-item command="convert">转下单</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 户型图 URL 可能指向已被清理的旧附件；图片加载失败时切到「缺户型图」占位，
 * 而不是留一张破图在卡片上（现场给客户看方案时很扎眼）。
 */
const brokenCovers = ref<Record<number, boolean>>({})
const markBroken = (id: number) => {
  brokenCovers.value = { ...brokenCovers.value, [id]: true }
}
import { computed, ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { formatMoney } from '@/utils/format'
import { PLAN_STAGE_META, type PlanDeliveryVO } from '@/api/saas/plan/delivery'

defineOptions({ name: 'PlanDeliveryCard' })

const props = defineProps<{
  item: PlanDeliveryVO
  /** 户型图板块会高亮「缺图」的那几张，用不上时可不管 */
  active?: boolean
  /** 方案 AI 生成对接位是否开启（B-1，默认关闭） */
  aiEnabled?: boolean
}>()

defineEmits<{
  open: [item: PlanDeliveryVO]
  design: [item: PlanDeliveryVO]
  view: [item: PlanDeliveryVO]
  share: [item: PlanDeliveryVO]
  action: [cmd: string, item: PlanDeliveryVO]
}>()

const stageMeta = computed(
  () => PLAN_STAGE_META[props.item.stage] || { label: '未知', type: 'info', hint: '' }
)

/** 配了明细但没放到图上 —— 这些点位在分享页与 PDF 里都不会出现 */
const unplaced = computed(() => Math.max(0, (props.item.itemCount || 0) - (props.item.placedCount || 0)))

/** 阶段 0/1 说明图还没弄好，主按钮该是「继续设计」而不是「看设计器」 */
const needsDesign = computed(() => props.item.stage <= 2)
</script>

<style scoped>
.pdc {
  display: flex;
  gap: 14px;
  padding: 12px;
  cursor: pointer;
  background: var(--surface-card);
  border: 1px solid var(--border-light);
  border-radius: 10px;
  transition:
    border-color 0.18s ease,
    box-shadow 0.18s ease;
}

.pdc:hover {
  border-color: var(--accent-text);
  box-shadow: 0 2px 10px rgb(0 0 0 / 6%);
}

.pdc.is-active {
  border-color: var(--accent-text);
}

/* 缩略图固定 4:3：卡片高度才能对齐成一排，不然长短不一很难扫读 */
.pdc__thumb {
  position: relative;
  flex: none;
  width: 132px;
  height: 99px;
  overflow: hidden;
  background: var(--surface-subtle);
  border: 1px solid var(--border-light);
  border-radius: 8px;

  img {
    width: 100%;
    height: 100%;
    object-fit: contain;
  }
}

.pdc__thumb-empty {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: center;
  justify-content: center;
  height: 100%;
  font-size: 11px;
  color: var(--text-placeholder);
}

.pdc__badge {
  position: absolute;
  right: 5px;
  bottom: 5px;
  display: inline-flex;
  gap: 2px;
  align-items: center;
  padding: 1px 5px;
  font-size: 10px;
  line-height: 14px;
  color: var(--accent-text);
  background: var(--state-info-bg);
  border-radius: 8px;
}

.pdc__main {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
}

.pdc__title-row {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
}

.pdc__name {
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pdc__sub {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
  font-size: 12px;
  color: var(--text-secondary);
}

.pdc__warn {
  color: var(--danger-text);
}

.pdc__stats {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 12px;
  color: var(--text-regular);
}

.pdc__stat {
  display: inline-flex;
  gap: 3px;
  align-items: center;

  /* 0 值压淡：一眼能看出「这一步还没做」，而不用逐个读数字 */
  &.is-zero {
    color: var(--text-placeholder);
  }

  &.is-warn {
    color: var(--danger-text);
  }
}

.pdc__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
  align-items: baseline;
  min-width: 0;
}

.pdc__amount {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.pdc__todo {
  overflow: hidden;
  font-size: 12px;
  color: var(--text-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;

  &.is-ok {
    color: var(--accent-text);
  }
}

/*
 * 四个按钮**四等分撑满**，不再靠内容宽度排。
 *
 * 原来用 flex 按内容排：卡片最窄 400px，减 padding 和左侧缩略图后按钮区只剩 232px，
 * 而四个按钮（设计器/演示/分享/更多）加起来要 470px —— 溢出部分直接被卡片裁掉，
 * 表现就是「更多」右边被切平。
 *
 * 改 grid 四等分 + 按钮 width:100%：格子在，按钮就在，永远不会横向溢出。
 * 文字过长时用 ellipsis 收尾，也不会把格子撑开。
 */
.pdc__actions {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
  align-items: center;
  margin-top: 2px;

  :deep(.el-button) {
    width: 100%;
    min-width: 0;
    padding-right: 4px;
    padding-left: 4px;
  }

  :deep(.el-button > span) {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  /*
   * 里面混了 el-button 和 el-dropdown > el-button 两种结构。
   * el-dropdown 默认是 inline-block，在 flex 行里会按文字基线对齐，
   * 结果「更多」比旁边三个低 1-2px。统一按块级居中，四颗按钮才在同一水平线上。
   */
  :deep(.el-dropdown) {
    display: inline-flex;
    align-items: center;
  }

  :deep(.el-button) {
    margin-left: 0;
  }
}

@media (width <= 720px) {
  .pdc__thumb {
    width: 96px;
    height: 72px;
  }
}
</style>
