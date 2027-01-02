<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="prep-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="备货单号">
          <el-input
            v-model="queryParams.prepNo"
            placeholder="BH..."
            clearable
            class="!w-170px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="仓库">
          <el-select v-model="queryParams.warehouseId" placeholder="全部仓库" clearable class="!w-170px">
            <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in PREP_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm()"
            v-hasPermi="['saas:purchase-prep:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新建备货单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="hint">
        共 <b>{{ total }}</b> 张备货单
        <span class="sub">「已入库」会按明细逐行写库存与流水，入库后不可作废</span>
      </div>

      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="备货单" min-width="190">
          <template #default="{ row }">
            <div class="cell-main">{{ row.prepNo }}</div>
            <div class="cell-sub">{{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="仓库" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.warehouseName || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="PREP_STATUS[row.status]?.type || 'info'" effect="light" round>
              {{ row.statusLabel || PREP_STATUS[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="申请人" width="110">
          <template #default="{ row }">{{ row.applicantName || '—' }}</template>
        </el-table-column>
        <el-table-column label="入库时间" width="150">
          <template #default="{ row }">
            {{ row.instockTime ? formatDate(row.instockTime, 'YYYY-MM-DD HH:mm') : '—' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">明细</el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              @click="openForm(row.id)"
              v-hasPermi="['saas:purchase-prep:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="warning"
              @click="handleStart(row)"
              v-hasPermi="['saas:purchase-prep:update']"
            >
              开始备货
            </el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="success"
              @click="handleInstock(row)"
              v-hasPermi="['saas:purchase-prep:instock']"
            >
              入库
            </el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              link
              type="danger"
              @click="handleCancel(row)"
              v-hasPermi="['saas:purchase-prep:cancel']"
            >
              作废
            </el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:purchase-prep:delete']"
            >
              删除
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

    <el-drawer v-model="detailVisible" :title="'备货明细 · ' + (detail.prepNo || '')" size="640px">
      <el-table :data="detail.items || []" size="small" border>
        <el-table-column label="产品" min-width="180">
          <template #default="{ row }">
            <div>{{ row.productName || '—' }}</div>
            <div class="cell-sub">{{ row.productModel || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="批次号" width="130">
          <template #default="{ row }">{{ row.batchNo || '不分批次' }}</template>
        </el-table-column>
        <el-table-column label="计划" width="80" align="center" prop="prepQty" />
        <el-table-column label="已入库" width="90" align="center" prop="receivedQty" />
        <el-table-column label="成本价" width="100" align="right">
          <template #default="{ row }">
            {{ row.costPrice == null ? '按产品' : '¥' + money(row.costPrice) }}
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </el-drawer>

    <PrepForm ref="formRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { getWarehouseSimpleList } from '@/api/saas/stock'
import {
  PREP_STATUS,
  getPrepPage,
  getPrep,
  deletePrep,
  startPrep,
  instockPrep,
  cancelPrep
} from '@/api/saas/purchase'
import PrepForm from './PrepForm.vue'

defineOptions({ name: 'SaasPurchasePrep' })

useTitle('备货单')

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const warehouseList = ref<any[]>([])
const formRef = ref()
const detailVisible = ref(false)
const detail = ref<any>({})

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  prepNo: undefined as string | undefined,
  warehouseId: undefined as number | undefined,
  status: undefined as number | undefined
})

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const getList = async () => {
  loading.value = true
  try {
    const data = await getPrepPage({ ...queryParams })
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
  queryParams.prepNo = undefined
  queryParams.warehouseId = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (id?: number) => formRef.value.open(id)

const openDetail = async (row: any) => {
  detail.value = (await getPrep(row.id)) || {}
  detailVisible.value = true
}

const handleStart = async (row: any) => {
  await message.confirm(`把备货单「${row.prepNo}」置为备货中？置为备货中后不能再改明细。`)
  await startPrep(row.id)
  message.success('已开始备货')
  await getList()
}

/**
 * 入库是本模块唯一会真实增加库存的动作，确认框把「仓库 + 行数」念一遍：
 * 点错一次就是一次真实的库存变动，且入库后不可回退。
 */
const handleInstock = async (row: any) => {
  await message.confirm(
    `确认备货单「${row.prepNo}」入库到「${row.warehouseName || '所选仓库'}」？\n` +
      `会按明细逐行写入库存并生成流水，入库后单据不可作废。`,
    '备货入库'
  )
  await instockPrep(row.id)
  message.success('入库完成，库存已更新')
  await getList()
}

const handleCancel = async (row: any) => {
  const { value } = await message.prompt('作废原因（可留空）', '作废备货单')
  await cancelPrep(row.id, value || undefined)
  message.success('已作废')
  await getList()
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确定删除备货单「${row.prepNo}」吗？`)
  await deletePrep(row.id)
  message.success('删除成功')
  await getList()
}

onMounted(async () => {
  await getList()
  warehouseList.value = (await getWarehouseSimpleList()) || []
})
</script>

<style lang="scss" scoped>
.prep-page {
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
</style>
