<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="customer-store-page">
    <ContentWrap>
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="88px"
      >
        <el-form-item label="客户" prop="customerId">
          <el-select
            v-model="queryParams.customerId"
            placeholder="搜索客户姓名 / 手机号"
            filterable
            remote
            clearable
            :remote-method="searchCustomer"
            :loading="customerLoading"
            class="!w-260px"
            @change="handleCustomerChange"
          >
            <el-option
              v-for="c in customerOptions"
              :key="c.id"
              :label="c.name + (c.phone ? '（' + c.phone + '）' : '')"
              :value="c.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="产品" prop="keyword">
          <el-input
            v-model="queryParams.keyword"
            placeholder="名称 / 型号 / 条码"
            clearable
            class="!w-220px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            :disabled="!queryParams.customerId"
            @click="handleImport"
            v-hasPermi="['saas:product:customer-store:import']"
          >
            <Icon icon="ep:download" class="mr-5px" /> 从公司产品库导入
          </el-button>
          <el-button
            type="primary"
            plain
            :disabled="!queryParams.customerId"
            @click="openForm('create')"
            v-hasPermi="['saas:product:customer-store:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 添加产品
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-empty v-if="!queryParams.customerId" description="请先选择一个客户" />

      <template v-else>
        <el-alert
          v-if="fallback"
          type="info"
          :closable="false"
          show-icon
          class="mb-12px"
          title="该客户还没有专属产品清单，当前展示的是公司产品库"
          description="从公司产品库导入几个产品后，这个客户就只能看到清单内的产品"
        />

        <div class="toolbar-row">
          <div class="left-hint">
            共 <b>{{ total }}</b> 个产品
            <span class="sub-hint">生效价按「客户专属价 &gt; 客户等级价 &gt; 产品等级价 &gt; 最低零售价」取</span>
          </div>
        </div>

        <el-table v-loading="loading" :data="list" class="saas-table" row-key="productId">
          <el-table-column label="图片" width="72" align="center">
            <template #default="{ row }">
              <span class="cell-thumb" :class="{ 'is-empty': !row.imageUrl }">
                <img v-if="row.imageUrl" :src="row.imageUrl" alt="" />
                <Icon v-else icon="ep:picture" :size="16" />
              </span>
            </template>
          </el-table-column>
          <el-table-column label="产品" min-width="220">
            <template #default="{ row }">
              <div class="cell-main">
                {{ row.productName || '—' }}
                <el-tag v-if="row.recommended" size="small" type="warning" class="ml-6px">推荐</el-tag>
              </div>
              <div class="cell-sub">
                {{ row.productModel || '—' }} · {{ row.productUnit || '个' }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="市场价" width="104" align="right" class-name="tabular-nums">
            <template #default="{ row }">{{ money(row.marketPrice) }}</template>
          </el-table-column>
          <el-table-column label="最低零售" width="104" align="right" class-name="tabular-nums">
            <template #default="{ row }">{{ money(row.minRetailPrice) }}</template>
          </el-table-column>
          <el-table-column label="专属价" width="104" align="right" class-name="tabular-nums">
            <template #default="{ row }">
              <span v-if="row.price != null" class="price-special">{{ money(row.price) }}</span>
              <span v-else class="price-masked">按等级</span>
            </template>
          </el-table-column>
          <el-table-column label="生效价" width="170" align="right" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="price-effective">{{ money(row.effectivePrice) }}</div>
              <div class="cell-sub rule">{{ row.effectiveRuleName || '—' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="排序" width="72" align="center">
            <template #default="{ row }">
              <span class="num">{{ row.sort ?? 0 }}</span>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="140">
            <template #default="{ row }">
              <span class="cell-sub">{{ row.remark || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="!fallback" label="操作" width="130" align="center">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="openForm('update', row)"
                v-hasPermi="['saas:product:customer-store:update']"
              >
                编辑
              </el-button>
              <el-button
                link
                type="danger"
                @click="handleDelete(row)"
                v-hasPermi="['saas:product:customer-store:delete']"
              >
                移除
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
      </template>
    </ContentWrap>

    <!-- 新增 / 编辑单条（含产品选择，见 Form.vue） -->
    <Form ref="formRef" @success="getList" />

    <ImportDialog ref="importRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { getCustomerPage } from '@/api/saas/customer'
import {
  getCustomerProductPage,
  deleteCustomerProduct,
  type CustomerProductVO
} from '@/api/saas/product'
import Form from './Form.vue'
import ImportDialog from './ImportDialog.vue'

defineOptions({ name: 'SaasProductCustomerStore' })

useTitle('客户产品库')

const message = useMessage()

const loading = ref(false)
const list = ref<CustomerProductVO[]>([])
const total = ref(0)
/** true = 该客户还没有专属清单，列表来自公司产品库 */
const fallback = ref(false)
const queryFormRef = ref()
const importRef = ref()

const customerLoading = ref(false)
const customerOptions = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  customerId: undefined as string | undefined,
  keyword: undefined as string | undefined
})

const money = (v: any) => (v == null ? '—' : '¥' + Number(v).toFixed(2))

// ============ 客户 / 产品下拉 ============

const searchCustomer = async (keyword: string) => {
  customerLoading.value = true
  try {
    // 纯数字按手机号查：后端 name 走 LOWER(name) LIKE，输手机号永远查不到人
    const kw = (keyword || '').trim()
    const data = await getCustomerPage({
      pageNo: 1,
      pageSize: 20,
      ...(/^\d{6,}$/.test(kw) ? { phone: kw } : { name: kw || undefined })
    })
    customerOptions.value = data.list || []
  } finally {
    customerLoading.value = false
  }
}

// ============ 列表 ============

const getList = async () => {
  if (!queryParams.customerId) {
    list.value = []
    total.value = 0
    return
  }
  loading.value = true
  try {
    const data = await getCustomerProductPage(queryParams)
    list.value = data.list || []
    total.value = data.total || 0
    fallback.value = !!data.fallback
  } finally {
    loading.value = false
  }
}

const handleCustomerChange = () => {
  queryParams.pageNo = 1
  getList()
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.keyword = undefined
  handleQuery()
}

// ============ 新增 / 编辑 ============

const formRef = ref()

/** 新增 / 编辑弹窗在 Form.vue 里，这里只负责把当前客户带过去 */
const openForm = (type: string, row?: CustomerProductVO) => {
  formRef.value.open(type, row, queryParams.customerId)
}

const handleDelete = async (row: CustomerProductVO) => {
  await message.delConfirm(`确定把「${row.productName}」从该客户的产品清单里移除吗？`)
  await deleteCustomerProduct(row.id as string)
  message.success('已移除')
  await getList()
}

// ============ 导入 ============

const handleImport = () => {
  importRef.value.open(queryParams.customerId)
}

onMounted(async () => {
  await searchCustomer('')
  // 打开就默认选第一个客户：不然页面一片空白，用户以为坏了
  if (!queryParams.customerId && customerOptions.value.length > 0) {
    queryParams.customerId = customerOptions.value[0].id
    handleCustomerChange()
  }
})
</script>

<style lang="scss" scoped>
.customer-store-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.left-hint {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.sub-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary);
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.rule {
  color: var(--accent-text);
}

.price-special {
  font-weight: 600;
  color: var(--danger-text);
}

.price-effective {
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.price-masked {
  color: var(--text-secondary);
}

.num {
  font-variant-numeric: tabular-nums;
}

.form-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  &.inline {
    margin: 0 0 0 12px;
  }
}

.cell-thumb {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: 6px;
  background: var(--el-fill-color-lighter);
  overflow: hidden;
}
.cell-thumb img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}
.cell-thumb.is-empty {
  color: var(--el-text-color-placeholder);
}
</style>
