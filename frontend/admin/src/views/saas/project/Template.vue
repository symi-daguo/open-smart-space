<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="template-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="模板名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="模板名称"
            clearable
            class="!w-220px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-140px">
            <el-option label="启用" :value="0" />
            <el-option label="停用" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm('create')"
            v-hasPermi="['saas:project-template:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增模板
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="模板名称" prop="name" min-width="200" />
        <el-table-column label="阶段 / 操作" min-width="320">
          <template #default="{ row }">
            <div class="stage-preview">
              <el-tag
                v-for="(stage, index) in parseStages(row.stages)"
                :key="index"
                size="small"
                effect="plain"
                class="stage-tag"
              >
                {{ stage.name }}
              </el-tag>
              <span v-if="parseStages(row.stages).length === 0" class="cell-sub">配置无法解析</span>
            </div>
            <div class="cell-sub">
              共 {{ parseStages(row.stages).length }} 个阶段 × 5 个操作 =
              {{ parseStages(row.stages).length * 5 }} 条任务
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 0 ? 'success' : 'info'" effect="light" round>
              {{ row.status === 0 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170" class-name="tabular-nums">
          <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" align="center">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="openForm('update', row.id)"
              v-hasPermi="['saas:project-template:update']"
            >
              编辑
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(row.id, row.name)"
              v-hasPermi="['saas:project-template:delete']"
            >
              删除
            </el-button>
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

    <el-dialog
      v-model="dialogVisible"
      :title="formType === 'create' ? '新增施工模板' : '编辑施工模板'"
      width="min(760px, calc(100vw - 32px))"
      :close-on-click-modal="false"
      append-to-body
    >
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="92px" v-loading="formLoading">
        <el-row :gutter="20">
          <el-col :span="16">
            <el-form-item label="模板名称" prop="name">
              <el-input v-model="formData.name" placeholder="例如：标准智能家居施工流程" maxlength="64" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="状态" prop="status">
              <el-select v-model="formData.status" class="w-full">
                <el-option label="启用" :value="0" />
                <el-option label="停用" :value="1" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="阶段配置" prop="stages">
          <el-input
            v-model="formData.stages"
            type="textarea"
            :rows="14"
            placeholder='[{"name":"深化设计","sort":1,"actions":["派工","开工","完工","验收","签字"]}]'
            class="json-editor"
          />
          <div class="editor-bar">
            <el-button size="small" plain @click="fillDefault">插入默认 8 节点配置</el-button>
            <el-button size="small" plain @click="formatJson">格式化</el-button>
            <span class="editor-tip">
              name 是阶段名，actions 是该阶段的 5 个操作；不填 actions 时按默认 5 个操作生成
            </span>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import {
  getTemplatePage,
  getTemplate,
  createTemplate,
  updateTemplate,
  deleteTemplate,
  DEFAULT_STAGES_JSON,
  type TemplateVO
} from '@/api/saas/project'

defineOptions({ name: 'SaasProjectTemplate' })

useTitle('施工模板')

const message = useMessage()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  status: undefined as number | undefined
})

/** 把 stages JSON 解析成 [{name}]，解析失败返回空数组（列表里不因为这个报错） */
const parseStages = (stages?: string) => {
  if (!stages) return [] as Array<{ name: string }>
  try {
    const parsed = JSON.parse(stages)
    if (!Array.isArray(parsed)) return []
    return parsed
      .map((item: any) => ({
        name: typeof item === 'string' ? item : item?.name || ''
      }))
      .filter((item: { name: string }) => !!item.name)
  } catch {
    return []
  }
}

/**
 * 时间格式化
 *
 * 后端 LocalDateTime 走的是全局 TimestampLocalDateTimeSerializer，返回的是
 * 13 位毫秒戳（如 1762186500000）而不是 "yyyy-MM-dd HH:mm"，直接渲染就是一串数字。
 * 这里同时兼容毫秒/秒/字符串三种形态，解析不出来就原样显示，不吞成空白。
 */
const fmtTime = (v: any) => {
  if (v == null || v === '') return '-'
  const n = typeof v === 'number' ? v : Number(v)
  if (!Number.isFinite(n)) return String(v)
  // 13 位按毫秒，10 位按秒
  const d = new Date(n > 1e11 ? n : n * 1000)
  const p = (x: number) => String(x).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getTemplatePage(queryParams)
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
  queryParams.status = undefined
  handleQuery()
}

// ============ 表单 ============
const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref('create')
const formRef = ref()

const defaultForm = (): TemplateVO => ({
  id: undefined,
  name: '',
  stages: DEFAULT_STAGES_JSON,
  status: 0
})

const formData = ref<TemplateVO>(defaultForm())

const rules = reactive({
  name: [{ required: true, message: '模板名称不能为空', trigger: 'blur' }],
  stages: [{ required: true, message: '阶段配置不能为空', trigger: 'blur' }]
})

const openForm = async (type: string, id?: number) => {
  dialogVisible.value = true
  formType.value = type
  formData.value = defaultForm()
  if (type === 'update' && id) {
    formLoading.value = true
    try {
      formData.value = await getTemplate(id)
    } finally {
      formLoading.value = false
    }
  }
}

const fillDefault = () => {
  formData.value.stages = DEFAULT_STAGES_JSON
}

const formatJson = () => {
  try {
    formData.value.stages = JSON.stringify(JSON.parse(formData.value.stages), null, 2)
  } catch {
    message.error('当前内容不是合法 JSON，无法格式化')
  }
}

const submitForm = async () => {
  const valid = await formRef.value?.validate()
  if (!valid) return
  // 提交前先本地校验一次 JSON，省一次失败往返
  try {
    const parsed = JSON.parse(formData.value.stages)
    if (!Array.isArray(parsed) || parsed.length === 0) {
      message.error('阶段配置必须是非空 JSON 数组')
      return
    }
  } catch {
    message.error('阶段配置不是合法 JSON')
    return
  }
  formLoading.value = true
  try {
    // 只提交 name / stages / status，createTime 之类的返回字段不回传
    const payload: TemplateVO = {
      id: formData.value.id,
      name: formData.value.name,
      stages: formData.value.stages,
      status: formData.value.status
    }
    if (formType.value === 'create') {
      await createTemplate(payload)
      message.success('模板创建成功')
    } else {
      await updateTemplate(payload)
      message.success('模板更新成功')
    }
    dialogVisible.value = false
    getList()
  } finally {
    formLoading.value = false
  }
}

const handleDelete = async (id: number, name: string) => {
  await message.delConfirm(`确定删除模板「${name}」吗？已用该模板建过的项目不受影响。`)
  await deleteTemplate(id)
  message.success('删除成功')
  await getList()
}

onMounted(() => {
  getList()
})
</script>

<style lang="scss" scoped>
.template-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stage-preview {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.stage-tag {
  font-size: 12px;
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.json-editor :deep(textarea) {
  font-family: 'SFMono-Regular', Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
}

.editor-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
}

.editor-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
