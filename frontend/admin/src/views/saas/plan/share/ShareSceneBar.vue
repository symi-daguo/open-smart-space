<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="sb">
    <!-- 进度条压在场景条上方：客户点了之后要知道「现在播到哪了」，
         不然四五个动作串起来他会以为卡住了 -->
    <div v-if="playing" class="sb__progress">
      <i :style="{ width: `${Math.round(progress * 100)}%` }" />
    </div>

    <div class="sb__list">
      <button
        v-for="scene in scenes"
        :key="scene.id"
        class="sb__item"
        :class="{ 'is-on': String(activeId) === String(scene.id) }"
        :disabled="playing && String(activeId) !== String(scene.id)"
        @click="$emit('play', scene)"
      >
        <Icon :icon="iconOf(scene.category)" :size="17" />
        <span class="sb__name">{{ scene.name }}</span>
        <!-- 这个场景有几条动作落在你的设备上。没有数字的按钮客户不敢点 -->
        <em v-if="scene.matchedActions" class="sb__count">{{ scene.matchedActions }}</em>
      </button>

      <!--
        复位跟场景按钮排在同一张网格里。
        以前它是 .sb 的第二个 flex 子项，一行放满场景后会单独折到下一行，
        右边空一大片 —— 客户看着像「少了一个场景」。
        放进网格末尾：11 个格子 = 6 + 5 两行，最后一行右边少一个正好是奇数补齐。
      -->
      <button v-if="hasPlayed" class="sb__item sb__item--reset" @click="$emit('reset')">
        <Icon icon="mdi:restore" :size="17" />
        <span class="sb__name">复位</span>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { SharedScene } from '@/api/saas/plan/share'

defineProps<{
  scenes: SharedScene[]
  activeId?: any
  playing: boolean
  progress: number
  hasPlayed: boolean
}>()

defineEmits<{
  (e: 'play', scene: SharedScene): void
  (e: 'reset'): void
}>()

/**
 * 场景分类 → 图标
 *
 * 用 iconify 的 mdi（与项目其它页面同一套），不用 emoji ——
 * emoji 在不同手机上的字形差异很大，客户在聊天软件里看到的可能是个方框。
 */
const ICON_BY_CATEGORY: Record<string, string> = {
  回家: 'mdi:home-import-outline',
  离家: 'mdi:home-export-outline',
  观影: 'mdi:movie-open-outline',
  就餐: 'mdi:silverware-fork-knife',
  睡眠: 'mdi:bed-outline',
  起夜: 'mdi:weather-night',
  会客: 'mdi:account-group-outline',
  晨起: 'mdi:sun-clock-outline',
  安防: 'mdi:shield-home-outline',
  全屋: 'mdi:home-outline'
}

const iconOf = (category?: string) => ICON_BY_CATEGORY[category || ''] || 'mdi:tune-variant'
</script>

<style lang="scss" scoped>
/*
 * 场景条**不再浮在画布上**。
 *
 * 原来是 absolute + bottom:16px 压在户型图底部，客户反馈「挡住了平面图」。
 * 图上留 16% 空位也只是把遮挡挪了个位置 —— 只要它盖在画布上，就一定会挡。
 * 现在改成普通流式元素：画布占上面，场景条占下面一条，互不侵犯。
 */
.sb {
  position: relative;
  flex: none;
  margin: 0 auto 12px;
  width: min(880px, calc(100% - 32px));
  padding: 8px;
  background: var(--surface-card);
  border: 1px solid var(--border-base);
  border-radius: 14px;
  box-shadow: 0 6px 24px rgb(28 27 46 / 10%);
  /*
   * 不要 transform: translateX(-50%)。
   *
   * 那是 position:absolute + left:50% 时代的居中的做法。
   * 改成流式布局后它还在，把整条左移半个宽度 —— 实测 barX = -137，跑到画布外面。
   * 现在靠 margin: 0 auto 居中，transform 必须删干净。
   */
}

