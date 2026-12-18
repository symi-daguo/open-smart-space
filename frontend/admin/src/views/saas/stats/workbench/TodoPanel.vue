<template>
  <div class="todo-panel">
    <div class="todo-head">
      <div class="todo-head__title">待办</div>
      <div class="todo-head__hint">跟时间无关，挂着就该被处理</div>
    </div>

    <div v-loading="loading" class="todo-list">
      <div
        v-for="item in items"
        :key="item.key"
        class="todo-item"
        :class="{ 'is-empty': item.value === 0, 'is-unknown': item.value === null }"
        @click="go(item)"
      >
        <el-icon :size="15" class="todo-item__icon"><component :is="item.icon" /></el-icon>
        <span class="todo-item__name">{{ item.label }}</span>
        <span class="todo-item__hint">{{ item.hint }}</span>
        <span class="todo-item__value">{{ text(item.value) }}</span>
        <el-icon class="todo-item__arrow"><ArrowRight /></el-icon>
      </div>
    </div>

    <div class="todo-note">
      点一行直接跳到对应页面处理。数字是「此刻还挂着」的，不是本月的累计
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowRight,
  Box,
  Document,
  OfficeBuilding,
  Tickets,
  User
} from '@element-plus/icons-vue'
import type { WorkbenchPipeline } from '@/api/saas/stats'

defineOptions({ name: 'WorkbenchTodoPanel' })

const props = defineProps<{
  pipeline: WorkbenchPipeline | null
  loading?: boolean
}>()

const router = useRouter()

/**
 * 五条待办 + 各自的目标路由
 *
 * 路由写在前端而不是后端返回：后端一旦返回 '/aftersale/list'，
 * 前端改一次路径就全变成死链，而且后端还得知道前端的路由表。
 */
const items = computed(() => {
  const p = props.pipeline
  return [
    {
      key: 'tickets',
      label: '待处理工单',
      hint: '待派单 / 待接收 / 服务中',
      value: p ? Number(p.pendingTickets ?? 0) : null,
      icon: Tickets,
      path: '/aftersale/list'
    },
    {
      key: 'stockOut',
      label: '待出库单据',
      hint: '销售单 + 项目出货单',
      value: p ? Number(p.pendingStockOut ?? 0) : null,
      icon: Box,
      path: '/stock/sale'
    },
    {
      key: 'purchase',
      label: '待采购到货',
      hint: '已审核、尚未入库',
      value: p ? Number(p.pendingPurchaseArrival ?? 0) : null,
      icon: Document,
      path: '/purchase/order'
    },
    {
      key: 'unsigned',
      label: '未签约项目',
      hint: '已建项目但还没挂合同',
      value: p ? Number(p.unsignedProjects ?? 0) : null,
      icon: OfficeBuilding,
      path: '/project/list'
    },
    {
      key: 'follow',
      label: '待跟进客户',
      hint: '意向客户，还没签约',
      value: p ? Number(p.followCustomers ?? 0) : null,
      icon: User,
      path: '/customer/customer'
    }
  ]
})

/** null 显示「—」，0 显示 0：两者含义完全不同 */
const text = (value: number | null) => (value === null ? '—' : String(value))

const go = (item: { path: string }) => {
  router.push({ path: item.path })
}
</script>

<style lang="scss" scoped>
.todo-panel {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.todo-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 12px;

  &__title {
    font-size: 14px;
    font-weight: 600;
    color: var(--el-text-color-primary, #303133);
  }

  &__hint {
    font-size: 12px;
    color: var(--el-text-color-placeholder, #a8abb2);
  }
}

.todo-list {
  flex: 1;
  min-height: 120px;
}

.todo-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 12px;
  margin-bottom: 8px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-lighter, #ebeef5);
  border-radius: 8px;
  transition: all 0.12s ease;

  &:hover {
    background: var(--state-info-bg);
    border-color: #c7d2fe;
  }

  &__icon {
    color: var(--accent-text);
  }

  &__name {
    font-size: 13px;
    color: var(--el-text-color-primary, #303133);
  }

  &__hint {
    flex: 1;
    overflow: hidden;
    font-size: 11px;
    color: var(--el-text-color-placeholder, #a8abb2);
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  &__value {
    font-size: 18px;
    font-weight: 700;
    color: #e6a23c;
    font-variant-numeric: tabular-nums;
  }

  &__arrow {
    color: #c0c4cc;
  }

  /* 0 是「没事可做」，用灰色；0 还标成橙色会让人以为有 0 件事在等他 */
  &.is-empty &__value {
    color: var(--el-text-color-placeholder, #a8abb2);
  }

  &.is-unknown &__value {
    color: var(--el-text-color-placeholder, #a8abb2);
  }
}

.todo-note {
  padding-top: 8px;
  font-size: 11px;
  color: var(--el-text-color-placeholder, #a8abb2);
}
</style>
