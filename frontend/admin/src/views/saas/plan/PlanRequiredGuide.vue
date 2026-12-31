<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    方案子页面的统一「未选择方案」引导。

    背景：方案设计器 / 演示 / 交付册都挂在具体方案下，但侧边栏把它们做成了独立菜单。
    从菜单直接进来时 route.query.id 是空的，改之前的做法是「照常渲染界面 + 弹一条
    toast」，结果是「未命名方案 + 0 房间」的幽灵界面 —— 所有按钮都能点，
    点了才提示缺少 id，而且 toast 3 秒就没了，人不知道下一步该干什么。

    现在这几个页面在没有 id 时直接渲染这个组件，只给一个出口：去方案列表选方案。
  -->
  <div class="prg">
    <div class="prg__card">
      <Icon icon="ep:folder-opened" :size="60" class="prg__icon" />
      <h2>还没有选择方案</h2>
      <p class="prg__desc">
        <b>{{ subject }}</b> 需要针对某个具体方案工作——户型图、点位、设备、报价都挂在方案下面。
      </p>
      <p class="prg__desc prg__desc--sub">
        正常入口：<b>方案列表</b> → 找到方案 → 点「{{ entryName }}」。
      </p>
      <el-button type="primary" size="large" @click="goPlanList">
        <Icon icon="ep:list" class="mr-5px" /> 去方案列表选一个
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'

defineOptions({ name: 'SaasPlanRequiredGuide' })

defineProps<{
  /** 当前是哪个子页面，用于文案，如「方案设计器」「方案演示」 */
  subject: string
  /** 方案列表里对应的入口按钮名，如「设计器」「演示」「交付册」 */
  entryName: string
}>()

const router = useRouter()
const goPlanList = () => router.push({ path: '/plan/plan' })
</script>

<style lang="scss" scoped>
.prg {
  display: flex;
  align-items: center;
  justify-content: center;
  height: calc(100vh - 105px);
  background: var(--surface-subtle);
}

.prg__card {
  max-width: 520px;
  padding: 40px 44px 44px;
  text-align: center;
  background: var(--surface-card);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 14px;
  box-shadow: var(--el-box-shadow-light);
}

.prg__icon {
  color: var(--el-color-primary);
  opacity: 0.85;
}

.prg__card h2 {
  margin: 14px 0 10px;
  font-size: 20px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.prg__desc {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.75;
  color: var(--el-text-color-regular);

  b {
    color: var(--el-text-color-primary);
  }
}

.prg__desc--sub {
  margin-bottom: 22px;
  color: var(--el-text-color-secondary);
}
</style>