/*
 * 进度条**不能占布局**。
 *
 * 原来它是普通块：播放时出现 → 场景条长高 9px → 而场景条是 flex:none、
 * 画布是 flex:1，于是画布高度被挤掉 9px → ResizeObserver 触发 fit() 重算
 * → 整张户型图缩小 1.3% → 播完又弹回来。
 * 实测：点场景后 svg 从 622×634 变成 614×626，2 秒后恢复 —— 就是客户说的「抖一下」。
 *
 * 改成绝对定位贴在场景条顶部，视觉上还是那条进度线，但不再挤压画布。
 */
.sb__progress {
  position: absolute;
  top: 0;
  left: 10px;
  right: 10px;
  height: 3px;
  margin-bottom: 0;
  overflow: hidden;
  background: var(--surface-subtle);
  border-radius: 2px;

  i {
    display: block;
    height: 100%;
    background: var(--accent-text);
    transition: width 60ms linear;
  }
}

/*
 * 场景按钮：一层放不下就**两行等数量**，不是「能塞几个塞几个」。
 *
 * 原来是 flex-wrap + center：11 个按钮在 880px 里排成 8 + 3，
 * 第二行右边空一大片、看着像缺了一半；复位按钮还单独折到第三行。
 * 改成列优先网格：行数固定 2 行，列数 = ceil(数量 / 2)，每行数量相等，
 * 按钮宽度均分，右边不会空。
 */
.sb__list {
  display: grid;
  grid-auto-flow: column;
  grid-template-rows: repeat(2, minmax(0, auto));
  grid-auto-columns: minmax(0, 1fr);
  gap: 6px;
  justify-content: center;
}

/* 只有一行（场景少 / 窄屏）时不分两行，避免出现半空列 */
@media (max-width: 760px) {
  .sb__list {
    grid-auto-flow: row;
    grid-template-rows: none;
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

.sb__item {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  padding: 8px 14px;
  font-size: 13px;
  color: var(--text-regular);
  cursor: pointer;
  background: transparent;
  border: 1px solid transparent;
  border-radius: 10px;
  transition:
    background-color 160ms ease,
    color 160ms ease,
    border-color 160ms ease;

  &:hover:not(:disabled) {
    background: var(--surface-subtle);
  }

  &.is-on {
    color: var(--accent-text);
    background: var(--state-info-bg);
    border-color: var(--accent-text);
  }

  &:disabled {
    cursor: default;
    opacity: 0.45;
  }
}

.sb__count {
  padding: 0 5px;
  font-size: 11px;
  font-style: normal;
  line-height: 15px;
  color: var(--text-secondary);
  background: var(--surface-subtle);
  border-radius: 8px;
}

/* 复位：和场景按钮同尺寸进网格，只把配色压淡，一眼能区分但不错位 */
.sb__item--reset {
  color: var(--text-secondary);
  border-color: var(--border-base);

  &:hover {
    color: var(--accent-text);
  }
}

/*
 * 手机竖屏：场景条留在流内占一行（父级是 .sp-stage 的 flex column）。
 * 桌面靠绝对定位浮在画布底部中央，手机上那样会盖住户型图。
 *
 * 一行排下而不是换行：换行后场景条吃掉两行 90px，
 * 画布下面会空出一段「场景条自己的留白」。三个场景均分宽度，五个以上横向滑。
 */
@media (max-width: 860px) {
  .sb {
    position: static;
    width: auto;
    margin: 0 12px 12px;
    padding: 6px;
    transform: none;
    box-shadow: none;
  }

  .sb__list {
    flex-wrap: nowrap;
    gap: 4px;
    overflow-x: auto;
    scrollbar-width: none;

    &::-webkit-scrollbar {
      display: none;
    }
  }

  .sb__item {
    flex: 1 1 0;
    gap: 4px;
    justify-content: center;
    min-width: 0;
    padding: 7px 5px;
    font-size: 11.5px;
    white-space: nowrap;

    /* 图标尺寸是组件属性给的，CSS 才能压到移动端合适的 15px */
    :deep(svg) {
      width: 15px;
      height: 15px;
    }
  }

  /* 动作条数在手机上让名字被截断，得不偿失：客户更想看的是「这场景叫什么」 */
  .sb__count {
    display: none;
  }

  .sb__name {
    overflow: hidden;
    text-overflow: ellipsis;
  }
}

/* 打印时场景条没意义（点不了），交给外层隐藏 */
@media print {
  .sb {
    display: none;
  }
}
</style>
