<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="formType === 'create' ? '新增客户' : '编辑客户'"
    width="920px"
    :close-on-click-modal="false"
    append-to-body
    class="customer-dialog"
  >
    <el-form
      ref="formRef"
      :model="formData"
      :rules="rules"
      label-width="96px"
      v-loading="formLoading"
    >
      <!-- ============ 分组一：基本信息 ============ -->
      <div class="form-section">
        <div class="section-title">
          <span class="bar"></span>基本信息
        </div>
        <el-row :gutter="20">
          <el-col :xs="24" :sm="12">
            <el-form-item label="客户姓名" prop="name">
              <el-input v-model="formData.name" placeholder="请输入客户姓名（联系人）" maxlength="20" show-word-limit />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="客户名称" prop="companyName">
              <el-input v-model="formData.companyName" placeholder="公司主体，个人客户可留空" maxlength="128" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
            <el-form-item label="联系电话" prop="phone">
              <el-input v-model="formData.phone" placeholder="11 位手机号" maxlength="11" />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="12">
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
          <!-- 归属人：默认当前登录人；想换人/退回公海请走列表页的「分配」「退回公海」，
               这里不给 clearable —— 清空在编辑时不会真的把归属人改成空（MP 跳过 null 字段），
               留着只会让用户以为清掉了 -->
          <el-col :xs="24" :sm="12">
            <el-form-item label="归属人" prop="ownerId">
              <el-select
                v-model="formData.ownerId"
                placeholder="默认当前登录人"
                filterable
                class="w-full"
              >
                <el-option
                  v-for="u in userOptions"
                  :key="u.id"
                  :label="u.nickname || u.username"
                  :value="u.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <!-- 价格等级决定取价链第二环（客户等级价）：不挂等级，取价永远跳到产品等级价 -->
          <el-col :xs="24" :sm="12">
            <el-form-item label="价格等级" prop="priceLevelId">
              <el-select
                v-model="formData.priceLevelId"
                placeholder="不选则按产品等级价"
                clearable
                filterable
                class="w-full"
              >
                <el-option v-for="l in priceLevelList" :key="l.id" :label="l.name" :value="l.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="项目名称" prop="projectName">
              <el-input v-model="formData.projectName" placeholder="例如：大锅小区 3-1801 全屋智能" maxlength="128" />
            </el-form-item>
          </el-col>
        </el-row>
      </div>

      <!-- ============ 分组二：房屋与状态 ============ -->
      <div class="form-section">
        <div class="section-title">
          <span class="bar"></span>房屋与状态
        </div>
        <el-row :gutter="20">
          <el-col :xs="24" :sm="8">
            <el-form-item label="房屋面积" prop="areaSize">
              <el-input-number
                v-model="formData.areaSize"
                :min="0"
                :max="99999"
                :precision="2"
                :controls="false"
                placeholder="㎡"
                class="w-full"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="房屋户型" prop="houseType">
              <el-select v-model="formData.houseType" placeholder="请选择" clearable class="w-full">
                <el-option v-for="h in HOUSE_TYPES" :key="h" :label="h" :value="h" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="客户状态" prop="status">
              <el-select v-model="formData.status" placeholder="请选择" class="w-full">
                <el-option
                  v-for="(v, k) in CUSTOMER_STATUS"
                  :key="k"
                  :label="v.label"
                  :value="Number(k)"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="施工阶段" prop="stage">
              <el-select v-model="formData.stage" placeholder="请选择" clearable class="w-full">
                <el-option v-for="s in STAGES" :key="s" :label="s" :value="s" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="8">
            <el-form-item label="客户级别" prop="level">
              <el-select v-model="formData.level" placeholder="请选择" clearable class="w-full">
                <el-option label="A 级（高意向）" :value="1" />
                <el-option label="B 级（中意向）" :value="2" />
                <el-option label="C 级（低意向）" :value="3" />
              </el-select>
            </el-form-item>
          </el-col>
          <!-- 客户来源：渠道客户页的转化统计靠这个字段，不接的话渠道页统计永远是 0 -->
          <el-col :xs="24" :sm="8">
            <el-form-item label="客户来源" prop="channelId">
              <el-select v-model="formData.channelId" placeholder="请选择渠道" clearable filterable class="w-full">
                <el-option v-for="c in channelList" :key="c.id" :label="c.name" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="16">
            <el-form-item label="详细地址" prop="address">
              <el-input v-model="formData.address" placeholder="小区 + 楼栋房号" maxlength="255" />
            </el-form-item>
          </el-col>
        </el-row>
      </div>

      <!-- ============ 分组三：需求与跟进 ============ -->
      <div class="form-section">
        <div class="section-title">
          <span class="bar"></span>需求与跟进
        </div>
        <el-form-item label="客户需求" prop="demand">
          <el-input
            v-model="formData.demand"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="例如：全屋灯光+窗帘+空调控制，老人房要夜灯"
          />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="formData.remark" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="预算、竞品情况、特殊要求等" />
        </el-form-item>
        <!-- 仅流失客户展示丢单原因；其他状态不显示，避免把历史丢单结论带到新跟进里 -->
        <el-form-item v-if="formData.status === 4" label="丢单原因" prop="lostReason">
          <el-select v-model="formData.lostReason" placeholder="请选择丢单原因" clearable class="!w-320px">
            <el-option v-for="(v, k) in LOST_REASON" :key="k" :label="v.label" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="formData.status === 4" label="丢单说明" prop="lostNote">
          <el-input v-model="formData.lostNote" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="补充说明丢单细节等" />
        </el-form-item>
        <el-form-item label="下次跟进" prop="nextFollowTime">
          <el-date-picker
            v-model="formData.nextFollowTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="选择下次跟进时间"
            class="!w-320px"
          />
        </el-form-item>
      </div>

      <!-- ============ 分组四：扩展字段（租户在「客户字段」页自己配的） ============ -->
      <CustomerFieldValues ref="fieldValuesRef" />
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">再想想</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, unref, nextTick } from 'vue'
import { CUSTOMER_STATUS, LOST_REASON, getCustomer, createCustomer, updateCustomer, getCustomerChannelList } from '@/api/saas/customer'
import { getSimpleDeptList } from '@/api/system/dept'
import { getSimpleUserList } from '@/api/system/user'
import { getPriceLevelSimpleList } from '@/api/saas/product'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import CustomerFieldValues from './CustomerFieldValues.vue'

