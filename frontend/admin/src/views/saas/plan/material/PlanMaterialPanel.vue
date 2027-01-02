<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <ContentWrap>
    <div class="panel-head">
      <div class="head-left">
        <span class="lbl">方案</span>
        <el-select
          v-model="planId"
          placeholder="输入方案名称 / 编号搜索"
          filterable
          remote
          clearable
          :remote-method="searchPlan"
          :loading="planLoading"
          class="!w-320px"
          @change="onPlanChange"
        >
          <el-option
            v-for="p in planOptions"
            :key="p.id"
            :label="`${p.planNo || ''} ${p.name}`"
            :value="p.id"
          />
        </el-select>
      </div>
      <div class="head-right">
        <span class="sum-item">材料 <b>{{ summary.itemCount || 0 }}</b> 项</span>
        <span class="sum-item">小计 <b class="amount">¥{{ fmt(summary.totalAmount) }}</b></span>
        <span class="sum-item">成本 <b>¥{{ fmt(summary.totalCost) }}</b></span>
      </div>
    </div>

    <el-alert type="info" :closable="false" show-icon class="mt-12px">
      材料金额<strong>不计入方案的应付合计</strong>（辅材单独算），本页的小计供报价单参考。
    </el-alert>

    <template v-if="planId">
      <el-table :data="rows" class="saas-table mt-12px" row-key="_key">
        <el-table-column label="材料" min-width="260">
          <template #default="{ row }">
            <el-select
              v-model="row.materialId"
              placeholder="从材料库选择"
              filterable
              clearable
              class="w-full"
              @change="(id: string) => onMaterialChange(row, id)"
            >
              <el-option
                v-for="m in materialOptions"
                :key="m.id"
                :label="`${m.name}${m.model ? ' · ' + m.model : ''}`"
                :value="m.id"
              >
                <span>{{ m.name }}</span>
                <span class="opt-sub">{{ m.model || '' }} / {{ m.unit || '' }}</span>
              </el-option>
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="分类" width="96">
          <template #default="{ row }">{{ materialOf(row.materialId)?.category || '—' }}</template>
        </el-table-column>
        <el-table-column label="单位" width="72" align="center">
          <template #default="{ row }">{{ materialOf(row.materialId)?.unit || '—' }}</template>
        </el-table-column>
        <el-table-column label="数量" width="140">
          <template #default="{ row }">
            <el-input-number v-model="row.quantity" :min="0.01" :precision="2" :step="1" controls-position="right" class="!w-120px" />
          </template>
        </el-table-column>
        <el-table-column label="单价" width="140">
          <template #default="{ row }">
            <el-input-number v-model="row.unitPrice" :min="0" :precision="2" :step="1" controls-position="right" class="!w-120px" />
          </template>
        </el-table-column>
        <el-table-column label="小计" width="110" align="right" class-name="tabular-nums">
          <template #default="{ row }">
            <span class="amount">¥{{ fmt(lineAmount(row)) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" width="180">
          <template #default="{ row }">
            <el-input v-model="row.remark" placeholder="可选" maxlength="200" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="70" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" @click="removeRow($index)">删除</el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <div class="panel-foot">
        <el-button plain @click="addRow" v-hasPermi="['saas:plan:update']">
          <Icon icon="ep:plus" class="mr-5px" /> 添加材料
        </el-button>
        <div class="foot-right">
          <span class="foot-total">本单材料小计 ¥{{ fmt(localTotal) }}</span>
          <el-button type="primary" :loading="saving" @click="handleSave" v-hasPermi="['saas:plan:update']">
            保存材料清单
          </el-button>
        </div>
      </div>
    </template>

    <TableEmptyState v-else>
      <el-empty description="先在上方选择一个方案，再来配材料" />
    </TableEmptyState>
  </ContentWrap>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted } from 'vue'
import { getMaterialPage, getPlanMaterialList, savePlanMaterial, getPlanMaterialSummary } from '@/api/saas/plan/material'
import { getPlanPage, getPlan } from '@/api/saas/plan'

defineOptions({ name: 'PlanMaterialPanel' })

const props = defineProps<{ planId?: string }>()
const emit = defineEmits(['change'])
const message = useMessage()

const planId = ref<string | undefined>(props.planId)
const planLoading = ref(false)
const planOptions = ref<any[]>([])
const materialOptions = ref<any[]>([])
const rows = ref<any[]>([])
const saving = ref(false)
const summary = ref<any>({ itemCount: 0, totalAmount: 0, totalCost: 0 })

let rowKey = 0

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const materialOf = (id?: string) => materialOptions.value.find((m) => m.id === id)

/** 行小计只用于页面显示，落库的金额以后端为准 */
const lineAmount = (row: any) => Number(row.quantity || 0) * Number(row.unitPrice || 0)

const localTotal = computed(() => rows.value.reduce((sum, r) => sum + lineAmount(r), 0))

const searchPlan = async (kw: string) => {
  planLoading.value = true
  try {
    const d = await getPlanPage({ pageNo: 1, pageSize: 30, name: (kw || '').trim() || undefined })
    planOptions.value = d.list || []
  } finally {
    planLoading.value = false
  }
}

const loadRows = async () => {
  if (!planId.value) {
    rows.value = []
    summary.value = { itemCount: 0, totalAmount: 0, totalCost: 0 }
    return
  }
  const [list, sum] = await Promise.all([
    getPlanMaterialList(planId.value),
    getPlanMaterialSummary(planId.value)
  ])
  rows.value = (list || []).map((r: any) => ({
    _key: ++rowKey,
    materialId: r.materialId,
    quantity: Number(r.quantity ?? 0),
    unitPrice: Number(r.unitPrice ?? 0),
    remark: r.remark || ''
  }))
  summary.value = sum || { itemCount: 0, totalAmount: 0, totalCost: 0 }
}

const onPlanChange = async () => {
  await loadRows()
  const p = planOptions.value.find((x) => x.id === planId.value)
  emit('change', { planId: planId.value, planName: p?.name })
}

/** 选材料时带出材料库售价（可改）；已经填过单价的行不覆盖 */
const onMaterialChange = (row: any, id: string) => {
  const m = materialOf(id)
  if (m) row.unitPrice = Number(m.salePrice ?? 0)
  if (!row.quantity) row.quantity = 1
}

const addRow = () => {
  rows.value.push({ _key: ++rowKey, materialId: undefined, quantity: 1, unitPrice: 0, remark: '' })
}

const removeRow = (index: number) => {
  rows.value.splice(index, 1)
}

const handleSave = async () => {
  const currentPlanId = planId.value
  if (!currentPlanId) {
    message.warning('请先选择方案')
    return
  }
  const items = rows.value.filter((r) => r.materialId)
  if (items.length !== rows.value.length) {
    message.warning('有一行还没有选材料，请补全或删除该行')
    return
  }
  saving.value = true
  try {
    await savePlanMaterial({
      planId: currentPlanId,
      items: items.map((r) => ({
        materialId: r.materialId,
        quantity: Number(r.quantity),
        unitPrice: Number(r.unitPrice),
        remark: r.remark || undefined
      }))
    })
    message.success('材料清单已保存')
    await loadRows()
  } finally {
    saving.value = false
  }
}

/** 材料库只取有效材料：停用的不该再被选进新方案 */
const loadMaterials = async () => {
  // 后端 pageSize 上限是 200，写 500 会直接被拒（"每页条数最大值为 200"）
  const d = await getMaterialPage({ pageNo: 1, pageSize: 200, status: 0 })
  materialOptions.value = d.list || []
}

watch(
  () => props.planId,
  async (val) => {
    if (val === planId.value) return
    planId.value = val
    await loadRows()
  }
)

onMounted(async () => {
  await Promise.all([loadMaterials(), searchPlan(''), loadRows()])
  // 从方案列表带 id 进来时，下拉里可能还没有这一项 —— 不补的话选中框会显示一串裸 id
  if (planId.value && !planOptions.value.some((p) => p.id === planId.value)) {
    const p = await getPlan(planId.value)
    if (p) planOptions.value.unshift({ id: p.id, name: p.name, planNo: p.planNo })
  }
})

defineExpose({ reload: loadRows })
</script>

<style lang="scss" scoped>
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.lbl {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.head-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.sum-item {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.mt-12px {
  margin-top: 12px;
}

.panel-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 16px;
}

.foot-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.foot-total {
  font-size: 14px;
  font-weight: 600;
  color: var(--accent-text);
}

.amount {
  font-weight: 600;
  color: var(--accent-text);
}

.opt-sub {
  float: right;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
