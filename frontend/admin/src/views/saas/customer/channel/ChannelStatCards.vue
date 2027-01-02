<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div v-loading="loading" class="channel-grid">
    <div
      v-for="stat in statList"
      :key="stat.channelId"
      class="channel-card"
      :class="{ 'is-active': activeChannelId === stat.channelId, 'is-off': stat.enabled === 0 }"
      @click="emit('pick', stat.channelId)"
    >
      <div class="card-head">
        <span class="card-name">{{ stat.channelName }}</span>
        <el-tag v-if="stat.enabled === 0" size="small" type="info" effect="plain">停用</el-tag>
        <span v-if="stat.channelCode" class="card-code mono">{{ stat.channelCode }}</span>
      </div>

      <div class="card-numbers">
        <div class="num-item">
          <span class="num">{{ stat.customerCount }}</span>
          <span class="num-label">客户</span>
        </div>
        <div class="num-item">
          <span class="num">{{ stat.dealCount }}</span>
          <span class="num-label">签约</span>
        </div>
        <div class="num-item">
          <span class="num">￥{{ money(stat.dealAmount) }}</span>
          <span class="num-label">成交额</span>
        </div>
      </div>

      <div class="rate-row">
        <el-progress
          :percentage="Math.round((stat.conversionRate || 0) * 100)"
          :stroke-width="6"
          :show-text="false"
          class="rate-bar"
        />
        <span class="rate-txt">转化 {{ percent(stat.conversionRate) }}</span>
      </div>
    </div>

    <el-empty
      v-if="!loading && statList.length === 0"
      description="还没有配置渠道，点右上角「管理渠道」新增"
    />
  </div>
</template>

<script setup lang="ts">
import type { CustomerChannelStatVO } from '@/api/saas/customer'

/**
 * 渠道转化卡片
 *
 * 从 channel/index.vue 拆出来：那个页面还要放合计条 + 客户列表，
 * 卡片连样式一起塞进去会破 400 行维护线。
 *
 * conversionRate 直接用后端算好的值（0 分母已处理成 0），前端只做百分比格式化 ——
 * 在前端再除一次的话，两处的 0 分母处理迟早会不一致。
 */
defineOptions({ name: 'CustomerChannelStatCards' })

defineProps<{
  statList: CustomerChannelStatVO[]
  activeChannelId?: number
  loading?: boolean
}>()

const emit = defineEmits(['pick'])

const money = (value?: number | string) => {
  const num = Number(value || 0)
  if (!num) return '0'
  // 成交金额可能到百万级，超万用「万」更易读
  return num >= 10000 ? `${(num / 10000).toFixed(2)} 万` : num.toFixed(2)
}

const percent = (rate?: number) => `${((rate || 0) * 100).toFixed(1)}%`
</script>

<style lang="scss" scoped>
.channel-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 16px;
  min-height: 60px;
}

.channel-card {
  padding: 16px 16px 16px;
  background: var(--container-bg, var(--color-palette-ffffff));
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 12px;
  cursor: pointer;
  transition: box-shadow 0.2s ease, transform 0.2s ease;

  &:hover {
    box-shadow: 0 4px 16px rgba(28, 27, 46, 0.08);
    transform: translateY(-1px);
  }

  &.is-active {
    border-color: var(--brand-primary, var(--color-palette-2157ac));
    box-shadow: 0 0 0 2px rgba(33, 87, 172, 0.12);
  }

  /* 停用的渠道压暗：它出现在这里是因为「历史客户还挂着它」，不是因为它还能被选 */
  &.is-off {
    opacity: 0.62;
  }
}

.card-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.card-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.card-code {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-left: auto;
}

.card-numbers {
  display: flex;
  gap: 12px;
  margin-bottom: 12px;
}

.num-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.num {
  font-size: 17px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}

.num-label {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.rate-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.rate-bar {
  flex: 1;
}

.rate-txt {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  white-space: nowrap;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
</style>