defineOptions({ name: 'CustomerForm' })

const emit = defineEmits(['success'])
const message = useMessage()
const userStore = useUserStore()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref('create')
const deptList = ref<any[]>([])
const userOptions = ref<any[]>([])
const priceLevelList = ref<any[]>([])
/** 客户来源（渠道）候选：渠道客户页的转化统计依赖客户挂上 channelId，这里必须能选 */
const channelList = ref<any[]>([])
/** 等级下拉接口要 saas:product:price-level:query，没有就别发请求 */
const canQueryPriceLevel = checkPermi(['saas:product:price-level:query'])
const fieldValuesRef = ref<InstanceType<typeof CustomerFieldValues>>()

const HOUSE_TYPES = ['一室一厅', '两室一厅', '两室两厅', '三室一厅', '三室两厅', '四室两厅', '复式', '别墅', '商铺', '办公空间']
const STAGES = ['待量房', '已量房', '已出方案', '已报价', '待签约', '施工中', '已完工', '已验收']

/** 归属人默认值：当前登录人（后端在 ownerId 为空时也兜底成登录人，两边口径一致） */
const defaultOwnerId = () => userStore.getUser?.id

const formData = ref<any>({
  id: undefined,
  deptId: undefined,
  ownerId: defaultOwnerId(),
  channelId: undefined,
  name: '',
  companyName: '',
  projectName: '',
  phone: '',
  address: '',
  status: 1,
  level: undefined,
  areaSize: undefined,
  houseType: undefined,
  stage: '待量房',
  demand: '',
  remark: '',
  nextFollowTime: undefined,
  lostReason: undefined,
  lostNote: undefined,
  lostTime: undefined,
  priceLevelId: undefined
})

