<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="tpl-page">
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
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        </el-form-item>
      </el-form>
      <div class="tip-row">
        <Icon icon="ep:info-filled" class="mr-4px" />
        模板是「配了什么」的标准包：套用时只继承房间与产品清单，户型图与点位坐标不会带过来。
        新增模板请到<el-link type="primary" :underline="false" @click="goPlanList">方案列表</el-link>的行操作里点「另存为模板」。
      </div>
    </ContentWrap>

    <div v-loading="loading" class="tpl-wrap">
      <el-empty v-if="!loading && list.length === 0" description="还没有方案模板" />
      <div class="tpl-grid">
        <div v-for="t in list" :key="t.id" class="tpl-card">
          <div class="tpl-head">
            <div class="tpl-name" :title="t.name">{{ t.name }}</div>
            <el-tag size="small" type="info" effect="plain">模板</el-tag>
          </div>
          <div class="tpl-desc">{{ t.description || '暂无说明' }}</div>
          <div class="tpl-meta">
            <span class="meta-item"><Icon icon="ep:house" /> {{ t.roomCount || 0 }} 个房间</span>
            <span class="meta-item"><Icon icon="ep:box" /> {{ t.productCount || 0 }} 种产品</span>
          </div>
          <div class="tpl-amount">
            ¥{{ fmt(t.finalAmount) }}
            <span class="tpl-amount-sub">原价 ¥{{ fmt(t.totalAmount) }}</span>
          </div>
          <div class="tpl-foot">
            <span class="tpl-time">{{ formatDate(t.createTime, 'YYYY-MM-DD') }}</span>
            <div>
              <el-button link type="primary" @click="openApply(t)" v-hasPermi="['saas:plan:create']">
                套用
              </el-button>
              <el-button link type="danger" @click="handleDelete(t)" v-hasPermi="['saas:plan:delete']">
                删除
              </el-button>
            </div>
          </div>
        </div>
      </div>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </div>

    <!-- 套用模板：选客户 + 起名字，确定后建一份新方案 -->
    <el-dialog v-model="applyVisible" title="套用模板" width="560px" append-to-body>
      <el-form :model="applyForm" label-width="92px">
        <el-form-item label="模板">
          <span class="apply-tpl-name">{{ applyForm.templateName }}</span>
        </el-form-item>
        <el-form-item label="客户" required>
          <el-select
            v-model="applyForm.customerId"
            placeholder="输入姓名或手机号搜索"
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
              :label="`${c.name}${c.projectName ? ' · ' + c.projectName : ''}`"
              :value="c.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="方案名称" required>
          <el-input v-model="applyForm.name" placeholder="例如：大锅小区 3-1802 全屋智能方案" />
        </el-form-item>
        <el-form-item label="项目名称">
          <el-input v-model="applyForm.projectName" placeholder="小区 / 楼盘" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="applyVisible = false">取消</el-button>
        <el-button type="primary" :loading="applying" @click="handleApply">确定套用</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { getTemplatePage, applyTemplate, deleteTemplate, type PlanTemplateVO } from '@/api/saas/plan/template'
import { getCustomerPage } from '@/api/saas/customer'

defineOptions({ name: 'SaasPlanTemplate' })

const message = useMessage()
const router = useRouter()

const loading = ref(true)
const list = ref<PlanTemplateVO[]>([])
const total = ref(0)

const queryParams = reactive({ pageNo: 1, pageSize: 12, name: undefined as string | undefined })

const applyVisible = ref(false)
const applying = ref(false)
const customerLoading = ref(false)
const customerOptions = ref<any[]>([])
const applyForm = reactive({
  templateId: '',
  templateName: '',
  customerId: undefined as string | undefined,
  name: '',
  projectName: ''
})

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const getList = async () => {
  loading.value = true
  try {
    const d = await getTemplatePage(queryParams)
    list.value = d.list || []
    total.value = d.total || 0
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
  handleQuery()
}

const goPlanList = () => {
  router.push({ path: '/plan/plan' })
}

const searchCustomer = async (kw: string) => {
  customerLoading.value = true
  try {
    // 纯数字按手机号查：后端 name 走模糊匹配，输手机号永远查不到人
    const k = (kw || '').trim()
    const d = await getCustomerPage({
      pageNo: 1,
      pageSize: 20,
      ...(/^\d{6,}$/.test(k) ? { phone: k } : { name: k || undefined })
    })
    customerOptions.value = d.list || []
  } finally {
    customerLoading.value = false
  }
}

const onCustomerChange = (id: string) => {
  const c = customerOptions.value.find((x) => x.id === id)
  // 只在用户还没自己填的时候补默认名，别覆盖手工输入
  if (c && !applyForm.projectName) applyForm.projectName = c.projectName || ''
  if (c && !applyForm.name) applyForm.name = (c.projectName || c.name) + ' 智能方案'
}

const openApply = async (t: PlanTemplateVO) => {
  applyForm.templateId = t.id
  applyForm.templateName = t.name
  applyForm.customerId = undefined
  applyForm.name = ''
  applyForm.projectName = ''
  applyVisible.value = true
  await searchCustomer('')
}

const handleApply = async () => {
  const customerId = applyForm.customerId
  const name = (applyForm.name || '').trim()
  if (!customerId) {
    message.warning('请先选择客户')
    return
  }
  if (!name) {
    message.warning('请填写方案名称')
    return
  }
  applying.value = true
  try {
    const newId = await applyTemplate({
      templateId: applyForm.templateId,
      customerId,
      name,
      projectName: applyForm.projectName || undefined
    })
    message.success('已按模板生成新方案')
    applyVisible.value = false
    // 直接跳到方案列表，新方案就在最上面（列表按 id 倒序）
    router.push({ path: '/plan/plan', query: { highlight: String(newId) } })
  } finally {
    applying.value = false
  }
}

const handleDelete = async (t: PlanTemplateVO) => {
  await message.delConfirm(`确定删除模板「${t.name}」吗？模板的房间与产品清单会一并删除。`)
  await deleteTemplate(t.id)
  message.success('删除成功')
  await getList()
}

onMounted(() => {
  getList()
})
</script>

<style lang="scss" scoped>
.tpl-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.tip-row {
  display: flex;
  align-items: center;
  margin-top: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.tpl-wrap {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.tpl-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}

.tpl-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px;
  background: var(--bg-card, var(--color-palette-ffffff));
  border: 1px solid var(--border-color, var(--color-palette-ebeef5));
  border-radius: 8px;
  transition: box-shadow 0.2s;

  &:hover {
    box-shadow: 0 6px 18px rgb(33 87 172 / 12%);
  }
}

.tpl-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.tpl-name {
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tpl-desc {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  min-height: 18px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tpl-meta {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.meta-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.tpl-amount {
  font-size: 18px;
  font-weight: 600;
  color: var(--accent-text);

  .tpl-amount-sub {
    margin-left: 8px;
    font-size: 12px;
    font-weight: 400;
    color: var(--text-secondary);
    text-decoration: line-through;
  }
}

.tpl-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 8px;
  border-top: 1px dashed var(--border-color, var(--color-palette-ebeef5));
}

.tpl-time {
  font-size: 12px;
  color: var(--text-secondary);
}

.apply-tpl-name {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}
</style>
