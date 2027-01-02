<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="formType === 'create' ? '新增项目' : '编辑项目'"
    width="min(880px, calc(100vw - 32px))"
    :close-on-click-modal="false"
    append-to-body
    class="project-dialog"
  >
    <el-form
      ref="formRef"
      :model="formData"
      :rules="rules"
      label-width="96px"
      v-loading="formLoading"
    >
      <!-- ============ 分组一：项目基本信息 ============ -->
      <div class="form-section">
        <div class="section-title"><span class="bar"></span>项目信息</div>
        <el-row :gutter="20">
          <el-col :xs="24" :sm="16">
            <el-form-item label="项目名称" prop="name">
              <el-input
                v-model="formData.name"
                placeholder="例如：大锅小区 3-1801 全屋智能"
                maxlength="128"
                show-word-limit
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="所属门店" prop="deptId">
              <el-tree-select
                v-model="formData.deptId"
                :data="deptList"
                :props="{ label: 'name', value: 'id', children: 'children' }"
                check-strictly
                default-expand-all
                placeholder="请选择门店/部门"
                class="w-full"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="项目经理" prop="managerId">
              <el-select
                v-model="formData.managerId"
                placeholder="施工任务默认派给他"
                clearable
                filterable
                class="w-full"
              >
                <el-option
                  v-for="u in userList"
                  :key="u.id"
                  :label="u.nickname"
                  :value="u.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="关联客户" prop="customerId">
              <el-select
                v-model="formData.customerId"
                placeholder="输入姓名搜索"
                clearable
                filterable
                remote
                :remote-method="searchCustomer"
                :loading="customerLoading"
                class="w-full"
                @change="onCustomerChange"
              >
                <el-option
                  v-for="c in customerOptions"
                  :key="c.id"
                  :label="`${c.name}${c.phone ? ' · ' + c.phone : ''}`"
                  :value="c.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="关联方案" prop="planId">
              <el-select
                v-model="formData.planId"
                :placeholder="formData.customerId ? '选客户名下的报价方案' : '请先选择客户'"
                :disabled="!formData.customerId"
                clearable
                filterable
                remote
                :remote-method="searchPlan"
                :loading="planLoading"
                class="w-full"
              >
                <el-option
                  v-for="p in planOptions"
                  :key="p.id"
                  :label="`${p.name}${p.finalAmount != null ? ' · ¥' + p.finalAmount : ''}`"
                  :value="p.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="施工模板" prop="templateId">
              <el-select
                v-model="formData.templateId"
                placeholder="不选则用默认 8 节点 × 5 操作"
                clearable
                class="w-full"
              >
                <el-option
                  v-for="t in templateList"
                  :key="t.id"
                  :label="t.name"
                  :value="t.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
      </div>

      <!-- ============ 分组二：计划与地址 ============ -->
      <div class="form-section">
        <div class="section-title"><span class="bar"></span>工期与现场</div>
        <el-row :gutter="20">
          <el-col :xs="24" :sm="12">
            <el-form-item label="计划开工" prop="startDate">
              <el-date-picker
                v-model="formData.startDate"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="选择开工日"
                class="w-full"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="计划完工" prop="planEndDate">
              <el-date-picker
                v-model="formData.planEndDate"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="选择完工日"
                class="w-full"
              />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="施工地址" prop="address">
              <el-input v-model="formData.address" placeholder="小区 + 楼栋房号" maxlength="255" />
            </el-form-item>
          </el-col>
        </el-row>
        <div v-if="formType === 'create'" class="create-tip">
          创建后会自动生成 {{ stageCount }} 个施工节点 × 5 个操作 = {{ stageCount * 5 }} 条施工任务，
          可在「施工看板」里逐格推进状态。
        </div>
      </div>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">再想想</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, unref, computed } from 'vue'
import {
  getProject,
  createProject,
  updateProject,
  getTemplateList,
  DEFAULT_STAGES,
  type ProjectVO
} from '@/api/saas/project'
import { getSimpleDeptList } from '@/api/system/dept'
import { getSimpleUserList } from '@/api/system/user'
import { getCustomerPage } from '@/api/saas/customer'
import { getPlanPage } from '@/api/saas/plan'

defineOptions({ name: 'ProjectForm' })

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref('create')
const formRef = ref()

const deptList = ref<any[]>([])
const userList = ref<any[]>([])
const templateList = ref<any[]>([])
const customerOptions = ref<any[]>([])
const customerLoading = ref(false)
const planOptions = ref<any[]>([])
const planLoading = ref(false)

const defaultForm = (): ProjectVO => ({
  id: undefined,
  deptId: undefined,
  name: '',
  customerId: undefined,
  planId: undefined,
  templateId: undefined,
  managerId: undefined,
  startDate: undefined,
  planEndDate: undefined,
  address: ''
})

const formData = ref<ProjectVO>(defaultForm())