const rules = reactive({
  name: [{ required: true, message: '客户姓名不能为空', trigger: 'blur' }],
  deptId: [{ required: true, message: '必须选择所属门店', trigger: 'change' }],
  phone: [
    {
      pattern: /^1[3-9]\d{9}$/,
      message: '手机号格式不正确',
      trigger: 'blur'
    }
  ]
})

/** 打开弹窗 */
const open = async (type: string, id?: number | string) => {
  dialogVisible.value = true
  formType.value = type
  resetForm()
  // el-dialog 的内容是「打开后才渲染」的，刚置 true 时子组件 ref 还是空的。
  // 不等这一拍，扩展字段区块第一次打开永远不初始化（字段拉不到 = 整块不显示）。
  await nextTick()
  // 部门 / 业务员下拉：只在首次打开时拉，避免每次弹窗都打两个接口
  if (deptList.value.length === 0) {
    deptList.value = await getSimpleDeptList()
  }
  if (userOptions.value.length === 0) {
    userOptions.value = (await getSimpleUserList().catch(() => [])) || []
  }
  // 价格等级是客户挂靠取价链第二环的唯一入口；没权限时降级成空下拉，不挡住建客户
  // （先看权限再发请求：否则没有产品查询权限的角色每次打开都会吃一个 403 弹窗）
  if (canQueryPriceLevel && priceLevelList.value.length === 0) {
    priceLevelList.value = (await getPriceLevelSimpleList().catch(() => [])) || []
  }
  // 渠道候选：接口失败降级成空下拉，不挡住建客户
  if (channelList.value.length === 0) {
    channelList.value = (await getCustomerChannelList({ onlyEnabled: true }).catch(() => [])) || []
  }
  if (id) {
    formLoading.value = true
    try {
      formData.value = await getCustomer(id)
      // 扩展字段值是详情接口带的 fieldValues（key = 字段编码），单独回填
      await fieldValuesRef.value?.init(formData.value.fieldValues)
    } finally {
      formLoading.value = false
    }
  } else {
    // 新增时也要 init 一次：字段定义是按需加载的，不 init 就永远是空区块
    await fieldValuesRef.value?.init()
  }
}
defineExpose({ open })

/** 提交 */
const submitForm = async () => {
  const elForm = unref(formRef)
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  // 扩展字段的必填校验单独做：它们不是 el-form-item 的 prop 规则（字段是动态的，
  // 规则没法在 setup 时写死），由子组件按自己的定义表判断
  if (fieldValuesRef.value && !fieldValuesRef.value.validate()) {
    return
  }
  formLoading.value = true
  try {
    const data: any = { ...formData.value, fieldValues: fieldValuesRef.value?.getValues() }
    // 非流失状态不带丢单字段：后端在状态由 4 改走时也会清空 lost 字段，
    // 前端先剥离可避免把旧的丢单原因写回其他状态的客户
    if (Number(data.status) !== 4) {
      delete data.lostReason
      delete data.lostNote
      delete data.lostTime
    }
    if (formType.value === 'create') {
      await createCustomer(data)
      message.success('客户创建成功')
    } else {
      await updateCustomer(data)
      message.success('客户更新成功')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}

const formRef = ref()
const resetForm = () => {
  // 先清校验态，再整体换 model：反过来的话 resetFields 会把归属人重置成
  // 表单挂载时的初始值（undefined），默认当前登录人就丢了
  formRef.value?.resetFields()
  fieldValuesRef.value?.reset()
  formData.value = {
    id: undefined,
    deptId: undefined,
    ownerId: defaultOwnerId(),
    name: '',
    companyName: '',
    projectName: '',
    phone: '',
    address: '',
    status: 1,
    level: undefined,
    areaSize: undefined,
    houseType: undefined,
    stage: '待量房',
    demand: '',
    remark: '',
    nextFollowTime: undefined,
    lostReason: undefined,
    lostNote: undefined,
    lostTime: undefined,
    priceLevelId: undefined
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

:deep(.el-dialog__body) {
  padding-top: 8px;
  max-height: 68vh;
  overflow-y: auto;
}
</style>
