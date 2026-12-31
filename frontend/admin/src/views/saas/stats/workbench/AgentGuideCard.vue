<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="guide">
    <div class="guide__head">
      <Icon icon="ep:setting" :size="14" />
      <span>{{ guide.title }}</span>
    </div>
    <p class="guide__intro">{{ guide.intro }}</p>

    <div class="guide__section">
      <div class="guide__label">怎么配置（3 步）</div>
      <ol class="guide__steps">
        <li v-for="(s, i) in guide.steps" :key="i">{{ s }}</li>
      </ol>
      <pre v-if="guide.sqlExample" class="guide__code">{{ guide.sqlExample }}</pre>
    </div>

    <div class="guide__section">
      <div class="guide__label">
        默认能读的范围
        <span class="guide__tag is-read">只读</span>
      </div>
      <ul class="guide__list">
        <li v-for="(s, i) in guide.defaultScopes" :key="i">{{ s }}</li>
      </ul>
    </div>

    <div class="guide__section">
      <div class="guide__label">
        明确不做的事
        <span class="guide__tag is-deny">禁止</span>
      </div>
      <ul class="guide__list is-deny">
        <li v-for="(s, i) in guide.denied" :key="i">{{ s }}</li>
      </ul>
    </div>

    <div v-if="guide.howToAdjust" class="guide__section">
      <div class="guide__label">怎么调整权限</div>
      <p class="guide__text">{{ guide.howToAdjust }}</p>
    </div>

    <div v-if="guide.riskNote" class="guide__risk">
      <Icon icon="ep:warning-filled" :size="13" />
      <span>{{ guide.riskNote }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 助手未配置时的引导卡片
 *
 * 为什么单独一个组件：引导内容有五段（步骤/示例/可读范围/禁止项/调整方法/风险提示），
 * 塞进 AgentPanel 会让那个文件继续膨胀，而且这段文案改的频率和聊天逻辑不一样。
 *
 * 内容全部来自后端 AgentChatGuide —— 权限口径必须和实现保持一致，
 * 写死在前端就会在改了后端之后说谎。
 */
defineOptions({ name: 'AgentGuideCard' })

interface Guide {
  title: string
  intro: string
  steps: string[]
  sqlExample?: string
  defaultScopes: string[]
  denied: string[]
  howToAdjust?: string
  riskNote?: string
}

defineProps<{ guide: Guide }>()
</script>

<style lang="scss" scoped>
.guide {
  padding: 12px 12px;
  font-size: 12px;
  line-height: 1.65;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.guide__head {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 4px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.guide__intro {
  margin: 0 0 8px;
  color: var(--el-text-color-secondary);
}

.guide__section {
  margin-bottom: 8px;
}

.guide__label {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 4px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.guide__tag {
  padding: 0 8px;
  font-size: 10px;
  font-weight: 400;
  line-height: 15px;
  border-radius: 4px;

  &.is-read {
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
  }

  &.is-deny {
    color: var(--el-color-danger);
    background: var(--el-color-danger-light-9);
  }
}

.guide__steps,
.guide__list {
  padding-left: 16px;
  margin: 0;

  li {
    margin-bottom: 4px;
  }
}

.guide__list.is-deny li {
  color: var(--el-color-danger);
}

.guide__code {
  padding: 8px 8px;
  margin: 8px 0 0;
  overflow-x: auto;
  font-family: var(--el-font-family-mono, monospace);
  font-size: 11px;
  line-height: 1.5;
  color: var(--el-text-color-regular);
  white-space: pre-wrap;
  word-break: break-all;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

.guide__text {
  margin: 0;
}

.guide__risk {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  padding: 8px 8px;
  margin-top: 8px;
  font-size: 11px;
  line-height: 1.6;
  color: var(--el-color-warning);
  background: var(--el-color-warning-light-9);
  border-radius: 4px;
}
</style>
