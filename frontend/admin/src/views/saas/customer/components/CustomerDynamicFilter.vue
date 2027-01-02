<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    客户列表的动态筛选区

    渲染的是「搜索字段」配置页里启用的那几条（/saas/customer/search-field/list?onlyEnabled=true）。
    没有配置任何筛选字段时整块不渲染，客户列表的外观与改造前完全一致。
  -->
  <template v-if="fields.length > 0">
    <el-form-item v-for="field in fields" :key="field.id" :label="field.fieldLabel">
      <!-- 1 文本：姓名 / 电话 / 项目名，后端做模糊匹配 -->
      <el-input
        v-if="field.fieldType === 1"
        v-model="values[field.fieldKey]"
        clearable
        placeholder="请输入"
        class="!w-180px"
        @keyup.enter="emitChange"
        @clear="emitChange"
      />

      <!-- 2 下拉：候选优先用配置里的 options，为空则回退内置枚举 -->
      <el-select
        v-else-if="field.fieldType === 2"
        v-model="values[field.fieldKey]"
        clearable
        placeholder="全部"
        class="!w-160px"
        @change="emitChange"
      >
        <el-option
          v-for="opt in optionsOf(field)"
          :key="String(opt.value)"
          :label="opt.label"
          :value="opt.value"
        />
      </el-select>

      <!-- 3 日期：单个日期 = 「这一天」，转成后端要的 [00:00:00, 23:59:59] -->
      <el-date-picker
        v-else-if="field.fieldType === 3"
        v-model="dateValues[field.fieldKey]"
        type="date"
        value-format="YYYY-MM-DD"
        placeholder="选择日期"
        class="!w-160px"
        @change="emitChange"
      />

      <!-- 4 数值：区间（面积这类「百来平」的判断没人用等值） -->
      <span v-else-if="field.fieldType === 4" class="range-box">
        <el-input-number
          v-model="rangeValues[field.fieldKey].min"
          :min="0"
          :controls="false"
          placeholder="最小"
          class="!w-80px"
          @change="emitChange"
        />
        <span class="range-sep">~</span>
        <el-input-number
          v-model="rangeValues[field.fieldKey].max"
          :min="0"
          :controls="false"
          placeholder="最大"
          class="!w-80px"
          @change="emitChange"
        />
      </span>
    </el-form-item>
  </template>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  getCustomerChannelList,
  getSearchFieldList,
  type CustomerSearchFieldVO
} from '@/api/saas/customer'

/**
 * 客户列表动态筛选区
 *
 * 为什么不直接写进 index.vue：
 *   那个文件已经 650 行，再塞 150 行动态渲染只会更难维护；
 *   而且「按配置渲染筛选」和「客户列表本身」是两件事，
 *   改筛选逻辑不该动到列表的增删改查。
 *
 * 维度与后端 CustomerMapper.selectPage 的 eqIfPresent 一一对应：
 *   level / channelId / houseType / stage → eq
 *   areaSize → areaMin / areaMax 区间
 *   nextFollowTime → followTimeBegin / followTimeEnd
 * 键名对不上就是「筛了没反应」，所以这里不做任何「拼装魔法」，一个维度一个写法。
 *
 * 白名单外的维度（比如客户姓名/电话/状态）后端不会返回 —— 它们在客户列表上
 * 已经是常驻筛选，重复渲染会出现两个同名输入框。
 */
defineOptions({ name: 'CustomerDynamicFilter' })

const emit = defineEmits(['change'])

/** 客户级别：与 CustomerForm 的下拉保持一致（后端存 1/2/3） */
const CUSTOMER_LEVELS = [
  { label: 'A 级（高意向）', value: 1 },
  { label: 'B 级（中意向）', value: 2 },
  { label: 'C 级（低意向）', value: 3 }
]

const HOUSE_TYPES = ['一室一厅', '两室一厅', '两室两厅', '三室一厅', '三室两厅', '四室两厅', '复式', '别墅', '商铺', '办公空间']
const STAGES = ['待量房', '已量房', '已出方案', '已报价', '待签约', '施工中', '已完工', '已验收']

const fields = ref<CustomerSearchFieldVO[]>([])
const channelOptions = ref<{ label: string; value: number }[]>([])

