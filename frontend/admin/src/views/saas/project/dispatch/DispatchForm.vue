<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog v-model="visible" :title="dialogTitle" width="760px" :close-on-click-modal="false" append-to-body>
    <!-- ============ 新建 / 编辑 ============ -->
    <el-form v-if="mode !== 'view'" ref="formRef" :model="form" :rules="rules" label-width="92px" v-loading="loading">
      <el-form-item label="项目" prop="projectId">
        <el-select
          v-model="form.projectId"
          placeholder="请选择项目"
          filterable
          class="w-full"
          @change="handleProjectChange"
        >
          <el-option v-for="p in projectList" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="施工阶段" prop="stageName">
        <el-select v-model="form.stageName" placeholder="先选项目" filterable class="w-full">
          <el-option v-for="s in stageOptions" :key="s" :label="s" :value="s" />
        </el-select>
        <div class="form-hint">同一项目同一阶段只能有一张未作废派工单</div>
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="200" placeholder="施工要求 / 注意事项" />
      </el-form-item>

      <!-- ============ 派给万师傅时才需要；不派第三方可以留空 ============ -->
      <el-divider content-position="left">
        <span class="text-[13px] text-[var(--el-text-color-secondary)]">上门服务信息（派给万师傅时必填）</span>
      </el-divider>
      <el-form-item label="服务地址">
        <el-cascader
          v-model="areaPath"
          :options="areaTree"
          :props="{ value: 'value', label: 'label', children: 'children' }"
          placeholder="选择省 / 市 / 区"
          clearable
          class="w-full"
        />
      </el-form-item>
      <el-form-item label="详细地址">
        <el-input v-model="form.serviceAddress" maxlength="500" placeholder="街道、门牌号、楼层、门禁密码等" />
      </el-form-item>
      <el-form-item label="客户姓名">
        <el-input v-model="form.buyerName" maxlength="64" placeholder="上门服务的客户" />
      </el-form-item>
      <el-form-item label="客户手机">
        <el-input v-model="form.buyerPhone" maxlength="11" placeholder="11 位手机号，万师傅会校验格式" />
      </el-form-item>
      <el-form-item label="服务类目">
        <el-select v-model="form.thirdServeCategory" placeholder="选择类目" clearable class="w-full">
          <el-option v-for="(label, val) in WANSHIFU_SERVE_CATEGORY" :key="val" :label="label" :value="Number(val)" />
        </el-select>
      </el-form-item>
      <el-form-item label="服务类型">
        <el-select v-model="form.thirdServeType" placeholder="智能家居安装选「安装」" clearable class="w-full">
          <el-option v-for="(label, val) in WANSHIFU_SERVE_TYPE" :key="val" :label="label" :value="Number(val)" />
        </el-select>
      </el-form-item>
    </el-form>

    <!-- ============ 详情 ============ -->
    <div v-else v-loading="loading">
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="派工单号">{{ detail?.dispatchNo }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="DISPATCH_STATUS[detail?.status || 0]?.type || 'info'" effect="light" round>
            {{ detail?.statusLabel || DISPATCH_STATUS[detail?.status || 0]?.label }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="项目">{{ detail?.projectName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="施工阶段">{{ detail?.stageName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="施工人员">{{ detail?.workerName || '未派单' }}</el-descriptions-item>
        <el-descriptions-item label="联系电话">{{ detail?.workerPhone || '—' }}</el-descriptions-item>
        <el-descriptions-item label="对象类型">{{ detail?.workerTypeLabel || '—' }}</el-descriptions-item>
        <el-descriptions-item label="工费">
          <span class="num">{{ money(detail?.laborFee) }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="计划工期">
          {{ detail?.planStartDate || '—' }} ~ {{ detail?.planEndDate || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="实际工期">
          {{ detail?.actualStartDate || '—' }} ~ {{ detail?.actualEndDate || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="派单人">{{ detail?.assignerName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="派单时间">
          {{ detail?.assignTime ? formatDate(detail.assignTime, 'YYYY-MM-DD HH:mm') : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="结算时间">
          {{ detail?.settleTime ? formatDate(detail.settleTime, 'YYYY-MM-DD HH:mm') : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="作废原因">{{ detail?.cancelReason || '—' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ detail?.remark || '—' }}</el-descriptions-item>
      </el-descriptions>

      <!-- ============ 第三方平台信息：只有派过万师傅才显示 ============ -->
      <el-descriptions
        v-if="detail?.source === 2 || detail?.thirdStatus || detail?.thirdOrderNo"
        title="万师傅平台"
        :column="2"
        border
        size="small"
        class="!mt-4"
      >
        <el-descriptions-item label="平台节点">
          {{ detail?.thirdStatus || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="万师傅单号">
          <!-- 下单后到 user_order_create 回调之前，这个号还拿不到 -->
          {{ detail?.thirdOrderNo || '待平台确认' }}
        </el-descriptions-item>
        <el-descriptions-item label="指派师傅">{{ detail?.thirdMasterName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="师傅电话">
          <!-- 万师傅给的是隐私号，订单完成 15 天后失效 -->
          {{ detail?.thirdMasterPhone || '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="平台费用">
          {{ detail?.thirdFee != null ? '¥' + detail.thirdFee : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="最后同步">
          {{ detail?.thirdSyncTime ? formatDate(detail.thirdSyncTime, 'YYYY-MM-DD HH:mm') : '—' }}
        </el-descriptions-item>
        <el-descriptions-item v-if="detail?.thirdErrorMsg" label="失败原因" :span="2">
          <span style="color: var(--el-color-danger)">{{ detail.thirdErrorMsg }}</span>
        </el-descriptions-item>
      </el-descriptions>

      <!-- 待派单：这里才填「派给谁、多少钱」 -->
      <div v-if="detail?.status === 1" class="action-box">
        <div class="box-title"><Icon icon="ep:user-filled" class="mr-5px" />派单</div>
        <el-form label-width="92px" size="small">
          <el-form-item label="派给">
            <el-radio-group v-model="assign.workerType">
              <el-radio :value="1">内部员工</el-radio>
              <el-radio :value="2">外部师傅</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item v-if="assign.workerType === 1" label="员工">
            <el-select v-model="assign.workerUserId" filterable placeholder="请选择员工" class="w-full">
              <el-option v-for="u in userList" :key="u.id" :label="u.nickname" :value="u.id" />
            </el-select>
          </el-form-item>
          <template v-else>
            <el-form-item label="师傅姓名">
              <el-input v-model="assign.workerName" maxlength="64" placeholder="外部师傅姓名" />
            </el-form-item>
            <el-form-item label="联系电话">
              <el-input v-model="assign.workerPhone" maxlength="32" placeholder="外部师傅电话" />
            </el-form-item>
          </template>
          <el-row :gutter="12">
            <el-col :span="12">
              <el-form-item label="计划开工">
                <el-date-picker v-model="assign.planStartDate" type="date" value-format="YYYY-MM-DD" class="w-full" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="计划完工">
                <el-date-picker v-model="assign.planEndDate" type="date" value-format="YYYY-MM-DD" class="w-full" />
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="工费金额">
            <el-input-number v-model="assign.laborFee" :min="0" :precision="2" :controls="false" class="!w-160px" />
          </el-form-item>
        </el-form>
      </div>

      <!-- 已派单之后：开工 / 完工 / 结算 + 调整工费 -->
      <div v-if="detail && detail.status >= 2 && detail.status <= 4" class="action-box">
        <div class="box-title"><Icon icon="ep:money" class="mr-5px" />工费调整（结算后冻结）</div>
        <div class="fee-row">
          <el-input-number v-model="newFee" :min="0" :precision="2" :controls="false" class="!w-160px" />
          <el-button size="small" @click="handleChangeFee" v-hasPermi="['saas:project:dispatch:assign']">
            保存工费
          </el-button>
        </div>
      </div>

      <div v-if="detail?.status === 5" class="tipline">
        <Icon icon="ep:lock" class="mr-4px" />已结算：工费金额已冻结，不可修改
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button v-if="mode !== 'view'" type="primary" :loading="saving" @click="submitForm">
        {{ mode === 'create' ? '创建派工单' : '保存' }}
      </el-button>
      <el-button
        v-if="detail?.status === 1"
        type="primary"
        :loading="saving"
        @click="handleAssign"
        v-hasPermi="['saas:project:dispatch:assign']"
      >
        确认派单
      </el-button>
      <el-button
        v-if="detail?.status === 2"
        type="primary"
        :loading="saving"
        @click="handleStage('start')"
        v-hasPermi="['saas:project:dispatch:execute']"
      >
        开工
      </el-button>
      <el-button
        v-if="detail?.status === 3"
        type="primary"
        :loading="saving"
        @click="handleStage('finish')"
        v-hasPermi="['saas:project:dispatch:execute']"
      >
        报完工
      </el-button>
      <el-button
        v-if="detail?.status === 4"
        type="success"
        :loading="saving"
        @click="handleStage('settle')"
        v-hasPermi="['saas:project:dispatch:settle']"
      >
        结算
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { getSimpleUserList } from '@/api/system/user'
import { getAreaTree } from '@/api/system/area'
import {
  DISPATCH_STATUS,
  getDispatch,
  getTaskMatrix,
  createDispatch,
  updateDispatch,
  assignDispatch,
  changeDispatchFee,
  startDispatch,
  finishDispatch,
  settleDispatch,
  type DispatchVO
} from '@/api/saas/project'

defineOptions({ name: 'ProjectDispatchForm' })

defineProps<{ projectList: any[] }>()
const emit = defineEmits(['success'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const mode = ref<'create' | 'edit' | 'view'>('create')
const detail = ref<DispatchVO | null>(null)
const stageOptions = ref<string[]>([])
const userList = ref<any[]>([])
const formRef = ref()

const form = ref<{
  id?: number
  projectId?: number
  stageName: string
  remark: string
  // 第三方下单信息（派给万师傅时必填）
  serviceProvince?: string
  serviceCity?: string
  serviceCounty?: string
  serviceAddress?: string
  buyerName?: string
  buyerPhone?: string
  thirdServeCategory?: number
  thirdServeType?: number
}>({
  projectId: undefined,
  stageName: '',
  remark: ''
})

/**
 * 省市区树，value 直接用名称。
 *
 * 上游 AreaSelect 组件输出的是 id 数组，而我们库表存的是名称（万师傅要的也是「示例省 / 示例市 / 示例区」这类行政区名称）。
 * 与其在 id 和名称之间来回转换（保存要转、回填要转、还容易漏），
 * 不如把 value 换成名称——一张树在内存里 map 一次就行。
 */
const areaTree = ref<any[]>([])
onMounted(async () => {
  if (areaTree.value.length) return
  try {
    const data: any[] = (await getAreaTree()) || []
    const toNameNode = (n: any): any => ({
      value: n.name,
      label: n.name,
      children: (n.children || []).map(toNameNode)
    })
    areaTree.value = data.map(toNameNode)
  } catch (e) {
    // 地区树加载失败不该阻塞建单：地址可以之后再补
    console.warn('[DispatchForm] 地区数据加载失败', e)
  }
})

/** 省市区双向绑定：直接映射到 form 的三个字段，省掉额外 handler */
const areaPath = computed<string[] | undefined>({
  get: () =>
    [form.value.serviceProvince, form.value.serviceCity, form.value.serviceCounty].some(Boolean)
      ? [form.value.serviceProvince, form.value.serviceCity, form.value.serviceCounty].filter(Boolean) as string[]
      : undefined,
  set: (v) => {
    form.value.serviceProvince = v?.[0]
    form.value.serviceCity = v?.[1]
    form.value.serviceCounty = v?.[2]
  }
})

const assign = ref<{
  workerType: number
  workerUserId?: number
  workerName: string
  workerPhone: string
  planStartDate?: string
  planEndDate?: string
  laborFee?: number
}>({ workerType: 1, workerUserId: undefined, workerName: '', workerPhone: '', laborFee: 0 })

const newFee = ref<number>(0)

const rules = {
  projectId: [{ required: true, message: '请选择项目', trigger: 'change' }],
  stageName: [{ required: true, message: '请选择施工阶段', trigger: 'change' }]
}

const dialogTitle = computed(() => {
  if (mode.value === 'create') return '新建派工单'
  if (mode.value === 'edit') return '编辑派工单'
  return '派工单详情'
})

const money = (value?: number) => (value == null ? '0.00' : Number(value).toFixed(2))

const handleProjectChange = async (projectId: number) => {
  form.value.stageName = ''
  stageOptions.value = []
  if (!projectId) return
  const matrix = await getTaskMatrix(projectId)
  stageOptions.value = (matrix?.stages || []).map((s: any) => s.stageName)
}

const open = async (m: 'create' | 'edit' | 'view', id?: number) => {
  mode.value = m
  visible.value = true
  detail.value = null
  formRef.value?.clearValidate()
  if (m === 'create') {
    form.value = { projectId: undefined, stageName: '', remark: '' }
    stageOptions.value = []
  } else {
    loading.value = true
    try {
      const data = await getDispatch(id as number)
      detail.value = data
      form.value = {
        id: data.id,
        projectId: data.projectId,
        stageName: data.stageName,
        remark: data.remark || '',
        // 第三方下单信息必须一起回填——这里是整体赋值，漏掉就等于清空
        serviceProvince: data.serviceProvince,
        serviceCity: data.serviceCity,
        serviceCounty: data.serviceCounty,
        serviceAddress: data.serviceAddress,
        buyerName: data.buyerName,
        buyerPhone: data.buyerPhone,
        thirdServeCategory: data.thirdServeCategory,
        thirdServeType: data.thirdServeType
      }
      newFee.value = Number(data.laborFee || 0)
      if (data.projectId) {
        const matrix = await getTaskMatrix(data.projectId)
        stageOptions.value = (matrix?.stages || []).map((s: any) => s.stageName)
      }
    } finally {
      loading.value = false
    }
  }
  if (userList.value.length === 0) {
    userList.value = (await getSimpleUserList()) || []
  }
}
defineExpose({ open })

const submitForm = async () => {
  const elForm = formRef.value
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  saving.value = true
  try {
    const payload = {
      projectId: form.value.projectId as number,
      stageName: form.value.stageName,
      remark: form.value.remark || undefined,
      // 第三方下单信息：留空就是普通派工单，不影响内部派工
      serviceProvince: form.value.serviceProvince || undefined,
      serviceCity: form.value.serviceCity || undefined,
      serviceCounty: form.value.serviceCounty || undefined,
      serviceAddress: form.value.serviceAddress || undefined,
      buyerName: form.value.buyerName || undefined,
      buyerPhone: form.value.buyerPhone || undefined,
      thirdServeCategory: form.value.thirdServeCategory,
      thirdServeType: form.value.thirdServeType
    }
    if (mode.value === 'create') {
      await createDispatch(payload)
      message.success('派工单已创建，接着在详情里派给具体人员')
    } else {
      await updateDispatch({ id: form.value.id as number, ...payload })
      message.success('已保存')
    }
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

const handleAssign = async () => {
  if (!detail.value) return
  if (assign.value.workerType === 1 && !assign.value.workerUserId) {
    message.error('请选择内部员工')
    return
  }
  if (assign.value.workerType === 2 && (!assign.value.workerName.trim() || !assign.value.workerPhone.trim())) {
    message.error('外部师傅必须填写姓名和电话')
    return
  }
  saving.value = true
  try {
    await assignDispatch({
      id: detail.value.id,
      workerType: assign.value.workerType,
      workerUserId: assign.value.workerUserId,
      workerName: assign.value.workerName || undefined,
      workerPhone: assign.value.workerPhone || undefined,
      planStartDate: assign.value.planStartDate || undefined,
      planEndDate: assign.value.planEndDate || undefined,
      laborFee: assign.value.laborFee
    })
    message.success('已派单')
    visible.value = false
    emit('success')
  } finally {
    saving.value = false
  }
}

const handleChangeFee = async () => {
  if (!detail.value) return
  saving.value = true
  try {
    await changeDispatchFee(detail.value.id, Number(newFee.value))
    message.success('工费已更新')
    emit('success')
  } finally {
    saving.value = false
  }
}

/** 开工 / 完工 / 结算：都是一次状态推进，确认后调对应端点 */
const handleStage = async (action: 'start' | 'finish' | 'settle') => {
  if (!detail.value) return
  const tips = {
    start: '确认开工？实际开工日取今天。',
    finish: '确认完工？实际完工日取今天。',
    settle: '确认结算？结算后工费金额将冻结，不可再修改。'
  }
  await message.confirm(tips[action], '状态推进')
  saving.value = true
  try {
    if (action === 'start') await startDispatch(detail.value.id)
    else if (action === 'finish') await finishDispatch(detail.value.id)
    else await settleDispatch(detail.value.id)
    message.success('状态已更新')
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
}
.num {
  font-variant-numeric: tabular-nums;
}

.action-box {
  margin-top: 16px;
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--surface-subtle);
  border: 1px dashed var(--color-palette-d8d6f5);
}

.box-title {
  display: flex;
  align-items: center;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
  margin-bottom: 12px;
}

.fee-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.tipline {
  display: flex;
  align-items: center;
  margin-top: 16px;
  font-size: 12px;
  color: var(--color-palette-d97706);
}

:deep(.el-dialog__body) {
  max-height: 70vh;
  overflow-y: auto;
}
</style>
