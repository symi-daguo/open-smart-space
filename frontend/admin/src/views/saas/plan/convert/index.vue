<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="plan-convert">
    <ContentWrap>
      <el-steps :active="step" align-center finish-status="success" class="mb-20px">
        <el-step title="选方案" description="方案摘要与库存检查" />
        <el-step title="选点位" description="按房间勾选要下单的点位" />
        <el-step title="确认下单" description="单据类型与出库仓库" />
      </el-steps>

      <PlanStep
        v-if="step === 0"
        v-model:planId="planId"
        v-model:warehouseId="stockWarehouseId"
        :warehouses="warehouses"
        :options="planOptions"
        :loading="planLoading"
        :preview="preview"
        :shortage-rows="shortageRows"
        @search="searchPlans"
        @change="handlePlanChange"
        @warehouse-change="reloadPreview"
      />

      <ItemStep v-else-if="step === 1" v-model="selectedIds" :rooms="rooms" />

      <OrderStep
        v-else-if="step === 2"
        v-model:orderType="orderType"
        v-model:warehouseId="submitWarehouseId"
        v-model:projectId="projectId"
        v-model:receiverName="receiverName"
        :preview="preview"
        :warehouses="warehouses"
        :project-options="projectOptions"
        :selected-count="selectedIds.length"
        :selected-qty="selectedQty"
        :selected-amount="selectedAmount"
        :shortage-count="shortageRows.length"
      />

      <el-result v-else icon="success" :title="`${result?.orderLabel}已生成`" :sub-title="result?.orderNo">
        <template #extra>
          <el-descriptions :column="2" border class="result-box">
            <el-descriptions-item label="单号">{{ result?.orderNo || '—' }}</el-descriptions-item>
            <el-descriptions-item label="明细">
              {{ result?.itemCount }} 行 / {{ result?.totalQty }} 件
            </el-descriptions-item>
            <el-descriptions-item label="金额">
              {{ result?.totalAmount == null ? '出货单不计金额（成本在出货时落定）' : '¥' + fmt(result?.totalAmount) }}
            </el-descriptions-item>
            <el-descriptions-item label="来源方案">{{ result?.planNo || '—' }}</el-descriptions-item>
          </el-descriptions>
          <div class="mt-16px">
            <el-button type="primary" @click="goOrder">查看单据</el-button>
            <el-button @click="restart">再下一次</el-button>
          </div>
        </template>
      </el-result>
    </ContentWrap>

    <ContentWrap v-if="step < 3">
      <div class="footer-bar">
        <el-button v-if="step > 0" @click="step--">上一步</el-button>
        <el-button v-if="step === 0" type="primary" :disabled="!canNextFromPlan" @click="step = 1">
          下一步
        </el-button>
        <el-button v-if="step === 1" type="primary" :disabled="!selectedIds.length" @click="step = 2">
          下一步
        </el-button>
        <el-button
          v-if="step === 2"
          type="primary"
          :loading="submitting"
          v-hasPermi="['saas:plan:convert']"
          @click="handleSubmit"
        >
          确认下单
        </el-button>
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { getWarehouseSimpleList } from '@/api/saas/stock'
import {
  getPlanOptions,
  getConvertPreview,
  getStockCheck,
  getProjectCandidates,
  convertToSaleOrder,
  convertToProjectOut
} from '@/api/saas/plan/convert'
import type { ConvertPreview, ConvertRoom, ConvertResult, PlanOption, ProjectOption } from '@/api/saas/plan/convert'
import PlanStep from './PlanStep.vue'
import ItemStep from './ItemStep.vue'
import OrderStep from './OrderStep.vue'

defineOptions({ name: 'SaasPlanConvert' })

const message = useMessage()
const router = useRouter()
const route = useRoute()

