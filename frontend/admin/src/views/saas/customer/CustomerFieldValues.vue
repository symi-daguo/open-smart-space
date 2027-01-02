<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div v-if="fields.length" class="form-section">
    <div class="section-title">
      <span class="bar"></span>扩展字段
      <span class="section-hint">租户在「客户字段」里自己配的，必填项没填后端会拦</span>
    </div>
    <el-row :gutter="20">
      <el-col v-for="f in fields" :key="f.fieldKey" :xs="24" :sm="12">
        <el-form-item :label="f.fieldName" :required="f.required">
          <!-- 文本 -->
          <el-input
            v-if="f.fieldType === 'text'"
            v-model="values[f.fieldKey]"
            maxlength="500"
            show-word-limit
            :placeholder="`请输入${f.fieldName}`"
          />

          <!-- 数字：用 el-input-number 而不是 type=number 的 input，
               后者允许输入 e/+ 且拿不到数值校验，用户能填进「1e5」 -->
          <el-input-number
            v-else-if="f.fieldType === 'number'"
            :model-value="numberValue(f.fieldKey)"
            :controls="false"
            class="w-full"
            :placeholder="`请输入${f.fieldName}`"
            @update:model-value="(val) => setNumber(f.fieldKey, val)"
          />

          <!-- 日期：value-format 固定 yyyy-MM-dd，和库里存的格式一致 -->
          <el-date-picker
            v-else-if="f.fieldType === 'date'"
            v-model="values[f.fieldKey]"
            type="date"
            value-format="YYYY-MM-DD"
            :placeholder="`请选择${f.fieldName}`"
            class="w-full"
          />

          <!-- 单选 -->
          <el-select
            v-else-if="f.fieldType === 'select'"
            v-model="values[f.fieldKey]"
            clearable
            class="w-full"
            :placeholder="`请选择${f.fieldName}`"
          >
            <el-option v-for="o in f.options || []" :key="o" :label="o" :value="o" />
          </el-select>

          <!-- 多选：form 里存数组，提交时序列化成 JSON 字符串（后端按数组统一解析） -->
          <el-select
            v-else-if="f.fieldType === 'multiselect'"
            v-model="values[f.fieldKey]"
            multiple
            filterable
            clearable
            collapse-tags
            class="w-full"
            :placeholder="`请选择${f.fieldName}`"
          >
            <el-option v-for="o in f.options || []" :key="o" :label="o" :value="o" />
          </el-select>

          <!-- 未知类型（后端加了新类型但前端没跟上）不静默隐藏，否则用户以为字段丢了 -->
          <el-input v-else v-model="values[f.fieldKey]" :placeholder="`未知类型：${f.fieldType}`" />
        </el-form-item>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { getCustomerFieldList, type CustomerFieldDefVO } from '@/api/saas/customer'

/**
 * 客户表单里的「扩展字段」区块
 *
 * 单独拆成一个组件而不是塞进 CustomerForm.vue：
 *   CustomerForm 已经 335 行，再塞 120 行会过 400 行的维护线；
 *   而且这段逻辑（按类型渲染控件、多选数组 ⇄ JSON 字符串）和客户主表字段毫无耦合。
 *
 * 对外暴露四个方法，由 CustomerForm 在 open / 重置 / 提交时调用：
 *   init(fieldValues)  回填（编辑时传详情里的 fieldValues）
 *   reset()            清空成字段默认值
 *   getValues()        取提交值，key = 字段编码
 *   validate()         必填校验（前端挡一次，后端还会再挡一次）
 */
defineOptions({ name: 'CustomerFieldValues' })

const message = useMessage()

const fields = ref<CustomerFieldDefVO[]>([])
const values = reactive<Record<string, any>>({})
/** 字段定义只拉一次：租户配的字段在一次会话里不会变，每次开弹窗都拉一遍纯属浪费 */
const loaded = ref(false)
/** 并发保护：挂载时的 onMounted 与父组件的 init 可能同时触发，共用同一个请求 */
let loadingPromise: Promise<void> | null = null

