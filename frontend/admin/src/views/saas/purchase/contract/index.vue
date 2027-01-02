<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="contract-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="合同号">
          <el-input
            v-model="queryParams.contractNo"
            placeholder="HT..."
            clearable
            class="!w-170px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="供应商">
          <el-select v-model="queryParams.supplierId" placeholder="全部" filterable clearable class="!w-200px">
            <el-option v-for="s in supplierOptions" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in CONTRACT_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm()"
            v-hasPermi="['saas:purchase-contract:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新建合同
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="hint">
        共 <b>{{ total }}</b> 份合同
        <span class="sub">关联采购单累计金额不得超过合同金额，超出会被拦截</span>
      </div>

      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="合同" min-width="190">
          <template #default="{ row }">
            <div class="cell-main">{{ row.contractNo }}</div>
            <div class="cell-sub">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="供应商" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">{{ row.supplierName || '—' }}</template>
        </el-table-column>
        <el-table-column label="额度（已用 / 总额）" width="230">
          <template #default="{ row }">
            <el-progress
              :percentage="usedPercent(row)"
              :status="usedPercent(row) >= 100 ? 'exception' : undefined"
              :stroke-width="8"
            />
            <div class="cell-sub">
              ¥{{ money(row.usedAmount) }} / ¥{{ money(row.amount) }}（剩 ¥{{ money(row.remainAmount) }}）
            </div>
          </template>
        </el-table-column>
        <el-table-column label="有效期" width="200" align="center">
          <template #default="{ row }">
            <span v-if="row.validFrom || row.validTo">
              {{ row.validFrom || '—' }} ~ {{ row.validTo || '—' }}
            </span>
            <span v-else class="cell-sub">未填</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="CONTRACT_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ row.statusLabel || CONTRACT_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="280" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row.id)">详情</el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm(row.id)"
              v-hasPermi="['saas:purchase-contract:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="success"
              @click="handleEffect(row)"
              v-hasPermi="['saas:purchase-contract:effect']"
            >
              生效
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="primary"
              @click="handleFinish(row)"
              v-hasPermi="['saas:purchase-contract:effect']"
            >
              完结
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="warning"
              @click="openAmount(row)"
              v-hasPermi="['saas:purchase-contract:update']"
            >
              变更金额
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="primary"
              @click="openLink(row)"
              v-hasPermi="['saas:purchase-contract:update']"
            >
              关联采购单
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="danger"
              @click="handleTerminate(row)"
              v-hasPermi="['saas:purchase-contract:effect']"
            >
              终止
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- 变更金额 -->
    <el-dialog v-model="amountVisible" title="变更合同金额" width="480px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="当前金额">¥{{ money(amountRow.amount) }}</el-form-item>
        <el-form-item label="已占用">¥{{ money(amountRow.usedAmount) }}</el-form-item>
        <el-form-item label="新金额" required>
          <el-input-number v-model="newAmount" :min="0.01" :precision="2" :controls="false" class="w-full" />
        </el-form-item>
        <el-form-item label="变更原因">
          <el-input v-model="amountReason" placeholder="选填，会写进留痕" maxlength="255" />
        </el-form-item>
      </el-form>
      <div class="form-tip">新金额不得低于已占用金额，否则已关联的采购单会瞬间超额。</div>
      <template #footer>
        <el-button @click="amountVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitAmount">确认变更</el-button>
      </template>
    </el-dialog>

    <!-- 关联采购单 -->
    <el-dialog v-model="linkVisible" title="关联采购单" width="640px" append-to-body>
      <el-form label-width="90px">
        <el-form-item label="采购单号">
          <el-input v-model="orderKeyword" placeholder="输入采购单号后查询" clearable>
            <template #append>
              <el-button @click="searchOrders"><Icon icon="ep:search" /></el-button>
            </template>
          </el-input>
        </el-form-item>
      </el-form>
      <el-table :data="orderOptions" size="small" border empty-text="输入单号查询可关联的采购单">
        <el-table-column label="单号" prop="orderNo" width="170" />
        <el-table-column label="金额" width="120" align="right">
          <template #default="{ row }">¥{{ money(row.totalAmount) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            {{ ORDER_STATUS[row.status]?.label || '—' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="submitLink(row)">关联</el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <div class="form-tip mt-8px">已取消的采购单不能关联；累计金额超合同额度的会被拦截。</div>
    </el-dialog>

    <ContractForm ref="formRef" @success="getList" />
    <ContractDetail ref="detailRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  CONTRACT_STATUS,
  ORDER_STATUS,
  getContractPage,
  getSupplierSimpleList,
  getOrderPage,
  effectContract,
  finishContract,
  terminateContract,
  changeContractAmount,
  linkContractOrder
} from '@/api/saas/purchase'
import ContractForm from './ContractForm.vue'
import ContractDetail from './ContractDetail.vue'

