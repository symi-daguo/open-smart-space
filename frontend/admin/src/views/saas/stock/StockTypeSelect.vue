<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-select
    :model-value="modelValue"
    placeholder="请选择单据类型"
    class="!w-200px"
    @change="handleChange"
  >
    <el-option v-for="item in options" :key="item.code" :label="item.name" :value="item.code" />
  </el-select>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getInoutTypeSimpleList, STOCK_CHANGE_TYPE, type StockInoutTypeVO } from '@/api/saas/stock'

/**
 * 单据类型下拉（数据来自后端字典 stock_inout_type）
 *
 * 为什么只列四种已知编码：这个组件被入库/出库/调拨/领料四个表单共用，
 * 每个编码对应一个后端端点。门店自建的「退货入库」如果混进来，
 * 父组件提交时会落到 switch 的 default 分支 —— 弹「成功」但什么都没发生。
 */
defineOptions({ name: 'StockTypeSelect' })

// 不用变量接：模板里直接读 modelValue，接个 props 变量反而会触发未使用告警
defineProps<{ modelValue: string }>()
const emit = defineEmits(['change'])

type ChangeType = 'IN' | 'OUT' | 'TRANSFER' | 'PICKOUT'
const CHANGE_TYPES: ChangeType[] = ['IN', 'OUT', 'TRANSFER', 'PICKOUT']

const list = ref<StockInoutTypeVO[]>([])

const options = computed(() => {
  const known = list.value
    .filter((item) => CHANGE_TYPES.includes(item.code as ChangeType))
    .map((item) => ({ code: item.code as ChangeType, name: item.name }))
  // 字典没读到（没权限 / 没种子数据）时退回本地常量，下拉不能是空白
  return known.length === CHANGE_TYPES.length
    ? known
    : CHANGE_TYPES.map((code) => ({ code, name: STOCK_CHANGE_TYPE[code].title }))
})

const handleChange = (value: string) => {
  if (CHANGE_TYPES.includes(value as ChangeType)) {
    emit('change', value)
  }
}

onMounted(async () => {
  try {
    list.value = (await getInoutTypeSimpleList()) || []
  } catch {
    list.value = []
  }
})
</script>
