<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="batch-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="产品">
          <el-select v-model="queryParams.productId" placeholder="全部产品" filterable clearable class="!w-240px">
            <el-option v-for="p in productOptions" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="批次号">
          <el-input
            v-model="queryParams.batchNo"
            placeholder="批次号"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="零库存">
          <el-switch v-model="queryParams.includeZero" @change="handleQuery" />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openRegister" v-hasPermi="['saas:purchase-batch:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 登记批次
          </el-button>
          <el-button plain @click="openFefo" v-hasPermi="['saas:purchase-batch:outbound']">
            <Icon icon="ep:sort" class="mr-5px" /> 按批次出库
          </el-button>
          <el-button plain @click="handleCheck" v-hasPermi="['saas:purchase-batch:check']">
            <Icon icon="ep:circle-check" class="mr-5px" /> 一致性校验
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="hint">
        共 <b>{{ total }}</b> 个批次
        <span class="sub">按有效期升序排列，快过期的排前面（FEFO 先到期先出）</span>
      </div>

      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column label="批次号" width="160">
          <template #default="{ row }">
            <span class="mono">{{ row.batchNo }}</span>
          </template>
        </el-table-column>
        <el-table-column label="产品" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.productName || '—' }}</div>
            <div class="cell-sub">{{ row.productModel || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="生产日期" width="115" align="center">
          <template #default="{ row }">{{ row.produceDate || '—' }}</template>
        </el-table-column>
        <el-table-column label="有效期" width="170" align="center">
          <template #default="{ row }">
            <template v-if="row.expireDate">
              <span>{{ row.expireDate }}</span>
              <el-tag :type="expireTag(row)" effect="light" size="small" class="ml-5px">
                {{ expireText(row) }}
              </el-tag>
            </template>
            <span v-else class="cell-sub">不限期</span>
          </template>
        </el-table-column>
        <el-table-column label="数量" width="90" align="right">
          <template #default="{ row }">
            <span class="mono">{{ row.quantity || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="成本价" width="110" align="right">
          <template #default="{ row }">¥{{ money(row.costPrice) }}</template>
        </el-table-column>
        <el-table-column label="批次金额" width="120" align="right">
          <template #default="{ row }">¥{{ money(row.amount) }}</template>
        </el-table-column>
        <el-table-column label="供应商" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.supplierName || '—' }}</template>
        </el-table-column>
        <el-table-column label="来源单号" width="150">
          <template #default="{ row }">{{ row.sourceNo || '—' }}</template>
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

    <!-- 登记批次 -->
    <el-dialog v-model="registerVisible" title="登记批次" width="720px" append-to-body>
      <el-form :model="regForm" label-width="96px">
        <el-form-item label="产品" required>
          <el-select v-model="regForm.productId" placeholder="选择产品" filterable class="w-full">
            <el-option v-for="p in productOptions" :key="p.id" :label="p.name" :value="p.id">
              <span>{{ p.name }}</span>
              <span v-if="p.enableBatch" class="opt-tag">已开批次</span>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="批次号" required>
          <el-input v-model="regForm.batchNo" placeholder="例如 yyyyMMddA" maxlength="64" />
        </el-form-item>
        <el-form-item label="生产日期">
          <el-date-picker v-model="regForm.produceDate" type="date" value-format="YYYY-MM-DD" class="w-full" />
        </el-form-item>
        <el-form-item label="有效期">
          <el-date-picker v-model="regForm.expireDate" type="date" value-format="YYYY-MM-DD" class="w-full" />
        </el-form-item>
        <el-form-item label="入库数量">
          <el-input-number v-model="regForm.stockInQty" :min="0" :controls="false" class="w-full" />
          <div class="form-tip">填大于 0 的值会同时真实入库；留空只建批次台账</div>
        </el-form-item>
        <el-form-item label="入库仓库">
          <el-select v-model="regForm.warehouseId" placeholder="入库数量 > 0 时必填" clearable class="w-full">
            <el-option v-for="w in warehouseOptions" :key="w.id" :label="w.name" :value="w.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="成本价">
          <el-input-number
            v-model="regForm.costPrice"
            :min="0"
            :precision="2"
            :controls="false"
            placeholder="留空按产品成本价"
            class="w-full"
          />
        </el-form-item>
        <el-form-item label="来源单号">
          <el-input v-model="regForm.sourceNo" placeholder="选填，例如采购单号" maxlength="64" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="registerVisible = false">取消</el-button>
        <el-button type="primary" :loading="registering" @click="submitRegister">登记</el-button>
      </template>
    </el-dialog>

    <BatchOutboundDialog ref="outboundRef" @success="getList" />

    <!-- 一致性校验 -->
    <el-dialog v-model="checkVisible" title="批次与库存一致性校验" :width="'min(860px, calc(100vw - 24px))'" append-to-body>
      <el-alert
        :type="checkResult.consistent ? 'success' : 'error'"
        :closable="false"
        show-icon
        :title="
          checkResult.consistent
            ? `全部一致（共 ${checkResult.productCount || 0} 个产品）`
            : `发现 ${checkResult.diffCount || 0} 个产品账实不符，共比对 ${checkResult.productCount || 0} 个产品`
        "
        class="mb-10px"
      />
      <el-table :data="checkResult.rows || []" size="small" border>
        <el-table-column label="产品" min-width="180">
          <template #default="{ row }">
            <div>{{ row.productName || '—' }}</div>
            <div class="cell-sub">{{ row.productModel || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="批次合计" width="110" align="right" prop="batchQty" />
        <el-table-column label="库存合计" width="110" align="right" prop="balanceQty" />
        <el-table-column label="差值" width="100" align="right" prop="diffQty" />
        <el-table-column label="说明" min-width="280" prop="reason" show-overflow-tooltip />

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <div class="form-tip mt-8px">
        差异不会自动修：账实问题要看单据，自动改只会把错的地方盖住。
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { getProductSimpleList } from '@/api/saas/product'
import { getWarehouseSimpleList } from '@/api/saas/stock'
import { getBatchPage, registerBatch, checkBatchConsistency } from '@/api/saas/purchase'
import BatchOutboundDialog from './BatchOutboundDialog.vue'

defineOptions({ name: 'SaasPurchaseBatch' })

useTitle('批次管理')

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const productOptions = ref<any[]>([])
const warehouseOptions = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  productId: undefined as number | undefined,
  batchNo: undefined as string | undefined,
  includeZero: false
})

const money = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const expireTag = (row: any) => {
  if (row.expired) return 'danger'
  if (row.daysToExpire != null && row.daysToExpire <= 30) return 'warning'
  return 'success'
}

const expireText = (row: any) => {
  if (row.expired) return '已过期'
  if (row.daysToExpire == null) return '—'
  return `${row.daysToExpire} 天`
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getBatchPage({ ...queryParams })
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
  queryParams.productId = undefined
  queryParams.batchNo = undefined
  queryParams.includeZero = false
  handleQuery()
}

// ============ 登记批次 ============

const registerVisible = ref(false)
const registering = ref(false)
const regForm = ref<any>({})

const openRegister = () => {
  regForm.value = {
    productId: undefined,
    batchNo: '',
    produceDate: undefined,
    expireDate: undefined,
    stockInQty: undefined,
    warehouseId: undefined,
    costPrice: undefined,
    sourceNo: ''
  }
  registerVisible.value = true
}

const submitRegister = async () => {
  if (!regForm.value.productId) {
    message.warning('请选择产品')
    return
  }
  if (!regForm.value.batchNo) {
    message.warning('批次号不能为空')
    return
  }
  if (regForm.value.stockInQty && regForm.value.stockInQty > 0 && !regForm.value.warehouseId) {
    message.warning('入库数量大于 0 时必须选仓库')
    return
  }
  registering.value = true
  try {
    await registerBatch(regForm.value)
    message.success('批次登记成功')
    registerVisible.value = false
    await getList()
  } finally {
    registering.value = false
  }
}

const outboundRef = ref()

const openFefo = () => {
  outboundRef.value.open(warehouseOptions.value, productOptions.value)
}

// ============ 一致性校验 ============

const checkVisible = ref(false)
const checkResult = ref<any>({})

const handleCheck = async () => {
  checkResult.value = (await checkBatchConsistency()) || {}
  checkVisible.value = true
}

onMounted(async () => {
  await getList()
  // 只有启用批次管理的产品才能登记批次号，避免为普通产品建出孤立批次库存
  productOptions.value = ((await getProductSimpleList({ limit: 200 })) || []).filter(
    (p: any) => p.enableBatch === true
  )
  warehouseOptions.value = (await getWarehouseSimpleList()) || []
})
</script>

<style lang="scss" scoped>
.batch-page {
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

.mono {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.form-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.5;
}

.opt-tag {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--success-text);
}
</style>
