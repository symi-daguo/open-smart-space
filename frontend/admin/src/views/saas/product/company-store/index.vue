<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="company-store-page">
    <ContentWrap>
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="76px"
      >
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
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 个公开产品
          <span class="sub-hint">
            公开产品对所有租户可见；转成私有时如果已被客户产品库引用，会被拦下来并列出客户
          </span>
        </div>
        <div v-if="canChangeScope && !readonlyAll">
          <el-button :disabled="selectedIds.length === 0" @click="handleScopeChange(1)">
            <Icon icon="ep:lock" class="mr-5px" /> 设为私有
          </el-button>
          <el-button
            type="primary"
            plain
            :disabled="selectedIds.length === 0"
            @click="handleScopeChange(2)"
          >
            <Icon icon="ep:unlock" class="mr-5px" /> 设为公开
          </el-button>
        </div>
      </div>

      <el-table
        v-loading="loading"
        :data="list"
        class="saas-table"
        row-key="id"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="46" />
        <el-table-column label="图片" width="72" align="center">
          <template #default="{ row }">
            <span class="cell-thumb" :class="{ 'is-empty': !row.imageUrl }">
              <img v-if="row.imageUrl" :src="row.imageUrl" alt="" />
              <Icon v-else icon="ep:picture" :size="16" />
            </span>
          </template>
        </el-table-column>
        <el-table-column label="产品" min-width="240">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div class="cell-sub">
              {{ row.model || '—' }} · {{ row.barcode || '无条码' }} · {{ row.unit || '个' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="类别" min-width="110">
          <template #default="{ row }">{{ row.categoryName || '—' }}</template>
        </el-table-column>
        <el-table-column label="品牌" min-width="120">
          <template #default="{ row }">{{ row.brandName || '—' }}</template>
        </el-table-column>
        <el-table-column label="市场价" min-width="110" align="right" class-name="tabular-nums">
          <template #default="{ row }">{{ money(row.marketPrice) }}</template>
        </el-table-column>
        <el-table-column label="最低零售" min-width="110" align="right" class-name="tabular-nums">
          <template #default="{ row }">{{ money(row.minRetailPrice) }}</template>
        </el-table-column>
        <el-table-column label="可见范围" min-width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.scope === 2 ? 'success' : 'info'" effect="light" round>
              {{ row.scopeName }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" min-width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'info'" effect="plain" size="small">
              {{ row.status === 0 ? '有效' : '失效' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="canChangeScope && !readonlyAll" label="操作" width="110" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="handleScopeChange(1, [row.id])">
              设为私有
            </el-button>
          </template>
        </el-table-column>

        <!-- 空态要能指导操作：这里只显示 scope=2 的产品，「没数据」的真实原因是没人设过公开，
             默认的「暂无数据」会让人以为是筛选筛选错了或者加载失败 -->
        <template #empty>
          <TableEmptyState>
            <el-empty description="暂无公开产品" :image-size="80">
              <div class="empty-guide">
                <template v-if="canChangeScope">
                  到「产品列表」编辑任意产品，把「可见范围」设为「公开」，它就会出现在这里。
                </template>
                <template v-else>
                  公司还未上架公开产品，请联系平台管理员设置产品可见范围。
                </template>
              </div>
            </el-empty>
          </TableEmptyState>
        </template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { checkPermi } from '@/utils/permission'
import {
  getCompanyProductPage,
  getBrandList,
  getCategoryList,
  updateProductScope
} from '@/api/saas/product'

defineOptions({ name: 'SaasProductCompanyStore' })

useTitle('公司产品库')

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const selectedIds = ref<string[]>([])
const queryFormRef = ref()
const brandList = ref<any[]>([])
const categoryList = ref<any[]>([])

/** 改可见范围需要独立权限点：这个动作会影响所有租户看到的产品 */
const canChangeScope = computed(() => checkPermi(['saas:product:company-store:scope']))
/**
 * 非平台租户看公司产品库是只读的（后端按租户下发 readonly），
 * 改范围的按钮点了必被拒 —— 整列整条工具栏一起藏掉，别让用户白改
 */
const readonlyAll = computed(() => list.value.length > 0 && list.value.every((row) => row.readonly))

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  model: undefined as string | undefined,
  barcode: undefined as string | undefined,
  categoryId: undefined as string | undefined,
  brandId: undefined as string | undefined
})

const money = (v: any) => (v == null ? '—' : '¥' + Number(v).toFixed(2))

const getList = async () => {
  loading.value = true
  try {
    const data = await getCompanyProductPage(queryParams)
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
  queryParams.categoryId = undefined
  queryParams.brandId = undefined
  handleQuery()
}

const handleSelectionChange = (rows: any[]) => {
  selectedIds.value = rows.map((row) => row.id)
}

/**
 * 批量改可见范围
 *
 * 转私有时后端会校验「是否已被客户产品库引用」，被拦时会返回带客户名的错误，
 * 这里不吞异常 —— 让用户看到到底是谁在用这个产品。
 */
const handleScopeChange = async (scope: number, ids?: string[]) => {
  const targetIds = ids && ids.length ? ids : selectedIds.value
  if (!targetIds.length) {
    message.warning('请先勾选产品')
    return
  }
  const action = scope === 2 ? '设为公开' : '设为私有'
  await message.confirm(
    scope === 2
      ? `确定把选中的 ${targetIds.length} 个产品${action}吗？公开后所有租户都能看到并使用它们。`
      : `确定把选中的 ${targetIds.length} 个产品${action}吗？被客户产品库引用的产品会被拒绝。`
  )
  const result: any = await updateProductScope(targetIds, scope)
  message.success(
    `${action}完成：改动 ${result?.updated ?? 0} 个，跳过 ${result?.skipped ?? 0} 个（本来就是该范围）`
  )
  await getList()
}

onMounted(async () => {
  await Promise.all([
    getList(),
    getBrandList().then((data) => (brandList.value = data)),
    getCategoryList().then((data) => (categoryList.value = data))
  ])
})
</script>

<style lang="scss" scoped>
.company-store-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  gap: 12px;
  flex-wrap: wrap;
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

.empty-guide {
  max-width: 420px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
