<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="product-page">
    <ContentWrap>
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="76px"
      >
        <el-form-item label="关键词" prop="keyword">
          <el-input
            v-model="queryParams.keyword"
            placeholder="名称 / 型号 / 条码 / 拼音首字母"
            clearable
            class="!w-240px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="产品名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="名称关键字"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="型号" prop="model">
          <el-input
            v-model="queryParams.model"
            placeholder="型号"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="条码" prop="barcode">
          <el-input
            v-model="queryParams.barcode"
            placeholder="条码 / 货号"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="类别" prop="categoryId">
          <el-select v-model="queryParams.categoryId" placeholder="全部" clearable class="!w-150px">
            <el-option v-for="c in categoryList" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="品牌" prop="brandId">
          <el-select v-model="queryParams.brandId" placeholder="全部" clearable class="!w-160px">
            <el-option v-for="b in brandList" :key="b.id" :label="b.name" :value="b.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="系列" prop="seriesId">
          <el-select v-model="queryParams.seriesId" placeholder="全部" clearable class="!w-150px">
            <el-option v-for="s in seriesList" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm('create')" v-hasPermi="['saas:product:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新增产品
          </el-button>
          <el-button type="primary" plain @click="handleImport" v-hasPermi="['saas:product:import']">
            <Icon icon="ep:upload" class="mr-5px" /> 导入
          </el-button>
          <el-button
            type="warning"
            plain
            @click="bulkPriceRef?.open()"
            v-hasPermi="['saas:product:update']"
          >
            <Icon icon="ep:money" class="mr-5px" /> 批量改价
          </el-button>
          <el-button
            type="success"
            plain
            :loading="exportLoading"
            @click="handleExport"
            v-hasPermi="['saas:product:query']"
          >
            <Icon icon="ep:download" class="mr-5px" /> 导出
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <!-- 成本价是敏感字段：默认遮住，管理员主动点开才显示。
           没有 saas:product:cost 权限的人连开关都不显示——后端根本不下发 costPrice -->
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 个产品
        </div>
        <el-switch
          v-if="canViewCost"
          v-model="showCost"
          inline-prompt
          active-text="显示成本价"
          inactive-text="隐藏成本价"
          style="--el-switch-on-color: var(--color-palette-f59e0b)"
        />
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <!-- 图片独立一列：和名称挤在一起会撑高行、也对不齐 -->
        <el-table-column label="图片" width="72" align="center">
          <template #default="{ row }">
            <span class="prod-thumb" :class="{ 'is-empty': !row.pointIconKey }">
              <Icon v-if="row.pointIconKey" :icon="row.pointIconKey" :size="22" />
              <img v-else-if="row.imageUrl" :src="row.imageUrl" alt="" />
              <Icon v-else icon="ep:picture" :size="16" />
            </span>
          </template>
        </el-table-column>
        <el-table-column label="产品" min-width="240">
          <template #default="{ row }">
            <div class="cell-main">
              {{ row.name }}
              <el-tag v-if="row.isPackage" size="small" type="warning" effect="plain" class="ml-4px">套餐</el-tag>
              <el-tag v-if="row.bundleItemCount" size="small" type="info" effect="plain" class="ml-4px">
                {{ row.bundleItemCount }} 项 · ¥{{ fmt(row.bundlePrice) }}
              </el-tag>
              <el-tag v-if="row.specCount" size="small" type="info" effect="plain" class="ml-4px">规格 {{ row.specCount }}</el-tag>
            </div>
            <div class="cell-sub">
              {{ row.model || '—' }} · {{ row.barcode || '无条码' }} · {{ row.unit || '个' }}
              <template v-if="row.seriesName"> · 系列：{{ row.seriesName }}</template>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="类别" min-width="104">
          <template #default="{ row }">
            <span>{{ row.categoryName || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="品牌" min-width="124">
          <template #default="{ row }">
            <span>{{ row.brandName || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="市场价" min-width="104" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="price-market">¥{{ fmt(row.marketPrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="最低零售" min-width="104" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span>¥{{ fmt(row.minRetailPrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="成本价" min-width="104" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span v-if="!canViewCost" class="price-masked">无权限</span>
            <span v-else-if="showCost && row.costPrice != null" class="price-cost">
              ¥{{ fmt(row.costPrice) }}
            </span>
            <span v-else-if="showCost" class="price-masked">未填</span>
            <span v-else class="price-masked" title="点击右上角「显示成本价」查看">****</span>
          </template>
        </el-table-column>
        <el-table-column label="毛利" min-width="88" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span v-if="!canViewCost" class="price-masked">无权限</span>
            <template v-else-if="showCost">
              <span :class="grossClass(row)">{{ grossRate(row) }}</span>
            </template>
            <span v-else class="price-masked" title="点击右上角「显示成本价」查看">****</span>
          </template>
        </el-table-column>
        <el-table-column label="业务开关" min-width="176">
          <template #default="{ row }">
            <el-tag v-if="row.showOnMap" size="small" type="info" class="mr-4px">点位</el-tag>
            <el-tag v-if="row.allowDiscount" size="small" type="warning" class="mr-4px">打折</el-tag>
            <el-tag v-if="row.enableSn" size="small" type="success" class="mr-4px">SN</el-tag>
            <el-tag v-if="row.enableBatch" size="small" type="success">批次</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" min-width="84" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'info'" effect="light" round>
              {{ row.status === 0 ? '有效' : '失效' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="104" align="center" fixed="right">
          <template #default="{ row }">
            <!-- 别人的公开产品后端会拒绝写入（validateWritable）：按钮不藏起来，用户改完才被拒 -->
            <el-tooltip v-if="row.readonly" content="公开产品只读，不能编辑或删除" placement="top">
              <span class="cell-readonly">只读</span>
            </el-tooltip>
            <template v-else>
              <el-button
                link
                type="primary"
                @click="openForm('update', row.id)"
                v-hasPermi="['saas:product:update']"
              >
                编辑
              </el-button>
              <el-button
                link
                type="danger"
                @click="handleDelete(row.id, row.name)"
                v-hasPermi="['saas:product:delete']"
              >
                删除
              </el-button>
            </template>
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

    <ProductForm ref="formRef" :brand-list="brandList" :category-list="categoryList" @success="getList" />
    <ProductImportDialog ref="importDialogRef" @success="getList" />
    <BulkPriceDialog
      ref="bulkPriceRef"
      :query-params="queryParams"
      :series-list="seriesList"
      :brand-list="brandList"
      :category-list="categoryList"
      @success="getList"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import {
  getProductPage,
  deleteProduct,
  getBrandList,
  getCategoryList,
  getSeriesList,
  exportProduct
} from '@/api/saas/product'
import download from '@/utils/download'
import { checkPermi } from '@/utils/permission'
import ProductForm from './ProductForm.vue'
import ProductImportDialog from './ProductImportDialog.vue'
import BulkPriceDialog from './BulkPriceDialog.vue'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'SaasProduct' })

const message = useMessage()
const route = useRoute()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const formRef = ref()
const importDialogRef = ref()
const bulkPriceRef = ref()
const brandList = ref<any[]>([])
const categoryList = ref<any[]>([])
const seriesList = ref<any[]>([])
/** 成本价默认隐藏，管理员主动点开 */
const showCost = ref(false)
/**
 * 能不能看成本：后端按 saas:product:cost 决定下发不下发 costPrice，
 * 前端这里只是决定「显示开关/占位文案」，真正的边界在服务端
 */
const canViewCost = computed(() => checkPermi(['saas:product:cost']))
const exportLoading = ref(false)

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined,
  model: undefined,
  barcode: undefined,
  keyword: undefined,
  categoryId: undefined as string | undefined,
  brandId: undefined as string | undefined,
  seriesId: undefined as string | undefined
})

const fmt = (v: any) => (v == null ? '—' : Number(v).toFixed(2))

/** 毛利率 = (市场价 - 成本价) / 市场价；成本价未下发（无权限）或未填时返回 — */
const grossRate = (row: any) => {
  if (!row.marketPrice || row.costPrice == null) return '—'
  const r = ((row.marketPrice - row.costPrice) / row.marketPrice) * 100
  return r.toFixed(1) + '%'
}
const grossClass = (row: any) => {
  if (!row.marketPrice || row.costPrice == null) return ''
  const r = ((row.marketPrice - row.costPrice) / row.marketPrice) * 100
  if (r < 15) return 'text-danger'
  if (r < 30) return 'text-warning'
  return 'text-success'
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getProductPage(queryParams)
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
  queryParams.name = undefined
  queryParams.model = undefined
  queryParams.barcode = undefined
  queryParams.keyword = undefined
  queryParams.categoryId = undefined
  queryParams.brandId = undefined
  queryParams.seriesId = undefined
  handleQuery()
}

const openForm = (type: string, id?: string) => {
  formRef.value.open(type, id)
}

/** 打开导入弹窗（上传 → 预检 → 导入 三步都在弹窗内完成） */
const handleImport = () => {
  importDialogRef.value.open()
}

/** 导出：只带筛选条件，导的是「筛选后的结果」而不是全库 */
const handleExport = async () => {
  try {
    exportLoading.value = true
    const filters = {
      name: queryParams.name,
      model: queryParams.model,
      barcode: queryParams.barcode,
      keyword: queryParams.keyword,
      categoryId: queryParams.categoryId,
      brandId: queryParams.brandId,
      seriesId: queryParams.seriesId
    }
    const data = await exportProduct(filters)
    const now = new Date()
    const date = formatDate(now, 'YYYYMMDD')
    download.excel(data as unknown as Blob, `产品库_${date}.csv`)
  } finally {
    exportLoading.value = false
  }
}

const handleDelete = async (id: string, name: string) => {
  await message.delConfirm(`确定删除产品「${name}」吗？`)
  await deleteProduct(id)
  message.success('删除成功')
  await getList()
}

onMounted(async () => {
  await Promise.all([
    getList(),
    getBrandList().then((d) => (brandList.value = d)),
    getCategoryList().then((d) => (categoryList.value = d)),
    getSeriesList().then((d) => (seriesList.value = d || [])).catch(() => (seriesList.value = []))
  ])
  // 支持 `/product/product?id=xxx` 直达某条产品（全局命令面板实体结果）
  const directId = route.query.id
  if (directId) {
    openForm('update', directId as string)
  }
})
</script>

<style lang="scss" scoped>
.product-page {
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

.prod-thumb {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  overflow: hidden;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 8px;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }

  &.is-empty {
    color: var(--el-text-color-placeholder);
    background: var(--el-fill-color-light);
  }
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.price-market {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.price-cost {
  color: var(--warning-text);
  font-weight: 500;
}

.price-masked {
  color: var(--text-secondary);
  letter-spacing: 2px;
  user-select: none;
}

.cell-readonly {
  font-size: 12px;
  color: var(--text-secondary);
  cursor: default;
}
</style>
