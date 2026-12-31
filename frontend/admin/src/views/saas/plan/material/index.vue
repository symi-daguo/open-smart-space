<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="material-page">
    <el-tabs v-model="activeTab" class="material-tabs">
      <el-tab-pane label="材料库" name="library">
        <MaterialLibrary />
      </el-tab-pane>
      <el-tab-pane label="方案配材" name="plan">
        <PlanMaterialPanel :plan-id="planId" @change="onPlanPicked" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import MaterialLibrary from './MaterialLibrary.vue'
import PlanMaterialPanel from './PlanMaterialPanel.vue'

defineOptions({ name: 'SaasPlanMaterial' })

const route = useRoute()
const activeTab = ref<'library' | 'plan'>('library')
const planId = ref<string | undefined>(undefined)

const onPlanPicked = (payload: { planId?: string }) => {
  planId.value = payload?.planId
}

/**
 * 从方案列表点「材料」进来时带 ?planId=xxx，直接切到「方案配材」——
 * 用户点的是「给这个方案配材料」，不是来管理材料库的。
 * 注意子组件的 onMounted 早于父组件，所以这里赋值会触发子组件的 watch，不用额外调接口。
 */
onMounted(() => {
  const queryPlanId = route.query.planId
  if (queryPlanId) {
    planId.value = String(queryPlanId)
    activeTab.value = 'plan'
  }
})
</script>

<style lang="scss" scoped>
.material-page {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
</style>
