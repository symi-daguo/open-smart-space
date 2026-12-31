<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    指标数据条

    这一页的主视觉锚点：数字 40px 强调色横贯整页，宽度均分。
    上一版把指标做成白色小卡（22px 数字），在 16:9 的纸上只比正文大一号，
    整页仍然「只有字」。参考版的 QuoteSlide 合计卡：
    数字比它上面那行标签大 3 倍以上，一眼先看到数，再读标签。
  -->
  <div class="dmb" :class="{ 'is-dense': metrics.length >= 6 }">
    <div v-for="m in metrics" :key="m.label" class="dmb__cell">
      <p class="dmb__num">
        <span class="dmb__value">{{ m.value }}</span>
        <span v-if="m.unit" class="dmb__unit">{{ m.unit }}</span>
      </p>
      <p class="dmb__label">{{ m.label }}</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { DocMetricVO } from '@/api/saas/plan/doc'

defineOptions({ name: 'DocMetricBand' })

defineProps<{ metrics: DocMetricVO[] }>()
</script>

<style scoped>
.dmb {
  display: grid;
  flex-shrink: 0;
  grid-auto-columns: minmax(0, 1fr);
  grid-auto-flow: column;
  padding: var(--dp-gap) var(--dp-gap-lg);
  background: var(--dp-weak);
  border-radius: var(--dp-radius);
}

.dmb__cell {
  min-width: 0;
  padding: 0 var(--dp-gap-lg);
  border-left: 1px solid var(--dp-line);

  &:first-child {
    padding-left: 0;
    border-left: 0;
  }
}

.dmb__num {
  display: flex;
  align-items: flex-start;
  margin: 0;
  overflow: hidden;
  white-space: nowrap;
}

/* 数字用等宽数字（tabular-nums）：五个数并排时小数位才对齐 */
.dmb__value {
  overflow: hidden;
  font-size: var(--dp-fs-display);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  line-height: var(--dp-lh-display);
  letter-spacing: -0.02em;
  color: var(--dp-accent);
  text-overflow: ellipsis;
}

/* 单位做上标：数字是主角，单位只交代量纲，不参与比较 */
.dmb__unit {
  margin-top: var(--dp-gap-sm);
  margin-left: 0.08em;
  font-size: var(--dp-fs-sub);
  font-weight: 600;
  line-height: 1;
  color: var(--dp-accent);
  opacity: 0.72;
}

.dmb__label {
  margin: var(--dp-gap-sm) 0 0;
  overflow: hidden;
  font-size: var(--dp-fs-note);
  line-height: var(--dp-lh-note);
  color: var(--dp-sub);
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ≥6 个指标：降到阶梯的下一档（28px），而不是现编一个 34px */
.dmb.is-dense .dmb__value {
  font-size: var(--dp-fs-title);
}

.dmb.is-dense .dmb__cell {
  padding: 0 var(--dp-gap);
}

/* 打印兜底：背景不输出，靠发丝线保住「一条数据带」的形状 */
@media print {
  .dmb {
    border: 1px solid var(--dp-rule);
  }

  .dmb__cell {
    border-left-color: var(--dp-rule);
  }
}

@media screen and (width <= 860px) {
  .dmb {
    grid-auto-flow: row;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    row-gap: var(--dp-gap);
  }

  .dmb__cell:nth-child(odd) {
    padding-left: 0;
    border-left: 0;
  }

  .dmb__value {
    font-size: var(--dp-fs-title);
  }
}
</style>
