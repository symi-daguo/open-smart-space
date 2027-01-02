<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-drawer
    :model-value="visible"
    :title="`客户全景 · ${overview?.name || ''}`"
    size="760px"
    destroy-on-close
    @update:model-value="emit('update:visible', $event)"
  >
    <div v-loading="loading" class="overview-body">
      <template v-if="overview">
        <!-- 基础信息：一屏看清这个客户是谁 -->
        <div class="head-card">
          <div class="head-name">
            <span class="name">{{ overview.name }}</span>
            <el-tag :type="CUSTOMER_STATUS[overview.status ?? 0]?.type || 'info'" effect="light" round>
              {{ CUSTOMER_STATUS[overview.status ?? 0]?.label || '未知' }}
            </el-tag>
            <el-tag v-if="overview.stage" type="success" effect="plain" round>{{ overview.stage }}</el-tag>
          </div>
          <div class="head-sub">
            <span>{{ overview.customerNo || '-' }}</span>
            <span v-if="overview.phone"> · {{ overview.phone }}</span>
            <span v-if="overview.projectName"> · {{ overview.projectName }}</span>
          </div>
          <div v-if="overview.address" class="head-sub">{{ overview.address }}</div>
        </div>

        <!-- 汇总指标：5 个板块一步到位的数字 -->
        <div class="metric-grid">
          <div class="metric">
            <div class="metric-label">方案</div>
            <div class="metric-value">{{ overview.planCount }}</div>
            <div class="metric-sub">份</div>
          </div>
          <div class="metric">
            <div class="metric-label">合同</div>
            <div class="metric-value">
              {{ overview.signedContractCount }}<span class="metric-total"> / {{ overview.contractCount }}</span>
            </div>
            <div class="metric-sub">已签 / 全部</div>
          </div>
          <div class="metric">
            <div class="metric-label">已签合同额</div>
            <div class="metric-value sm">{{ formatMoney(overview.signedContractAmount) }}</div>
            <div class="metric-sub">元</div>
          </div>
          <div class="metric">
            <div class="metric-label">项目</div>
            <div class="metric-value">
              {{ overview.ongoingProjectCount }}<span class="metric-total"> / {{ overview.projectCount }}</span>
            </div>
            <div class="metric-sub">在建 / 全部</div>
          </div>
          <div class="metric" :class="{ 'has-warn': overview.openAftersaleCount > 0 }">
            <div class="metric-label">售后</div>
            <div class="metric-value">
              {{ overview.openAftersaleCount }}<span class="metric-total"> / {{ overview.aftersaleCount }}</span>
            </div>
            <div class="metric-sub">未完结 / 全部</div>
          </div>
          <div class="metric">
            <div class="metric-label">设备</div>
            <div class="metric-value">
              {{ overview.onlineDeviceCount }}<span class="metric-total"> / {{ overview.deviceCount }}</span>
            </div>
            <div class="metric-sub">在线 / 全部</div>
          </div>
        </div>

        <!-- 关联记录：一个分段切换器 + 一份列表，避免五份重复模板 -->
        <div class="tab-row">
          <el-radio-group v-model="activeTab" size="small">
            <el-radio-button v-for="tab in tabs" :key="tab.name" :value="tab.name">
              {{ tab.label }} {{ tab.count }}
            </el-radio-button>
          </el-radio-group>
          <span class="tab-hint">{{ currentTab.hint }}</span>
        </div>

        <el-empty v-if="currentItems.length === 0" :description="currentTab.empty" :image-size="56" />
        <div v-else class="item-list">
          <div v-for="item in currentItems" :key="`${item.no || item.id}-${item.time || ''}`" class="item-row">
            <div class="item-main">
              <div class="item-title">{{ item.title || item.no || '-' }}</div>
              <div class="item-sub">
                <span v-if="item.no">{{ item.no }}</span>
                <span v-if="currentTab.showExtra && item.extra"> · {{ item.extra }}</span>
                <span v-if="item.time"> · {{ formatDate(item.time, 'YYYY-MM-DD HH:mm') }}</span>
              </div>
            </div>
            <div class="item-right">
              <span v-if="currentTab.showAmount && item.amount != null" class="item-amount">
                {{ formatMoney(item.amount) }}
              </span>
              <el-tag v-if="item.statusLabel" type="info" effect="plain" size="small">
                {{ item.statusLabel }}
              </el-tag>
            </div>
          </div>
        </div>
        <p class="foot-note">
          每类只展示最近 8 条（设备最多 20 台），完整列表请到对应板块查看；手机号已脱敏。
        </p>
      </template>
      <el-empty v-else-if="!loading" description="未获取到客户全景" />
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  CUSTOMER_STATUS,
  getCustomerOverview,
  type CustomerOverviewItem,
  type CustomerOverviewVO
} from '@/api/saas/customer'
import { formatMoney } from '@/utils/format'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'CustomerOverviewDrawer' })

