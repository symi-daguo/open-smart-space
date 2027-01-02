<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-drawer v-model="visible" :title="'采购合同 · ' + (detail.contractNo || '')" size="760px" append-to-body>
    <div v-loading="loading" class="contract-detail">
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="状态">
          <el-tag :type="CONTRACT_STATUS[detail.status]?.type || 'info'" effect="light" round>
            {{ detail.statusLabel || CONTRACT_STATUS[detail.status]?.label || '未知' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="供应商">{{ detail.supplierName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="合同金额">¥{{ money(detail.amount) }}</el-descriptions-item>
        <el-descriptions-item label="已占用">¥{{ money(detail.usedAmount) }}</el-descriptions-item>
        <el-descriptions-item label="剩余可用">¥{{ money(detail.remainAmount) }}</el-descriptions-item>
        <el-descriptions-item label="签订日期">{{ detail.signDate || '—' }}</el-descriptions-item>
        <el-descriptions-item label="有效期" :span="2">
          {{ detail.validFrom || '—' }} ~ {{ detail.validTo || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="附件" :span="2">
          <a v-if="detail.attachmentUrl" :href="detail.attachmentUrl" target="_blank" class="link">
            {{ detail.attachmentUrl }}
          </a>
          <span v-else class="cell-sub">未上传</span>
        </el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ detail.remark || '—' }}</el-descriptions-item>
      </el-descriptions>

      <div class="section-title">关联采购单（{{ (detail.orders || []).length }} 张）</div>
      <el-table :data="detail.orders || []" size="small" border empty-text="还没有关联采购单">
        <el-table-column label="单号" width="170" prop="orderNo" />
        <el-table-column label="金额" width="130" align="right">
          <template #default="{ row }">¥{{ money(row.totalAmount) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">{{ ORDER_STATUS[row.status]?.label || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button
              v-if="detail.status === 1 || detail.status === 2"
              link
              type="danger"
              @click="handleUnlink(row)"
              v-hasPermi="['saas:purchase-contract:update']"
            >
              解绑
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <div class="section-title">生效 / 金额变更留痕</div>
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
            <span v-if="log.amountAfter != null" class="amount-change">
              ¥{{ money(log.amountBefore) }} → ¥{{ money(log.amountAfter) }}
            </span>
          </div>
          <div v-if="log.opinion" class="log-opinion">{{ log.opinion }}</div>
        </el-timeline-item>
      </el-timeline>
      <el-empty v-else description="还没有留痕记录" :image-size="60" />
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { CONTRACT_STATUS, ORDER_STATUS, getContract, unlinkContractOrder } from '@/api/saas/purchase'

defineOptions({ name: 'SaasPurchaseContractDetail' })

const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const detail = ref<any>({})

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const load = async (id: number) => {
  loading.value = true
  try {
    detail.value = (await getContract(id)) || {}
  } finally {
    loading.value = false
  }
}

const open = async (id: number) => {
  visible.value = true
  await load(id)
}
defineExpose({ open })

const handleUnlink = async (order: any) => {
  await message.delConfirm(`把采购单「${order.orderNo}」从本合同解绑？解绑后重算已占用金额。`)
  await unlinkContractOrder(detail.value.id, order.id)
  message.success('已解绑')
  await load(detail.value.id)
  emit('success')
}
</script>

<style lang="scss" scoped>
.contract-detail {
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

.amount-change {
  font-size: 12px;
  color: var(--accent-text);
  font-variant-numeric: tabular-nums;
}

.log-opinion {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.link {
  color: var(--accent-text);
  word-break: break-all;
}
</style>
