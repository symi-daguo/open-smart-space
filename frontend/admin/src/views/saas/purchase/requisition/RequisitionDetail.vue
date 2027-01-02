<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-drawer v-model="visible" :title="'要货单 · ' + (detail.reqNo || '')" size="720px" append-to-body>
    <div v-loading="loading" class="req-detail">
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="状态">
          <el-tag :type="REQUISITION_STATUS[detail.status]?.type || 'info'" effect="light" round>
            {{ detail.statusLabel || REQUISITION_STATUS[detail.status]?.label || '未知' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="项目">{{ detail.projectName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="供应商">{{ detail.supplierName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="需求日期">{{ detail.requireDate || '—' }}</el-descriptions-item>
        <el-descriptions-item label="申请人">{{ detail.applicantName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审批人">{{ detail.approverName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审批时间">
          {{ detail.approveTime ? formatDate(detail.approveTime, 'YYYY-MM-DD HH:mm') : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="转采购单">
          {{ detail.convertedOrderNo || '尚未转单' }}
        </el-descriptions-item>
        <el-descriptions-item label="期望金额">¥{{ money(detail.totalAmount) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">
          {{ formatDate(detail.createTime, 'YYYY-MM-DD HH:mm') }}
        </el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ detail.remark || '—' }}</el-descriptions-item>
      </el-descriptions>

      <div class="section-title">要货明细</div>
      <el-table :data="detail.items || []" size="small" border>
        <el-table-column label="产品" min-width="180">
          <template #default="{ row }">
            <div>{{ row.productName || '—' }}</div>
            <div class="cell-sub">{{ row.productModel || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="数量" width="90" align="center" prop="quantity" />
        <el-table-column label="期望单价" width="110" align="right">
          <template #default="{ row }">¥{{ money(row.expectPrice) }}</template>
        </el-table-column>
        <el-table-column label="金额" width="110" align="right">
          <template #default="{ row }">¥{{ money(row.amount) }}</template>
        </el-table-column>
        <el-table-column label="备注" min-width="120" prop="remark" show-overflow-tooltip />

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <div class="section-title">审批留痕</div>
      <el-timeline v-if="(detail.logs || []).length">
        <el-timeline-item
          v-for="log in detail.logs"
          :key="log.id"
          :timestamp="formatDate(log.createTime, 'YYYY-MM-DD HH:mm')"
          placement="top"
        >
          <div class="log-line">
            <b>{{ log.actionLabel }}</b>
            <span class="cell-sub">{{ log.operatorName || '系统' }}</span>
          </div>
          <div v-if="log.opinion" class="log-opinion">{{ log.opinion }}</div>
        </el-timeline-item>
      </el-timeline>
      <el-empty v-else description="还没有审批记录" :image-size="60" />
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { REQUISITION_STATUS, getRequisition } from '@/api/saas/purchase'

defineOptions({ name: 'SaasPurchaseRequisitionDetail' })

const visible = ref(false)
const loading = ref(false)
const detail = ref<any>({})

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const open = async (id: number) => {
  visible.value = true
  loading.value = true
  try {
    detail.value = (await getRequisition(id)) || {}
  } finally {
    loading.value = false
  }
}
defineExpose({ open })
</script>

<style lang="scss" scoped>
.req-detail {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.section-title {
  margin-top: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-left: 8px;
}

.log-line {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 13px;
}

.log-opinion {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