/** 文本 / 下拉 / 数值共用的值容器（key = fieldKey） */
const values = reactive<Record<string, any>>({})
/** 日期维度单独一个容器：一个日期要拆成 begin/end 两个查询参数 */
const dateValues = reactive<Record<string, string | undefined>>({})
/** 数值区间维度 */
const rangeValues = reactive<Record<string, { min?: number; max?: number }>>({})

const initContainers = (list: CustomerSearchFieldVO[]) => {
  for (const field of list) {
    if (field.fieldType === 3) {
      dateValues[field.fieldKey] = undefined
    } else if (field.fieldType === 4) {
      rangeValues[field.fieldKey] = { min: undefined, max: undefined }
    } else {
      values[field.fieldKey] = undefined
    }
  }
}

/**
 * 下拉候选
 *
 * 配置里配了 options 就用配置的（管理员自己决定分档）；
 * 没配则回退到内置：客户状态 / 客户级别 / 渠道 / 户型 / 施工阶段。
 * 渠道必须取渠道表，而不是写死 —— 新增一个渠道后筛选框里没有它，等于筛选失效。
 */
const optionsOf = (field: CustomerSearchFieldVO): { label: string; value: any }[] => {
  if (field.options && field.options.length > 0) {
    return field.options.map((o) => ({ label: o, value: o }))
  }
  switch (field.fieldKey) {
    case 'level':
      return CUSTOMER_LEVELS
    case 'channelId':
      return channelOptions.value
    case 'houseType':
      return HOUSE_TYPES.map((h) => ({ label: h, value: h }))
    case 'stage':
      return STAGES.map((s) => ({ label: s, value: s }))
    default:
      return []
  }
}

/** 只有渠道维度才需要渠道下拉，没配就不打这个接口（省一次可能 403 的请求） */
const loadChannelsIfNeeded = async (list: CustomerSearchFieldVO[]) => {
  const needChannel = list.some((f) => f.fieldKey === 'channelId')
  if (!needChannel) return
  const channels = (await getCustomerChannelList({ onlyEnabled: true }).catch(() => [])) || []
  channelOptions.value = channels.map((c: any) => ({ label: c.name, value: c.id }))
}

/**
 * 数值维度的查询参数名
 *
 * 后端 CustomerPageReqVO 里写的是 areaMin / areaMax（不是 areaSizeMin），
 * 键名对不上就是「填了面积区间没反应」，所以这里显式列一张表，不做 `${key}Min` 的拼装。
 */
const NUMERIC_PARAM_KEYS: Record<string, [string, string]> = {
  areaSize: ['areaMin', 'areaMax']
}

/** 组装查询参数：空值一律不传，否则后端会把 undefined 当成「筛了个空」 */
const buildParams = (): Record<string, any> => {
  const params: Record<string, any> = {}
  for (const field of fields.value) {
    const key = field.fieldKey
    if (field.fieldType === 3) {
      const day = dateValues[key]
      if (day) {
        // 后端是 LocalDateTime，用半开区间表达「这一天」太啰嗦，直接给当天首尾
        params.followTimeBegin = `${day} 00:00:00`
        params.followTimeEnd = `${day} 23:59:59`
      }
      continue
    }
    if (field.fieldType === 4) {
      const range = rangeValues[key]
      const [minKey, maxKey] = NUMERIC_PARAM_KEYS[key] || [`${key}Min`, `${key}Max`]
      if (range?.min != null) params[minKey] = range.min
      if (range?.max != null) params[maxKey] = range.max
      continue
    }
    const value = values[key]
    if (value !== undefined && value !== null && value !== '') {
      params[key] = value
    }
  }
  return params
}

const emitChange = () => {
  emit('change', buildParams())
}

/** 重置所有动态条件（父页面点「重置」时调用） */
const reset = () => {
  for (const key of Object.keys(values)) values[key] = undefined
  for (const key of Object.keys(dateValues)) dateValues[key] = undefined
  for (const key of Object.keys(rangeValues)) {
    rangeValues[key] = { min: undefined, max: undefined }
  }
}

defineExpose({ reset })

onMounted(async () => {
  const list = (await getSearchFieldList({ onlyEnabled: true }).catch(() => [])) || []
  fields.value = list as CustomerSearchFieldVO[]
  initContainers(fields.value)
  loadChannelsIfNeeded(fields.value)
})
</script>

<style lang="scss" scoped>
.range-box {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.range-sep {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
