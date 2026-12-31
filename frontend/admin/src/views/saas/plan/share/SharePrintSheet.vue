<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    打印用报告：屏幕上完全不显示，只有 window.print() 时才出现。
    不试图打印交互式画布里的浮层/按钮 —— 打印版和屏显版是两份 DOM，
    这样纸面上的内容才能控制（客户拿到的是一张干净的交付说明，不是截图）。
  -->
  <section class="ps">
    <header class="ps__head">
      <div>
        <h1>{{ planName }}</h1>
        <p class="ps__sub">
          <span v-if="customerName">客户：{{ customerName }}</span>
          <span v-if="planNo">方案编号：{{ planNo }}</span>
          <span v-if="floorName">平面图：{{ floorName }}</span>
          <span>打印日期：{{ today }}</span>
        </p>
      </div>
    </header>

    <h2 class="ps__h2">一、设备清单（{{ deviceRows.length }} 项）</h2>
    <table class="ps__table">
      <thead>
        <tr>
          <th style="width: 34px">序号</th>
          <th style="width: 110px">房间</th>
          <th>设备</th>
          <th style="width: 120px">型号</th>
          <th style="width: 80px">当前状态</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(row, i) in deviceRows" :key="row.key">
          <td>{{ i + 1 }}</td>
          <td>{{ row.room || '—' }}</td>
          <td>{{ row.name }}</td>
          <td>{{ row.model || '—' }}</td>
          <td>{{ row.stateText || '—' }}</td>
        </tr>
        <tr v-if="!deviceRows.length">
          <td colspan="5" class="ps__empty">这个方案还没有点位</td>
        </tr>
      </tbody>
    </table>

    <h2 class="ps__h2">二、场景（{{ scenes.length }} 个）</h2>
    <table class="ps__table">
      <thead>
        <tr>
          <th style="width: 34px">序号</th>
          <th style="width: 100px">场景</th>
          <th style="width: 70px">分类</th>
          <th>说明</th>
          <th style="width: 80px">可执行动作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(scene, i) in scenes" :key="scene.id">
          <td>{{ i + 1 }}</td>
          <td>{{ scene.name }}</td>
          <td>{{ scene.category || '—' }}</td>
          <td>{{ scene.description || '—' }}</td>
          <td>{{ scene.matchedActions }} / {{ scene.totalActions }}</td>
        </tr>
        <tr v-if="!scenes.length">
          <td colspan="5" class="ps__empty">本方案尚未绑定可执行场景的设备</td>
        </tr>
      </tbody>
    </table>

    <!--
      口径说明必须有。
      客户看到设备清单容易理解成「这就是全部工程报价」，实际报价是另一份单据。
      参考项目踩过这个坑，在纸面上写清楚比事后解释便宜得多。
    -->
    <footer v-if="brandName" class="ps__foot">{{ brandName }} · 智能家居交付说明</footer>

    <p class="ps__note">
      说明：本清单列出的是方案中包含的智能设备及其当前状态，
      不含施工辅材、人工与调试费用；工程报价以正式报价单为准。
    </p>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { SharedPlanVO } from '@/api/saas/plan/share'
import { formatDate } from '@/utils/formatTime'
import { itemDisplayName } from '../viewer/deviceLabels'

const props = defineProps<{
  data: SharedPlanVO
  /** 品牌名走 brand_config，不写死 */
  brandName?: string
  /** 当前楼层名：打印的平面图是这一层，清单是全楼层的，标题要说清楚 */
  floorName?: string
}>()

const plan = computed(() => props.data.plan)
const planName = computed(() => plan.value?.planName || '智能家居方案')
const planNo = computed(() => plan.value?.planNo || '')
const customerName = computed(() => plan.value?.customerName || '')
const scenes = computed(() => props.data.scenes || [])
const today = computed(() => formatDate(new Date(), 'YYYY-MM-DD'))

interface DeviceRow {
  key: string
  room: string
  name: string
  model?: string
  stateText?: string
}

const deviceRows = computed<DeviceRow[]>(() => {
  const rows: DeviceRow[] = []
  for (const floorplan of plan.value?.floorplans || []) {
    // 房间名按 roomId 建索引，点位只存了 id
    const roomName = new Map<string, string>()
    for (const room of floorplan.rooms || []) {
      roomName.set(String(room.id), room.name || '')
    }
    for (const item of floorplan.items || []) {
      rows.push({
        key: String(item.id),
        room: (item.roomId && roomName.get(String(item.roomId))) || floorplan.name || '',
        // 产品名可能为空（先画点位后配产品）→ 退回设备域（灯 / 窗帘 / 空调）
        name: itemDisplayName(item) || '—',
        model: item.productModel,
        stateText: item.deviceVisual?.stateText
      })
    }
  }
  return rows
})
</script>

<style lang="scss" scoped>
.ps {
  display: none;
}

@media print {
  .ps {
    display: block;
  }
}

.ps__head {
  display: block;
  padding-bottom: 10px;
  margin-bottom: 14px;
  border-bottom: 2px solid var(--text-primary);

  h1 {
    margin: 0;
    font-size: 20px;
    font-weight: 700;
    color: var(--text-primary);
    overflow-wrap: anywhere;
  }
}

.ps__sub {
  display: flex;
  gap: 16px;
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--text-secondary);
}

/*
 * 品牌名放在页脚单独一行，不放在标题行右侧。
 *
 * 放标题行时被裁过一次：标题块 + 品牌名在 space-between 里争宽度，
 * 方案名一长就把品牌名挤到纸面外，只会切掉一半字 —— 比不显示更难看。
 * 页脚独占一行，长度再长也只是换行。
 */
.ps__foot {
  padding-top: 6px;
  margin-top: 8px;
  font-size: 11px;
  font-weight: 600;
  color: var(--text-secondary);
  text-align: right;
  border-top: 1px solid var(--border-strong);
}

.ps__h2 {
  margin: 12px 0 6px;
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
  /* 标题跟着表格走，不要留在上一页页脚 */
  break-after: avoid;
  page-break-after: avoid;
}

.ps__table {
  width: 100%;
  font-size: 12px;
  border-collapse: collapse;
  /* 不加 fixed 的话，长内容会把表格撑出纸面，最右边两列直接被切掉（实测过） */
  table-layout: fixed;
  /* 整张表不跨页：跨页会把「场景」表切一半，读到一半翻页很难受 */
  break-inside: avoid;
  page-break-inside: avoid;

  th,
  td {
    /* 22 行清单 + 5 行场景要压进 A4 一页，行内边距 5px→3px 能省下 60px 左右 */
    padding: 3px 7px;
    text-align: left;
    border: 1px solid var(--border-strong);
  }

  th {
    font-weight: 600;
    background: var(--surface-subtle);
  }
}

.ps__empty {
  color: var(--text-secondary);
  text-align: center;
}

.ps__note {
  margin-top: 8px;
  font-size: 10px;
  line-height: 1.55;
  color: var(--text-secondary);
}
</style>
