<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="sceneId ? '编辑场景' : '新建场景'"
    width="min(1040px, calc(100vw - 24px))"
    top="5vh"
    :close-on-click-modal="false"
    append-to-body
    class="scene-form-dialog"
  >
    <div v-loading="loading" class="scene-form">
      <!-- ============ 基本信息 ============ -->
      <el-form :model="form" label-width="82px" class="base-form">
        <div class="base-row">
          <el-form-item label="场景名称" class="grow" required>
            <el-input v-model="form.name" maxlength="64" show-word-limit placeholder="例如：回家模式" />
          </el-form-item>
          <el-form-item label="分类">
            <el-select v-model="form.category" class="w-160px">
              <el-option v-for="c in SCENE_CATEGORIES" :key="c" :label="c" :value="c" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="场景说明">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            maxlength="512"
            show-word-limit
            placeholder="给业主看的一句话，例如：进门自动开玄关灯、客厅灯调暗、窗帘拉上"
          />
        </el-form-item>
      </el-form>

      <!-- ============ 动作列表 ============ -->
      <div class="section">
        <div class="section-head">
          <div class="section-title">
            动作列表
            <span class="section-sub">按顺序串行执行，共 {{ actions.length }} 条</span>
          </div>
          <el-button type="primary" plain size="small" @click="addAction">
            <Icon icon="ep:plus" class="mr-4px" /> 添加动作
          </el-button>
        </div>

        <div v-if="!actions.length" class="empty-tip">
          还没有动作。点「添加动作」，一条动作对应 HA 的一个 service 调用，例如
          <code>light / turn_on / light.ke_ting_zhu_deng</code>
        </div>

        <el-table v-else :data="actions" class="action-table" size="small" row-key="uid">
          <el-table-column label="#" type="index" width="44" align="center" />
          <el-table-column label="实体 entityId" min-width="210">
            <template #default="{ row }">
              <el-input v-model="row.entityId" size="small" placeholder="light.ke_ting_zhu_deng" />
            </template>
          </el-table-column>
          <el-table-column label="域 domain" width="130">
            <template #default="{ row }">
              <el-select
                v-model="row.domain"
                size="small"
                filterable
                allow-create
                default-first-option
                placeholder="light"
              >
                <el-option v-for="d in HA_DOMAINS" :key="d" :label="d" :value="d" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="服务 service" width="170">
            <template #default="{ row }">
              <el-select
                v-model="row.service"
                size="small"
                filterable
                allow-create
                default-first-option
                placeholder="turn_on"
              >
                <el-option
                  v-for="s in serviceOptions(row.domain)"
                  :key="s"
                  :label="s"
                  :value="s"
                />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="参数 data（JSON）" min-width="230">
            <template #default="{ row }">
              <el-input
                v-model="row.dataText"
                size="small"
                :class="{ 'is-invalid': !isJsonObject(row.dataText) }"
                placeholder='{"brightness":200}'
              />
            </template>
          </el-table-column>
          <el-table-column label="延迟(ms)" width="108" align="center">
            <template #default="{ row }">
              <el-input-number
                v-model="row.delayMs"
                size="small"
                :min="0"
                :step="100"
                :controls="false"
                class="delay-input"
              />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="104" align="center">
            <template #default="{ $index }">
              <el-button link size="small" :disabled="$index === 0" @click="moveAction($index, -1)">
                上移
              </el-button>
              <el-button link size="small" @click="removeAction($index)">删</el-button>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>

        <div class="hint-row">
          <Icon icon="ep:info-filled" class="hint-icon" />
          <span>
            <b>延迟</b> 是「上一条执行完」之后等多久，用来做「先降窗帘再开灯」这种有先后的动作；
            <b>参数</b> 会与 entity_id 平铺发给 HA，把值写成 <code>{{ braceSample }}</code> 就能用下面的变量。
          </span>
        </div>
      </div>

      <!-- ============ 变量定义 ============ -->
      <div class="section">
        <div class="section-head">
          <div class="section-title">
            可变参数
            <span class="section-sub">可选，给同一个场景留出「这次亮一点 / 暗一点」的余地</span>
          </div>
          <el-button type="primary" plain size="small" @click="addVariable">
            <Icon icon="ep:plus" class="mr-4px" /> 添加变量
          </el-button>
        </div>

        <div v-if="!variables.length" class="empty-tip">
          不需要参数化就不用填。加一个 <code>brightness</code>，动作里把值写成
          <code>{{ braceSample }}</code>，下发时就能按房间现场调。
        </div>

        <el-table v-else :data="variables" class="var-table" size="small" row-key="uid">
          <el-table-column label="变量名" width="180">
            <template #default="{ row }">
              <el-input v-model="row.name" size="small" placeholder="brightness" />
            </template>
          </el-table-column>
          <el-table-column label="显示名" width="160">
            <template #default="{ row }">
              <el-input v-model="row.label" size="small" placeholder="亮度" />
            </template>
          </el-table-column>
          <el-table-column label="类型" width="130">
            <template #default="{ row }">
              <el-select v-model="row.type" size="small">
                <el-option label="数字" value="number" />
                <el-option label="文本" value="string" />
                <el-option label="开关" value="boolean" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="默认值" min-width="150">
            <template #default="{ row }">
              <el-input v-model="row.defaultValue" size="small" placeholder="200" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="70" align="center">
            <template #default="{ $index }">
              <el-button link size="small" @click="variables.splice($index, 1)">删</el-button>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
      </div>

      <el-alert v-if="errorMsg" :title="errorMsg" type="error" :closable="false" show-icon />
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, nextTick } from 'vue'
import {
  SCENE_CATEGORIES,
  HA_DOMAINS,
  HA_SERVICES,
  getScene,
  createScene,
  updateScene
} from '@/api/saas/iot/scene'

