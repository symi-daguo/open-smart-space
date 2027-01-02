<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="level-price-editor">
    <div v-if="!productId" class="editor-hint">
      等级价需要产品先保存：点「确定」创建产品后，再打开编辑即可维护各等级的覆盖价。
    </div>

    <template v-else>
      <el-table v-loading="loading" :data="rows" size="small" class="saas-table">
        <el-table-column label="价格等级" min-width="150">
          <template #default="{ row }">
            <span class="cell-main">{{ row.levelName }}</span>
            <el-tag v-if="row.isDefault" size="small" type="success" class="ml-6px">默认</el-tag>
            <el-tag v-if="row.levelStatus === 1" size="small" type="info" class="ml-6px">停用</el-tag>
            <div class="cell-sub">{{ row.levelCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="折扣率" width="90" align="right">
          <template #default="{ row }">{{ discountText(row.discountRate) }}</template>
        </el-table-column>
        <el-table-column label="自动算价" width="110" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="price-auto">{{ money(row.autoPrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="覆盖价" width="160" align="right">
          <template #default="{ row }">
            <el-input-number
              v-model="overrides[row.priceLevelId]"
              :min="0"
              :precision="2"
              :controls="false"
              :disabled="!canEditPrice"
              placeholder="留空=自动"
              class="!w-full"
            />
          </template>
        </el-table-column>
        <el-table-column label="最终价" width="110" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span :class="row.overridden ? 'price-override' : 'price-final'">
              {{ money(finalPriceOf(row)) }}
            </span>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <div class="editor-hint">
        留空 = 按「折扣率 × 最低零售价」自动算；改等级折扣率时，未覆盖的产品会自动跟着变。
        清空已填的覆盖价并保存，即恢复为自动算。
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { checkPermi } from '@/utils/permission'
import {
  getProductLevelPrices,
  saveProductLevelPrices,
  type ProductLevelPriceVO
} from '@/api/saas/product'

defineOptions({ name: 'SaasProductLevelPriceEditor' })

const props = defineProps<{ productId?: string }>()

const message = useMessage()

const loading = ref(false)
const rows = ref<ProductLevelPriceVO[]>([])
/** levelId → 覆盖价；undefined 表示没填（按自动算） */
const overrides = ref<Record<string, number | undefined>>({})
/** 上次加载时的覆盖价快照，用来判断哪些行真的改过 */
const snapshot = ref<Record<string, number | undefined>>({})

/** 维护覆盖价是独立权限点：能看到等级价，不代表能改别人的报价依据 */
const canEditPrice = computed(() => checkPermi(['saas:product:price-level:price']))

const money = (v: any) => (v == null ? '—' : '¥' + Number(v).toFixed(2))

const discountText = (rate: any) => (rate == null ? '—' : (Number(rate) * 10).toFixed(1) + ' 折')

const finalPriceOf = (row: ProductLevelPriceVO) => {
  const override = overrides.value[row.priceLevelId]
  return override == null ? row.autoPrice ?? null : override
}

const refresh = async (productId?: string) => {
  const id = productId || props.productId
  rows.value = []
  overrides.value = {}
  snapshot.value = {}
  if (!id) return
  loading.value = true
  try {
    const data: ProductLevelPriceVO[] = (await getProductLevelPrices(id)) || []
    rows.value = data
    const init: Record<string, number | undefined> = {}
    data.forEach((row) => {
      init[row.priceLevelId] = row.overridePrice == null ? undefined : Number(row.overridePrice)
    })
    overrides.value = { ...init }
    snapshot.value = { ...init }
  } finally {
    loading.value = false
  }
}

/**
 * 保存改动过的覆盖价
 *
 * 只提交有变化的行：全量提交会把无权限看到的等级当成「没填」而删掉它的覆盖价。
 * price 传 null 表示清除覆盖。
 *
 * 返回 { changed, saved }：调用方要能区分「没改动」（changed=false）和
 * 「保存失败」（changed=true, saved=false）—— 后者不能拦住建产品，只能提示重进编辑。
 */
const save = async (productId?: string): Promise<{ changed: boolean; saved: boolean }> => {
  const id = productId || props.productId
  if (!id || !canEditPrice.value) return { changed: false, saved: true }
  const items: { priceLevelId: string; price: number | null }[] = []
  rows.value.forEach((row) => {
    const current = overrides.value[row.priceLevelId]
    const before = snapshot.value[row.priceLevelId]
    const normalizedCurrent = current == null ? null : Number(current)
    const normalizedBefore = before == null ? null : Number(before)
    if (normalizedCurrent !== normalizedBefore) {
      items.push({ priceLevelId: row.priceLevelId, price: normalizedCurrent })
    }
  })
  if (items.length === 0) return { changed: false, saved: true }
  try {
    await saveProductLevelPrices(id, items)
  } catch {
    return { changed: true, saved: false }
  }
  message.success(`等级价已更新（${items.length} 项）`)
  await refresh(id)
  return { changed: true, saved: true }
}

defineExpose({ refresh, save })
</script>

<style lang="scss" scoped>
.level-price-editor {
  width: 100%;
}

.editor-hint {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.price-auto {
  color: var(--text-secondary);
}

.price-final {
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.price-override {
  font-weight: 600;
  color: var(--danger-text);
}
</style>