/** 建项目会生成多少阶段：选了模板按模板算，没选就是内置 8 个 */
const stageCount = computed(() => {
  const template = templateList.value.find((t) => t.id === formData.value.templateId)
  if (!template?.stages) return DEFAULT_STAGES.length
  try {
    const parsed = JSON.parse(template.stages)
    return Array.isArray(parsed) && parsed.length > 0 ? parsed.length : DEFAULT_STAGES.length
  } catch {
    return DEFAULT_STAGES.length
  }
})

const rules = reactive({
  name: [{ required: true, message: '项目名称不能为空', trigger: 'blur' }],
  deptId: [{ required: true, message: '必须选择所属门店', trigger: 'change' }]
})

/** 客户远程搜索：客户量大，一次性拉全量下拉会卡 */
const searchCustomer = async (query: string) => {
  customerLoading.value = true
  try {
    // 纯数字按手机号查：后端 name 走 LOWER(name) LIKE，输手机号永远查不到人
    const kw = (query || '').trim()
    const data = await getCustomerPage({
      pageNo: 1,
      pageSize: 20,
      ...(/^\d{6,}$/.test(kw) ? { phone: kw } : { name: kw || undefined })
    })
    customerOptions.value = data.list || []
  } finally {
    customerLoading.value = false
  }
}

/** 方案必须挂在客户名下：先确定客户，再按 customerId 拉方案 */
const loadPlansByCustomer = async (customerId?: number, keyword?: string) => {
  if (!customerId) {
    planOptions.value = []
    return
  }
  planLoading.value = true
  try {
    const data = await getPlanPage({
      pageNo: 1,
      pageSize: 20,
      customerId,
      name: keyword || undefined
    })
    planOptions.value = data.list || []
  } finally {
    planLoading.value = false
  }
}

const searchPlan = async (query: string) => {
  await loadPlansByCustomer(formData.value.customerId, (query || '').trim())
}

/** 换客户后方案必须清空：否则会留下「A 客户的方案挂到 B 客户项目上」的错配 */
const onCustomerChange = async (customerId?: number) => {
  formData.value.planId = undefined
  await loadPlansByCustomer(customerId)
}

const loadBaseOptions = async () => {
  if (deptList.value.length === 0) {
    deptList.value = await getSimpleDeptList()
  }
  if (userList.value.length === 0) {
    userList.value = await getSimpleUserList()
  }
  if (templateList.value.length === 0) {
    templateList.value = (await getTemplateList()) || []
  }
}

const open = async (type: string, id?: number | string) => {
  dialogVisible.value = true
  formType.value = type
  formData.value = defaultForm()
  formRef.value?.resetFields()
  await loadBaseOptions()
  if (type === 'create') {
    await searchCustomer('')
    return
  }
  formLoading.value = true
  try {
    const data: ProjectVO = await getProject(id as any)
    formData.value = data
    // 编辑态把已有客户塞进下拉，否则输入框只显示 id
    if (data.customerId) {
      customerOptions.value = [
        { id: data.customerId, name: data.customerName || `客户#${data.customerId}` }
      ]
      // 编辑态也要把已选方案塞进选项，否则下拉只显示一个孤立 id
      await loadPlansByCustomer(data.customerId)
      if (data.planId && !planOptions.value.some((p: any) => p.id === data.planId)) {
        planOptions.value.unshift({ id: data.planId, name: `方案#${data.planId}` })
      }
    }
  } finally {
    formLoading.value = false
  }
}
defineExpose({ open })

const submitForm = async () => {
  const elForm = unref(formRef)
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  if (
    formData.value.startDate &&
    formData.value.planEndDate &&
    formData.value.planEndDate < formData.value.startDate
  ) {
    message.error('计划完工日不能早于开工日')
    return
  }
  formLoading.value = true
  try {
    // 只提交后端 VO 认的字段：编辑态拿回来的 progress / customerName / createTime 不该回传。
    // status / contractId 故意不回传：状态只能走状态机接口，合同由签约链路维护。
    const payload: ProjectVO = {
      id: formData.value.id,
      deptId: formData.value.deptId,
      name: formData.value.name,
      customerId: formData.value.customerId,
      planId: formData.value.planId,
      templateId: formData.value.templateId,
      managerId: formData.value.managerId,
      startDate: formData.value.startDate,
      planEndDate: formData.value.planEndDate,
      address: formData.value.address
    }
    if (formType.value === 'create') {
      await createProject(payload)
      message.success('项目创建成功，施工任务已生成')
    } else {
      await updateProject(payload)
      message.success('项目更新成功')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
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
}

.create-tip {
  margin: 4px 0 8px 96px;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--state-info-bg);
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-regular);
}

:deep(.el-dialog__body) {
  padding-top: 8px;
  max-height: 68vh;
  overflow-y: auto;
}
</style>