const props = defineProps<{
  /** 客户编号；为空表示不打开 */
  customerId?: number
  visible: boolean
}>()

const emit = defineEmits<{ (e: 'update:visible', value: boolean): void }>()

interface TabDef {
  name: 'plans' | 'contracts' | 'projects' | 'aftersales' | 'devices'
  label: string
  count: number
  empty: string
  hint: string
  showAmount?: boolean
  showExtra?: boolean
  items: CustomerOverviewItem[]
}

const loading = ref(false)
const overview = ref<CustomerOverviewVO>()
const activeTab = ref<TabDef['name']>('plans')

const tabs = computed<TabDef[]>(() => {
  const o = overview.value
  if (!o) return []
  return [
    {
      name: 'plans',
      label: '方案',
      count: o.planCount ?? 0,
      empty: '还没有方案',
      hint: '金额为方案折后价（未折时取总价）',
      showAmount: true,
      showExtra: true,
      items: o.plans || []
    },
    {
      name: 'contracts',
      label: '合同',
      count: o.contractCount ?? 0,
      empty: '还没有合同',
      hint: '已签合同显示签署时间，未签显示创建时间',
      showAmount: true,
      items: o.contracts || []
    },
    {
      name: 'projects',
      label: '项目',
      count: o.projectCount ?? 0,
      empty: '还没有项目',
      hint: '在建 = 待开工 + 施工中',
      showExtra: true,
      items: o.projects || []
    },
    {
      name: 'aftersales',
      label: '售后',
      count: o.aftersaleCount ?? 0,
      empty: '还没有售后工单',
      hint: '未完结 = 待派单 / 待接收 / 服务中',
      showExtra: true,
      items: o.aftersales || []
    },
    {
      name: 'devices',
      label: '设备',
      count: o.deviceCount ?? 0,
      empty: '项目下还没有设备',
      hint: '设备通过项目关联到客户',
      showExtra: true,
      items: o.devices || []
    }
  ]
})

const currentTab = computed<TabDef>(
  () => tabs.value.find((t) => t.name === activeTab.value) || tabs.value[0] || {
    name: 'plans',
    label: '',
    count: 0,
    empty: '',
    hint: '',
    items: []
  }
)
const currentItems = computed(() => currentTab.value.items || [])

watch(
  () => [props.visible, props.customerId] as const,
  async ([visible, id]) => {
    if (!visible || !id) return
    activeTab.value = 'plans'
    overview.value = undefined
    loading.value = true
    try {
      overview.value = await getCustomerOverview(id)
    } catch (e) {
      ElMessage.error(`读取客户全景失败：${(e as Error).message || '请稍后重试'}`)
    } finally {
      loading.value = false
    }
  },
  { immediate: true }
)
</script>

<style lang="scss" scoped>
.overview-body {
  min-height: 320px;
}

.head-card {
  background: linear-gradient(135deg, var(--color-palette-f5f8ff) 0%, var(--color-palette-f7fbfa) 100%);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  padding: 14px 16px;
  margin-bottom: 12px;
}

.head-name {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.head-name .name {
  font-size: 16px;
  font-weight: 600;
}

.head-sub {
  margin-top: 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.6;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 14px;
}

.metric {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  padding: 10px 12px;
  background: var(--el-bg-color);
}

.metric-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.metric-value {
  margin-top: 4px;
  font-size: 20px;
  font-weight: 600;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.metric-value.sm {
  font-size: 16px;
}

.metric-total {
  font-size: 13px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.metric-sub {
  margin-top: 2px;
  font-size: 11px;
  color: var(--el-text-color-placeholder);
}

.metric.has-warn .metric-value {
  color: var(--el-color-warning);
}

.tab-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 6px;
}

.tab-hint {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}

.item-list {
  display: flex;
  flex-direction: column;
}

.item-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 2px;
  border-bottom: 1px solid var(--el-border-color-extra-light);
}

.item-row:last-child {
  border-bottom: none;
}

.item-main {
  min-width: 0;
  flex: 1;
}

.item-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-sub {
  margin-top: 3px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.item-amount {
  font-size: 13px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
}

.foot-note {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
</style>