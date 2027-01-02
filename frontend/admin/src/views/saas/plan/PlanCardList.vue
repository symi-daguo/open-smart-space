<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div v-loading="loading" class="pcl">
    <TableEmptyState v-if="!loading && !list.length">
      <el-empty :description="emptyText">
        <el-button v-if="!hasAny" type="primary" @click="$emit('create')">新建方案</el-button>
      </el-empty>
    </TableEmptyState>

    <div v-else class="pcl__grid">
      <PlanDeliveryCard
        v-for="item in list"
        :key="item.planId"
        :item="item"
        :ai-enabled="aiEnabled"
        @open="$emit('design', item)"
        @design="$emit('design', item)"
        @view="$emit('view', item)"
        @share="$emit('share', item)"
        @action="(cmd, it) => $emit('action', cmd, it)"
      />
    </div>

    <el-pagination
      v-if="total > pageSize"
      v-model:current-page="pageNo"
      v-model:page-size="pageSize"
      class="pcl__page"
      :total="total"
      :page-sizes="[12, 24, 48]"
      layout="total, sizes, prev, pager, next"
      background
      @current-change="getList"
      @size-change="handleSizeChange"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getPlanDeliveryPage, type PlanDeliveryVO } from '@/api/saas/plan/delivery'
import PlanDeliveryCard from './PlanDeliveryCard.vue'

defineOptions({ name: 'PlanCardList' })

const props = defineProps<{
  /** 与表格视图共用同一份搜索条件（名称 / 编号 / 项目 / 状态） */
  params: Record<string, any>
  /** 方案 AI 生成对接位是否开启（B-1，默认关闭） */
  aiEnabled?: boolean
}>()

defineEmits<{
  design: [item: PlanDeliveryVO]
  view: [item: PlanDeliveryVO]
  share: [item: PlanDeliveryVO]
  action: [cmd: string, item: PlanDeliveryVO]
  create: []
}>()

const loading = ref(false)
const list = ref<PlanDeliveryVO[]>([])
const total = ref(0)
const pageNo = ref(1)
const pageSize = ref(12)
/** 过滤后没有结果 vs 系统里根本没有方案 —— 空态文案不同，引导也不同 */
const hasAny = ref(false)

const emptyText = computed(() =>
  hasAny.value ? '没有符合筛选条件的方案' : '还没有方案。先建一个，再去设计器传户型图布点'
)

const getList = async () => {
  loading.value = true
  try {
    const data = await getPlanDeliveryPage({
      pageNo: pageNo.value,
      pageSize: pageSize.value,
      name: props.params.name || undefined,
      planNo: props.params.planNo || undefined,
      projectName: props.params.projectName || undefined,
      status: props.params.status ?? undefined
    })
    list.value = data?.list || []
    total.value = data?.total || 0
    if (list.value.length) {
      hasAny.value = true
    }
  } finally {
    loading.value = false
  }
}

const handleSizeChange = () => {
  pageNo.value = 1
  getList()
}

/** 父级点「搜索」时调用：条件变了要回到第 1 页，否则会停在一个空页上 */
const reload = () => {
  pageNo.value = 1
  getList()
}

defineExpose({ reload })

onMounted(getList)
</script>

<style scoped>
.pcl {
  min-height: 180px;
}

/*
 * 卡片网格
 *
 * minmax(400px, 1fr) 而不是固定两列：卡片里要放缩略图 + 四个计数 + 三个按钮，
 * 窄于 400px 就会挤成两行文字，扫读体验反而比表格差。
 */
.pcl__grid {
  display: grid;
  /* 最小 460px：卡片里有一排四个按钮，400px 时按钮区只剩 232px，
     四个按钮要 470px，溢出会被卡片裁掉（实测「更多」右边被切平）。 */
  grid-template-columns: repeat(auto-fill, minmax(460px, 1fr));
  gap: 12px;
}

.pcl__page {
  justify-content: flex-end;
  margin-top: 14px;
}

@media (width <= 720px) {
  .pcl__grid {
    grid-template-columns: 1fr;
  }
}
</style>