defineOptions({ name: 'SaasPurchaseContract' })

useTitle('采购合同')

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const supplierOptions = ref<any[]>([])
const formRef = ref()
const detailRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  contractNo: undefined as string | undefined,
  supplierId: undefined as number | undefined,
  status: undefined as number | undefined
})

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))
const usedPercent = (row: any) => {
  const amount = Number(row.amount || 0)
  if (amount <= 0) return 0
  return Math.min(Math.round((Number(row.usedAmount || 0) / amount) * 100), 100)
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getContractPage({ ...queryParams })
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.contractNo = undefined
  queryParams.supplierId = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (id?: number) => formRef.value.open(id)
const openDetail = (id: number) => detailRef.value.open(id)

const handleEffect = async (row: any) => {
  await message.confirm(`合同「${row.contractNo}」生效后，金额与有效期就不能直接改了（只能走变更金额并留痕）。`)
  await effectContract(row.id)
  message.success('已生效')
  await getList()
}

const handleFinish = async (row: any) => {
  await message.confirm(`确认把合同「${row.contractNo}」标记为已完结？`)
  await finishContract(row.id)
  message.success('已完结')
  await getList()
}

const handleTerminate = async (row: any) => {
  const { value } = await message.prompt('终止原因（可留空）', '终止合同')
  await terminateContract(row.id, value || undefined)
  message.success('已终止')
  await getList()
}

// ============ 变更金额 ============

const amountVisible = ref(false)
const saving = ref(false)
const amountRow = ref<any>({})
const newAmount = ref<number>()
const amountReason = ref('')

const openAmount = (row: any) => {
  amountRow.value = row
  newAmount.value = Number(row.amount || 0)
  amountReason.value = ''
  amountVisible.value = true
}

const submitAmount = async () => {
  if (!newAmount.value || newAmount.value <= 0) {
    message.warning('请填写新金额')
    return
  }
  saving.value = true
  try {
    await changeContractAmount(amountRow.value.id, newAmount.value, amountReason.value || undefined)
    message.success('金额已变更，留痕已记录')
    amountVisible.value = false
    await getList()
  } finally {
    saving.value = false
  }
}

// ============ 关联采购单 ============

const linkVisible = ref(false)
const linkRow = ref<any>({})
const orderKeyword = ref('')
const orderOptions = ref<any[]>([])

const openLink = (row: any) => {
  linkRow.value = row
  orderKeyword.value = ''
  orderOptions.value = []
  linkVisible.value = true
}

const searchOrders = async () => {
  const data = await getOrderPage({
    pageNo: 1,
    pageSize: 10,
    orderNo: orderKeyword.value || undefined
  })
  orderOptions.value = data.list || []
}

const submitLink = async (order: any) => {
  await linkContractOrder(linkRow.value.id, order.id)
  message.success(`已关联采购单「${order.orderNo}」`)
  linkVisible.value = false
  await getList()
}

onMounted(async () => {
  await getList()
  supplierOptions.value = (await getSupplierSimpleList()) || []
})
</script>

<style lang="scss" scoped>.contract-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.hint {
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}
.sub {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary);
}
.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}
.cell-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
.form-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.6;
}
</style>