defineOptions({ name: 'SaasIotSceneForm' })

const emit = defineEmits(['success'])
const message = useMessage()

/** 模板里不能直接写双花括号，会被 Vue 当成插值，这里拼好再渲染 */
const braceSample = '{{brightness}}'

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const sceneId = ref<number>()
const errorMsg = ref('')

let uidSeed = 1

interface ActionRow {
  uid: number
  entityId: string
  domain: string
  service: string
  /** 参数以文本形式编辑，保存时再 parse 成对象 */
  dataText: string
  delayMs: number
}

interface VariableRow {
  uid: number
  name: string
  label: string
  type: 'number' | 'string' | 'boolean'
  defaultValue: string
}

const form = reactive({
  name: '',
  category: '自定义',
  description: ''
})
const actions = ref<ActionRow[]>([])
const variables = ref<VariableRow[]>([])

const serviceOptions = (domain: string) => HA_SERVICES[domain] || ['turn_on', 'turn_off']

const addAction = () => {
  actions.value.push({
    uid: uidSeed++,
    entityId: '',
    domain: 'light',
    service: 'turn_on',
    dataText: '',
    delayMs: 0
  })
}

const removeAction = (index: number) => {
  actions.value.splice(index, 1)
}

const moveAction = (index: number, offset: number) => {
  const target = index + offset
  if (target < 0 || target >= actions.value.length) return
  const list = actions.value
  ;[list[index], list[target]] = [list[target], list[index]]
}

const addVariable = () => {
  variables.value.push({
    uid: uidSeed++,
    name: '',
    label: '',
    type: 'number',
    defaultValue: ''
  })
}

/** 空串当作「没有参数」；非空必须是 JSON 对象 */
const isJsonObject = (text: string) => {
  if (!text || !text.trim()) return true
  try {
    const parsed = JSON.parse(text)
    return !!parsed && typeof parsed === 'object' && !Array.isArray(parsed)
  } catch (e) {
    return false
  }
}

const parseJsonObject = (text: string) => {
  if (!text || !text.trim()) return {}
  return JSON.parse(text)
}

/** 按变量类型转换默认值，避免数字被存成字符串后 HA 报参数不合法 */
const typedDefault = (row: VariableRow) => {
  const raw = row.defaultValue
  if (raw === '' || raw === undefined || raw === null) return undefined
  if (row.type === 'number') {
    const num = Number(raw)
    return Number.isNaN(num) ? undefined : num
  }
  if (row.type === 'boolean') {
    return raw === 'true' || raw === '1'
  }
  return raw
}

const emptyForm = () => {
  form.name = ''
  form.category = '自定义'
  form.description = ''
  actions.value = []
  variables.value = []
  errorMsg.value = ''
}

