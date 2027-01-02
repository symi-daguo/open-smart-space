<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog v-model="visible" title="SN 扫码入库" width="620px" append-to-body>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" v-loading="loading">
      <el-form-item label="产品" prop="productId">
        <el-select
          v-model="form.productId"
          placeholder="搜索启用 SN 管理的产品"
          filterable
          remote
          :remote-method="searchProduct"
          :loading="productLoading"
          class="w-full"
        >
          <el-option
            v-for="p in snProducts"
            :key="p.id"
            :label="`${p.name}${p.model ? ' · ' + p.model : ''}`"
            :value="p.id"
          />
        </el-select>
        <div v-if="!snProducts.length && !loading && !productKeyword" class="form-hint">
          没有启用 SN 管理的产品。请先在产品资料里打开「序列号管理」。
        </div>
      </el-form-item>
      <el-form-item label="入库仓库" prop="warehouseId">
        <el-select v-model="form.warehouseId" placeholder="请选择仓库" filterable class="w-full">
          <el-option v-for="w in warehouseList" :key="w.id" :label="w.name" :value="w.id" />
        </el-select>
      </el-form-item>
      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="数量" prop="quantity">
            <el-input-number v-model="form.quantity" :min="1" :precision="0" class="w-full" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="成本单价">
            <el-input-number v-model="form.costPrice" :min="0" :precision="2" class="w-full" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-form-item label="入库单号">
        <el-input v-model="form.bizNo" placeholder="留空自动生成" maxlength="60" />
      </el-form-item>
      <el-form-item label="SN 码" prop="codes">
        <el-input
          v-model="form.codes"
          type="textarea"
          :rows="5"
          placeholder="每行一个，或用逗号/空格分隔；个数必须等于入库数量"
        />
        <div class="form-hint">
          已录 <b :class="codeCount === form.quantity ? 'ok' : 'warn'">{{ codeCount }}</b>
          / {{ form.quantity }} 个
        </div>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确认入库</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { getProductSimpleList } from '@/api/saas/product'
import { getWarehouseSimpleList, inboundStockSn } from '@/api/saas/stock'

/**
 * SN 扫码入库
 *
 * 「登记 SN」与「入库存」是同一个动作：服务端会在同一事务里校验个数、
 * 调 stockIn 入库、写台账。所以这里不提供「先入库后补码」的入口 ——
 * 补不上的那批货会变成台账里永远查不到的黑洞。
 */
defineOptions({ name: 'SaasStockSnInboundForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const formRef = ref()
const warehouseList = ref<any[]>([])
const productList = ref<any[]>([])
const productLoading = ref(false)
/** 当前搜索词：为空时「没有 SN 产品」才是真的没配，搜不到只是关键字不匹配 */
const productKeyword = ref('')

const emptyForm = () => ({
  productId: undefined as number | undefined,
  warehouseId: undefined as number | undefined,
  quantity: 1,
  costPrice: 0,
  bizNo: '',
  codes: ''
})

const form = ref(emptyForm())

/** 只有启用 SN 管理的产品能走这条入口；没启用的产品入库走普通入库即可 */
const snProducts = computed(() => productList.value.filter((p) => p.enableSn))

const rules = {
  productId: [{ required: true, message: '请选择产品', trigger: 'change' }],
  warehouseId: [{ required: true, message: '请选择仓库', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入数量', trigger: 'blur' }]
}

/** 扫码枪的换行、手输的逗号/空格/分号混排都要能拆开 */
const splitCodes = (text: string) =>
  (text || '')
    .split(/[\s,，;；]+/)
    .map((s) => s.trim())
    .filter((s) => s.length > 0)

const codeCount = computed(() => splitCodes(form.value.codes).length)

const open = async () => {
  visible.value = true
  form.value = emptyForm()
  formRef.value?.clearValidate()
  productKeyword.value = ''
  loading.value = true
  try {
    const [warehouses, products] = await Promise.all([
      getWarehouseSimpleList(),
      // 只取首页 50 条：产品库上万条，新产品 id 更大，本地截断永远选不到
      getProductSimpleList({ limit: 50 })
    ])
    warehouseList.value = warehouses || []
    productList.value = products || []
    const defaultWarehouse = warehouseList.value.find((w) => w.isDefault)
    form.value.warehouseId = defaultWarehouse?.id || warehouseList.value[0]?.id
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

/** 远程搜索产品：关键字交给后端，别再靠本地 500 条过滤 */
const searchProduct = async (keyword: string) => {
  productKeyword.value = (keyword || '').trim()
  productLoading.value = true
  try {
    productList.value = (await getProductSimpleList({ keyword: productKeyword.value, limit: 50 })) || []
  } finally {
    productLoading.value = false
  }
}

const submit = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  const codes = splitCodes(form.value.codes)
  // 本地先拦一次：后端也会拦，但这里能立刻把「少了几个」说清楚
  if (codes.length !== form.value.quantity) {
    message.error(`SN 个数（${codes.length}）必须等于入库数量（${form.value.quantity}）`)
    return
  }
  saving.value = true
  try {
    await inboundStockSn({
      productId: form.value.productId as number,
      warehouseId: form.value.warehouseId as number,
      quantity: form.value.quantity,
      costPrice: form.value.costPrice,
      bizNo: form.value.bizNo || undefined,
      snCodes: codes
    })
    message.success(`已入库 ${codes.length} 件，SN 台账已登记`)
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.form-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  .ok {
    color: var(--success-text);
  }

  .warn {
    color: var(--danger-text);
  }
}
</style>
