<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    报价块

    <p>金额**只从这里来**（服务端按当前报价实时装配的 {@code quoteData}），
    不从文案里取。此前曾发生的泄漏就是「把 ￥5246 写进 bullets」造成的 ——
    文案会存库、会随件发给客户，而价格应该随报价单变。

    <p>{@code stripped=true} 表示这是客户分享出口：一个数字都不显示。
    不是「显示为空」，是换一句话说清楚 —— 空着客户会以为漏发了。
  -->
  <div class="dq">
    <p v-if="data.stripped" class="dq__mask">
      <Icon icon="mdi:file-document-outline" :size="15" />
      <span>价格由设计师在正式报价单中给出，本册只交代清单范围与口径。</span>
    </p>

    <template v-else>
      <div class="dq__grid">
        <div v-if="data.totalAmount != null" class="dq__cell">
          <span class="dq__label">设备清单价</span>
          <strong class="dq__value">{{ formatMoney(data.totalAmount) }}</strong>
        </div>
        <div v-if="discountText" class="dq__cell">
          <span class="dq__label">折扣</span>
          <strong class="dq__value">{{ discountText }}</strong>
        </div>
        <div v-if="data.finalAmount != null" class="dq__cell">
          <span class="dq__label">应付合计</span>
          <strong class="dq__value is-accent">{{ formatMoney(data.finalAmount) }}</strong>
        </div>
        <div class="dq__cell">
          <span class="dq__label">清单项数</span>
          <strong class="dq__value">{{ data.itemCount }} 项</strong>
        </div>
      </div>
      <p v-if="data.note" class="dq__note">{{ data.note }}</p>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { DocQuoteVO } from '@/api/saas/plan/doc'
import { formatMoney } from '@/utils/format'

defineOptions({ name: 'DocQuoteBlock' })

const props = defineProps<{ data: DocQuoteVO }>()

/** 1.0 折等于没打折，显示出来反而像在邀功 */
const discountText = computed(() => {
  const d = Number(props.data.discount)
  if (!Number.isFinite(d) || d <= 0 || d >= 1) {
    return ''
  }
  return `${Number((d * 10).toFixed(2))} 折`
})
</script>

<style scoped>
.dq {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.dq__mask {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 10px 12px;
  margin: 0;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--dp-sub);
  background: var(--dp-surface);
  border-radius: 6px;
}

.dq__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(120px, 1fr));
  gap: 8px;
}

.dq__cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 10px;
  background: var(--dp-surface);
  border-radius: 6px;
}

.dq__label {
  font-size: 11px;
  color: var(--dp-sub);
}

.dq__value {
  font-size: 16px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--dp-text);

  &.is-accent {
    color: var(--dp-accent);
  }
}

.dq__note {
  margin: 0;
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--dp-sub);
}
</style>