const loadFields = async () => {
  if (loaded.value) return
  if (!loadingPromise) {
    // 拉不到就当作「没有扩展字段」：字段配置是附加能力，不能因为配置接口 500 让客户也建不了
    loadingPromise = (async () => {
      fields.value = (await getCustomerFieldList({ onlyEnabled: true }).catch(() => [])) || []
      loaded.value = true
    })()
  }
  await loadingPromise
}

const reset = () => {
  Object.keys(values).forEach((key) => delete values[key])
  fields.value.forEach((f) => {
    values[f.fieldKey] = f.fieldType === 'multiselect' ? [] : ''
  })
}

/** 回填：多选的值在库里是 JSON 数组字符串 */
const init = async (fieldValues?: Record<string, string> | null) => {
  await loadFields()
  reset()
  if (!fieldValues) return
  fields.value.forEach((f) => {
    const raw = fieldValues[f.fieldKey]
    if (raw === undefined || raw === null || raw === '') return
    values[f.fieldKey] = f.fieldType === 'multiselect' ? parseMulti(raw) : raw
  })
}

const parseMulti = (raw: string): string[] => {
  if (raw.trim().startsWith('[')) {
    try {
      const parsed = JSON.parse(raw)
      return Array.isArray(parsed) ? parsed.map((item) => String(item)) : []
    } catch {
      return []
    }
  }
  // 兼容 CSV 导入 / 手工写的逗号分隔值
  return raw.split(',').map((item) => item.trim()).filter(Boolean)
}

const numberValue = (key: string) => {
  const raw = values[key]
  if (raw === '' || raw === null || raw === undefined) return undefined
  const num = Number(raw)
  return Number.isNaN(num) ? undefined : num
}

const setNumber = (key: string, val?: number | null) => {
  values[key] = val === null || val === undefined ? '' : String(val)
}

const isBlank = (val: any) => {
  if (val === null || val === undefined) return true
  if (Array.isArray(val)) return val.length === 0
  return String(val).trim() === ''
}

const validate = () => {
  for (const f of fields.value) {
    if (f.required && isBlank(values[f.fieldKey])) {
      message.warning(`请填写「${f.fieldName}」`)
      return false
    }
  }
  return true
}

/**
 * 提交值：空值也要带上（空串）
 *
 * 后端是「按 key 覆盖」语义，不传的 key 保持原值 —— 少传一个 key 就等于
 * 用户清空之后清不掉。所以这里把渲染出来的每个字段都带上，空的就是空串。
 */
const getValues = (): Record<string, string> => {
  const result: Record<string, string> = {}
  fields.value.forEach((f) => {
    const val = values[f.fieldKey]
    if (Array.isArray(val)) {
      result[f.fieldKey] = JSON.stringify(val)
    } else {
      result[f.fieldKey] = val === null || val === undefined ? '' : String(val)
    }
  })
  return result
}

// 暴露给 CustomerForm：init / reset / getValues / validate。
// 必须放在这几个 const 之后 —— 放在前面会在 setup 执行到 defineExpose 时命中 TDZ。
defineExpose({ init, reset, getValues, validate })

// 双保险：父组件 open() 里已经 init 过一次，这里再挂载时拉一遍。
// 字段定义本身有 loaded 缓存 + 共用请求，重复调用只多一次判断，不会重复打接口。
onMounted(async () => {
  await loadFields()
  // 兜底：父组件没调 init 时也要给出空模型，否则 el-select multiple 拿到 undefined 会告警
  if (Object.keys(values).length === 0) {
    reset()
  }
})
</script>

<style lang="scss" scoped>
.form-section {
  margin-bottom: 8px;
}

.section-title {
  display: flex;
  align-items: center;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin: 4px 0 16px;

  .bar {
    display: inline-block;
    width: 3px;
    height: 14px;
    margin-right: 8px;
    border-radius: 4px;
    background: linear-gradient(180deg, var(--color-palette-2157ac), var(--color-palette-2e6bd6));
  }

  .section-hint {
    margin-left: 12px;
    font-size: 12px;
    font-weight: 400;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}
</style>