const open = async (id?: number) => {
  visible.value = true
  loading.value = true
  sceneId.value = id
  emptyForm()
  try {
    if (!id) return
    const detail: any = await getScene(id)
    form.name = detail.name || ''
    form.category = detail.category || '自定义'
    form.description = detail.description || ''
    actions.value = parseActions(detail.definition)
    variables.value = parseVariables(detail.variables)
    await nextTick()
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const parseActions = (definition?: string): ActionRow[] => {
  if (!definition) return []
  try {
    const parsed = JSON.parse(definition)
    const list = Array.isArray(parsed?.actions) ? parsed.actions : []
    return list.map((item: any) => ({
      uid: uidSeed++,
      entityId: item.entityId || '',
      domain: item.domain || 'light',
      service: item.service || 'turn_on',
      // data 为空的动作不显示 "{}"，否则会让人以为有个空参数要填
      dataText: item.data && Object.keys(item.data).length ? JSON.stringify(item.data) : '',
      delayMs: Number(item.delayMs || 0)
    }))
  } catch (e) {
    message.error('场景动作定义解析失败，可能这条历史数据的 JSON 已损坏')
    return []
  }
}

const parseVariables = (variablesJson?: string): VariableRow[] => {
  if (!variablesJson) return []
  try {
    const parsed = JSON.parse(variablesJson)
    if (!parsed || typeof parsed !== 'object') return []
    return Object.keys(parsed).map((name) => {
      const def = parsed[name] || {}
      return {
        uid: uidSeed++,
        name,
        label: def.label || '',
        type: def.type === 'string' || def.type === 'boolean' ? def.type : 'number',
        defaultValue: def.default === undefined || def.default === null ? '' : String(def.default)
      }
    })
  } catch (e) {
    return []
  }
}

const buildPayload = () => {
  const actionList = actions.value.map((row) => {
    const action: any = {
      entityId: row.entityId.trim(),
      domain: row.domain,
      service: row.service,
      delayMs: Number(row.delayMs || 0)
    }
    const data = parseJsonObject(row.dataText)
    if (Object.keys(data).length) action.data = data
    return action
  })

  const variableMap: Record<string, any> = {}
  variables.value.forEach((row) => {
    if (!row.name.trim()) return
    const def: any = {
      label: row.label || row.name,
      type: row.type
    }
    const value = typedDefault(row)
    if (value !== undefined) def.default = value
    variableMap[row.name.trim()] = def
  })

  return {
    id: sceneId.value,
    name: form.name.trim(),
    category: form.category,
    description: form.description,
    definition: JSON.stringify({ actions: actionList }),
    variables: JSON.stringify(variableMap)
  }
}

/** 前端先挡一遍明显的错误，省得白跑一次接口 */
const validate = () => {
  if (!form.name.trim()) {
    message.warning('请填写场景名称')
    return false
  }
  if (!actions.value.length) {
    message.warning('至少需要一条动作')
    return false
  }
  for (let i = 0; i < actions.value.length; i++) {
    const row = actions.value[i]
    if (!row.entityId.trim() || !row.domain || !row.service) {
      message.warning(`第 ${i + 1} 条动作的实体 / 域 / 服务都要填`)
      return false
    }
    if (!isJsonObject(row.dataText)) {
      message.warning(`第 ${i + 1} 条动作的参数不是合法 JSON 对象`)
      return false
    }
  }
  const names = variables.value.map((v) => v.name.trim()).filter(Boolean)
  if (new Set(names).size !== names.length) {
    message.warning('变量名重复了')
    return false
  }
  return true
}

const submit = async () => {
  if (!validate()) return
  saving.value = true
  try {
    const payload = buildPayload()
    if (sceneId.value) {
      await updateScene(payload)
      message.success('场景已更新')
    } else {
      await createScene(payload)
      message.success('场景已创建，别忘了发布后再下发')
    }
    emit('success')
    visible.value = false
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.scene-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-height: 72vh;
  overflow-y: auto;
  padding-right: 4px;
}

.base-row {
  display: flex;
  gap: 12px;

  .grow {
    flex: 1;
    min-width: 260px;
  }
}

.section {
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  padding: 12px 16px;
}

.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));

  .section-sub {
    margin-left: 8px;
    font-size: 12px;
    font-weight: 400;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.empty-tip {
  font-size: 12px;
  line-height: 1.8;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  background: var(--surface-subtle);
  border: 1px dashed var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  padding: 12px 16px;

  code {
    background: var(--surface-subtle);
    border-radius: 4px;
    padding: 0 4px;
    color: var(--accent-text);
  }
}

.action-table,
.var-table {
  width: 100%;
}

.delay-input {
  width: 92px;

  :deep(.el-input__inner) {
    text-align: center;
  }
}

:deep(.is-invalid .el-input__inner) {
  border-color: var(--color-palette-f56c6c);
}

.hint-row {
  display: flex;
  gap: 8px;
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  .hint-icon {
    color: var(--text-secondary);
    margin-top: 4px;
    flex-shrink: 0;
  }

  code {
    background: var(--surface-subtle);
    border-radius: 4px;
    padding: 0 4px;
    color: var(--accent-text);
  }
}
</style>