const step = ref(0)
const planId = ref('')
/** 预览用的库存口径（可切全部仓库），与下单仓库分开：想看全局库存但只从某个仓出货是常见场景 */
const stockWarehouseId = ref('')
const submitWarehouseId = ref('')
const planOptions = ref<PlanOption[]>([])
const planLoading = ref(false)
const warehouses = ref<any[]>([])
const preview = ref<ConvertPreview>()
const rooms = ref<ConvertRoom[]>([])
const stockRows = ref<any[]>([])
const selectedIds = ref<string[]>([])
const orderType = ref<'SALE_ORDER' | 'PROJECT_OUT'>('SALE_ORDER')
const projectOptions = ref<ProjectOption[]>([])
const projectId = ref('')
const receiverName = ref('')
const submitting = ref(false)
const result = ref<ConvertResult>()

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const allItems = computed(() => rooms.value.flatMap((room) => room.items))
const shortageRows = computed(() => stockRows.value.filter((row: any) => row.shortage))
const selectedQty = computed(() =>
  allItems.value.filter((i) => selectedIds.value.includes(i.itemId)).reduce((sum, i) => sum + (i.quantity || 0), 0)
)
const selectedAmount = computed(() =>
  allItems.value.filter((i) => selectedIds.value.includes(i.itemId)).reduce((sum, i) => sum + (i.amount || 0), 0)
)
const canNextFromPlan = computed(() => !!preview.value?.convertible && (preview.value?.totalItems || 0) > 0)

const searchPlans = async (keyword: string) => {
  planLoading.value = true
  try {
    const data = await getPlanOptions({ pageNo: 1, pageSize: 20, name: keyword || undefined })
    planOptions.value = data.list || []
  } finally {
    planLoading.value = false
  }
}

/** 换方案：所有派生状态全部重建 —— 把上一个方案的点位勾选带过去是最容易出的错 */
const handlePlanChange = async () => {
  step.value = 0
  result.value = undefined
  selectedIds.value = []
  await reloadPreview()
}

const reloadPreview = async () => {
  if (!planId.value) return
  const data = await getConvertPreview(planId.value, stockWarehouseId.value || undefined)
  preview.value = data
  rooms.value = data.rooms || []
  selectedIds.value = allItems.value.map((i) => i.itemId)

  const stock = await getStockCheck(planId.value, stockWarehouseId.value || undefined)
  stockRows.value = stock.items || []

  if (data.projectId) {
    projectId.value = data.projectId
  }
  const projects = await getProjectCandidates(planId.value)
  projectOptions.value = projects || []
}

const handleSubmit = async () => {
  if (!submitWarehouseId.value) {
    message.warning('请选择出库仓库')
    return
  }
  if (orderType.value === 'PROJECT_OUT' && !projectId.value) {
    message.warning('请选择要出货的项目')
    return
  }
  // 缺货确认必须让人主动点一次，不能静默下单；点「取消」直接中止（不吞掉 reject 会变成未捕获异常）
  if (shortageRows.value.length) {
    try {
      await message.confirm(`有 ${shortageRows.value.length} 个产品库存不足，仍要下单吗？`)
    } catch {
      return
    }
  }
  const payload = {
    planId: planId.value,
    warehouseId: submitWarehouseId.value,
    projectId: orderType.value === 'PROJECT_OUT' ? projectId.value : undefined,
    receiverName: orderType.value === 'PROJECT_OUT' ? receiverName.value || undefined : undefined,
    itemIds: selectedIds.value
  }
  submitting.value = true
  try {
    // 后端按 sale_order_id / project_out_id 做幂等：连点只会成功一次，第二次返回「已生成过 XSxxx」
    result.value =
      orderType.value === 'SALE_ORDER' ? await convertToSaleOrder(payload) : await convertToProjectOut(payload)
    step.value = 3
    message.success(`${result.value.orderLabel} ${result.value.orderNo || ''} 已生成`)
  } finally {
    submitting.value = false
  }
}

/** 单据列表页的路由名就是菜单里的 component_name（SaasStockSale / SaasStockProjectOut） */
const goOrder = () => {
  router.push({ name: result.value?.orderType === 'SALE_ORDER' ? 'SaasStockSale' : 'SaasStockProjectOut' })
}

const restart = async () => {
  step.value = 0
  selectedIds.value = []
  result.value = undefined
  await reloadPreview()
}

onMounted(async () => {
  const list = await getWarehouseSimpleList()
  warehouses.value = list || []
  submitWarehouseId.value = warehouses.value[0]?.id || ''
  await searchPlans('')
  const queryPlanId = route.query.planId as string | undefined
  if (queryPlanId) {
    planId.value = queryPlanId
    await reloadPreview()
  }
})
</script>

<style lang="scss" scoped>
.plan-convert {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.mb-20px {
  margin-bottom: 24px;
}
.mt-16px {
  margin-top: 16px;
}
.result-box {
  max-width: 520px;
  margin: 0 auto;
}
.footer-bar {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}
</style>
