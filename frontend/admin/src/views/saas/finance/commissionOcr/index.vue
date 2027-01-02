<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="commission-ocr-page">
    <ContentWrap>
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <el-tab-pane label="提成规则" name="rule">
          <div class="toolbar">
            <el-button type="primary" @click="openRuleForm()"><Icon icon="ep:plus" class="mr-5px" /> 新增规则</el-button>
            <el-button @click="loadRules">刷新</el-button>
          </div>
          <el-table v-loading="ruleLoading" :data="rules" class="mt-15px" row-key="id">
            <el-table-column prop="name" label="规则名称" min-width="160" />
            <el-table-column label="提成比例" width="110">
              <template #default="{ row }">{{ row.rate }}%</template>
            </el-table-column>
            <el-table-column label="合同额区间" min-width="180">
              <template #default="{ row }">
                {{ row.minAmount ?? '不限' }} ~ {{ row.maxAmount ?? '不限' }}
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openRuleForm(row)">编辑</el-button>
                <el-button link type="danger" @click="handleDeleteRule(row)">删除</el-button>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="提成结算" name="settlement">
          <el-form :inline="true" :model="calcForm" label-width="88px">
            <el-form-item label="提成规则">
              <el-select v-model="calcForm.ruleId" placeholder="默认启用规则" clearable class="!w-200px">
                <el-option v-for="r in rules.filter(x => x.status === 1)" :key="r.id" :label="`${r.name}（${r.rate}%）`" :value="r.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="签单时间">
              <el-date-picker
                v-model="settleRange"
                type="datetimerange"
                value-format="YYYY-MM-DD HH:mm:ss"
                start-placeholder="开始时间"
                end-placeholder="结束时间"
                class="!w-360px"
              />
            </el-form-item>
            <el-form-item>
              <el-button @click="handlePreview">预览</el-button>
              <el-button type="primary" @click="handleCreateSettlement">生成结算单</el-button>
            </el-form-item>
          </el-form>
          <el-alert v-if="preview" :closable="false" type="info" class="mt-10px">
            <template #title>
              规则：{{ preview.ruleName }}（{{ preview.rate }}%） · 可结算 {{ preview.items?.length || 0 }} 笔 · 合同额合计 {{ preview.totalBase }} 元 · 提成合计 {{ preview.totalCommission }} 元 · 已跳过 {{ preview.skippedCount || 0 }} 笔
            </template>
          </el-alert>
          <el-table v-if="preview" :data="preview.items || []" class="mt-10px" row-key="bizId">
            <el-table-column prop="bizNo" label="合同编号" min-width="150" />
            <el-table-column prop="customerName" label="客户" min-width="130" />
            <el-table-column prop="remark" label="合同标题" min-width="160" show-overflow-tooltip />
            <el-table-column prop="baseAmount" label="合同额" width="110" />
            <el-table-column prop="rate" label="比例(%)" width="90" />
            <el-table-column prop="commissionAmount" label="提成金额" width="110" />
            <el-table-column prop="bizTime" label="签署时间" min-width="160" />

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>

          <div class="toolbar mt-20px">
            <el-select v-model="settleQuery.status" placeholder="全部状态" clearable class="!w-140px" @change="loadSettlements">
              <el-option label="草稿" :value="0" />
              <el-option label="已确认" :value="1" />
            </el-select>
            <el-input v-model="settleQuery.keyword" placeholder="结算批次号" clearable class="!w-200px" @keyup.enter="loadSettlements" />
            <el-button @click="loadSettlements">查询</el-button>
          </div>
          <el-table v-loading="settleLoading" :data="settlements" class="mt-15px" row-key="id">
            <el-table-column prop="batchNo" label="结算批次" min-width="180" />
            <el-table-column prop="ruleName" label="规则" min-width="130" />
            <el-table-column prop="itemCount" label="笔数" width="70" />
            <el-table-column prop="totalBase" label="合同额合计" width="120" />
            <el-table-column prop="totalCommission" label="提成合计" width="110" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'warning'">{{ row.status === 1 ? '已确认' : '草稿' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="创建时间" min-width="160" />
            <el-table-column label="操作" width="210" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openSettlement(row)">明细</el-button>
                <el-button v-if="row.status === 0" link type="success" @click="handleConfirmSettlement(row)">确认</el-button>
                <el-button v-if="row.status === 0" link type="danger" @click="handleDeleteSettlement(row)">删除</el-button>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="票据 OCR" name="ocr">
          <el-form :inline="true" :model="ocrForm" label-width="82px">
            <el-form-item label="文件地址">
              <el-input v-model="ocrForm.fileUrl" placeholder="票据图片或 PDF 的 https 地址" class="!w-360px" />
            </el-form-item>
            <el-form-item label="票据类型">
              <el-select v-model="ocrForm.sourceType" class="!w-110px">
                <el-option label="发票" :value="1" />
                <el-option label="收据" :value="2" />
              </el-select>
            </el-form-item>
            <el-form-item label="收支类型">
              <el-select v-model="ocrForm.bizType" class="!w-110px">
                <el-option label="支出" :value="2" />
                <el-option label="收入" :value="1" />
              </el-select>
            </el-form-item>
            <el-form-item label="入账部门">
              <el-select v-model="ocrForm.deptId" placeholder="选择入账部门" class="!w-180px">
                <el-option v-for="d in depts" :key="d.id" :label="d.name" :value="d.id" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="ocrSubmitting" @click="handleRecognize">提交识别</el-button>
              <el-button @click="loadOcr">刷新</el-button>
            </el-form-item>
          </el-form>
          <el-table v-loading="ocrLoading" :data="ocrList" class="mt-15px" row-key="id">
            <el-table-column prop="invoiceNo" label="票据号" min-width="130" />
            <el-table-column label="票据类型" width="90">
              <template #default="{ row }">{{ row.sourceType === 1 ? '发票' : '收据' }}</template>
            </el-table-column>
            <el-table-column label="金额" width="100">
              <template #default="{ row }">{{ row.totalAmount ?? '-' }}</template>
            </el-table-column>
            <el-table-column label="识别状态" width="150">
              <template #default="{ row }">
                <el-tag :type="row.ocrStatus === 1 ? 'success' : row.ocrStatus === 2 ? 'info' : 'warning'">
                  {{ row.ocrStatus === 1 ? '已识别' : row.ocrStatus === 2 ? '待人工录入' : '识别中' }}
                </el-tag>
                <div v-if="row.errorMsg" class="error-tip">{{ row.errorMsg }}</div>
              </template>
            </el-table-column>
            <el-table-column label="入账状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.confirmStatus === 1 ? 'success' : 'info'">{{ row.confirmStatus === 1 ? '已入账' : '待确认' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="fileUrl" label="文件" min-width="180" show-overflow-tooltip />
            <el-table-column label="操作" width="190" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openOcrEdit(row)">校正</el-button>
                <el-button v-if="row.confirmStatus === 0" link type="success" @click="handleConfirmOcr(row)">确认入账</el-button>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </ContentWrap>

    <el-dialog v-model="ruleDialog" title="提成规则" width="560px">
      <el-form :model="ruleForm" label-width="100px">
        <el-form-item label="规则名称"><el-input v-model="ruleForm.name" /></el-form-item>
        <el-form-item label="提成比例(%)"><el-input-number v-model="ruleForm.rate" :min="0" :max="100" :precision="2" /></el-form-item>
        <el-form-item label="最小合同额"><el-input-number v-model="ruleForm.minAmount" :min="0" :precision="2" :controls="false" /></el-form-item>
        <el-form-item label="最大合同额"><el-input-number v-model="ruleForm.maxAmount" :min="0" :precision="2" :controls="false" /></el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="ruleForm.status" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="ruleForm.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleDialog = false">取消</el-button>
        <el-button type="primary" @click="submitRule">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="settleDetailDialog" title="结算明细" width="860px">
      <el-descriptions v-if="settleDetail" :column="3" border>
        <el-descriptions-item label="结算批次">{{ settleDetail.settlement?.batchNo }}</el-descriptions-item>
        <el-descriptions-item label="规则">{{ settleDetail.settlement?.ruleName }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ settleDetail.settlement?.status === 1 ? '已确认' : '草稿' }}</el-descriptions-item>
        <el-descriptions-item label="合同额合计">{{ settleDetail.settlement?.totalBase }}</el-descriptions-item>
        <el-descriptions-item label="提成合计">{{ settleDetail.settlement?.totalCommission }}</el-descriptions-item>
        <el-descriptions-item label="笔数">{{ settleDetail.settlement?.itemCount }}</el-descriptions-item>
      </el-descriptions>
      <el-table :data="settleDetail?.items || []" class="mt-15px" row-key="id">
        <el-table-column prop="bizNo" label="合同编号" min-width="140" />
        <el-table-column prop="customerName" label="客户" min-width="120" />
        <el-table-column prop="baseAmount" label="合同额" width="100" />
        <el-table-column prop="rate" label="比例(%)" width="80" />
        <el-table-column prop="commissionAmount" label="提成金额" width="100" />
        <el-table-column prop="bizTime" label="签署时间" min-width="150" />

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </el-dialog>

    <el-dialog v-model="ocrDialog" title="票据校正" width="520px">
      <el-form :model="ocrEdit" label-width="90px">
        <el-form-item label="票据号"><el-input v-model="ocrEdit.invoiceNo" /></el-form-item>
        <el-form-item label="价税合计"><el-input-number v-model="ocrEdit.totalAmount" :min="0" :precision="2" :controls="false" /></el-form-item>
        <el-form-item label="税额"><el-input-number v-model="ocrEdit.taxAmount" :min="0" :precision="2" :controls="false" /></el-form-item>
        <el-form-item label="收支类型">
          <el-select v-model="ocrEdit.bizType">
            <el-option label="支出" :value="2" />
            <el-option label="收入" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="ocrEdit.remark" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ocrDialog = false">取消</el-button>
        <el-button type="primary" @click="submitOcrEdit">保存校正</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { getSimpleDeptList } from '@/api/system/dept'
import {
  confirmOcr,
  confirmSettlement,
  createSettlement,
  deleteRule,
  deleteSettlement,
  getOcrPage,
  getRuleList,
  getSettlement,
  getSettlementPage,
  previewCommission,
  recognizeOcr,
  saveRule,
  updateOcr
} from '@/api/saas/finance/commissionOcr'

defineOptions({ name: 'SaasFinanceCommissionOcr' })

const message = useMessage()
const activeTab = ref('rule')

const rules = ref<any[]>([])
const ruleLoading = ref(false)
const ruleDialog = ref(false)
const ruleForm = reactive<any>({ id: undefined, name: '', rate: 5, minAmount: undefined, maxAmount: undefined, status: 1, remark: '' })

const calcForm = reactive<any>({ ruleId: undefined })
const settleRange = ref<string[]>([])
const preview = ref<any>(null)
const settleQuery = reactive<any>({ status: undefined, keyword: '' })
const settlements = ref<any[]>([])
const settleLoading = ref(false)
const settleDetailDialog = ref(false)
const settleDetail = ref<any>(null)

const depts = ref<any[]>([])
const ocrForm = reactive<any>({ fileUrl: '', sourceType: 1, bizType: 2, deptId: undefined })
const ocrList = ref<any[]>([])
const ocrLoading = ref(false)
const ocrSubmitting = ref(false)
const ocrDialog = ref(false)
const ocrEdit = reactive<any>({})

const loadRules = async () => {
  ruleLoading.value = true
  try { rules.value = (await getRuleList()) || [] } finally { ruleLoading.value = false }
}

const openRuleForm = (row?: any) => {
  Object.assign(ruleForm, { id: undefined, name: '', rate: 5, minAmount: undefined, maxAmount: undefined, status: 1, remark: '' }, row || {})
  ruleDialog.value = true
}

const submitRule = async () => {
  if (!ruleForm.name?.trim()) { message.warning('请填写规则名称'); return }
  await saveRule(ruleForm)
  message.success('规则已保存')
  ruleDialog.value = false
  await loadRules()
}

const handleDeleteRule = async (row: any) => {
  await message.delConfirm(`确认删除提成规则「${row.name}」？`)
  await deleteRule(row.id)
  message.success('已删除')
  await loadRules()
}

const handlePreview = async () => {
  if (!settleRange.value || settleRange.value.length !== 2) { message.warning('请选择签单时间范围'); return }
  const params: any = { ruleId: calcForm.ruleId, beginTime: settleRange.value[0], endTime: settleRange.value[1] }
  preview.value = await previewCommission(params)
}

const handleCreateSettlement = async () => {
  if (!settleRange.value || settleRange.value.length !== 2) { message.warning('请选择签单时间范围'); return }
  await createSettlement({ ruleId: calcForm.ruleId, beginTime: settleRange.value[0], endTime: settleRange.value[1] })
  message.success('结算单已生成')
  preview.value = null
  await Promise.all([loadSettlements(), loadRules()])
}

const loadSettlements = async () => {
  settleLoading.value = true
  try {
    const res: any = await getSettlementPage({ pageNo: 1, pageSize: 50, ...settleQuery })
    settlements.value = res?.list || []
  } finally { settleLoading.value = false }
}

const openSettlement = async (row: any) => {
  settleDetail.value = await getSettlement(row.id)
  settleDetailDialog.value = true
}

const handleConfirmSettlement = async (row: any) => {
  await message.confirm(`确认提成结算单「${row.batchNo}」？确认后不能删除。`)
  await confirmSettlement(row.id)
  message.success('已确认')
  await loadSettlements()
}

const handleDeleteSettlement = async (row: any) => {
  await message.delConfirm(`确认删除草稿结算单「${row.batchNo}」？`)
  await deleteSettlement(row.id)
  message.success('已删除')
  await loadSettlements()
}

const loadOcr = async () => {
  ocrLoading.value = true
  try {
    const res: any = await getOcrPage({ pageNo: 1, pageSize: 50 })
    ocrList.value = res?.list || []
  } finally { ocrLoading.value = false }
}

const handleRecognize = async () => {
  if (!ocrForm.fileUrl?.trim()) { message.warning('请填写票据文件地址'); return }
  ocrSubmitting.value = true
  try {
    const id = await recognizeOcr({ ...ocrForm })
    const listRes: any = await getOcrPage({ pageNo: 1, pageSize: 50 })
    const row = (listRes?.list || []).find((x: any) => String(x.id) === String(id))
    if (row?.ocrStatus === 2) message.warning(row.errorMsg || 'OCR 不可用，已创建待人工录入记录')
    else message.success('识别完成，请核对后确认入账')
    ocrForm.fileUrl = ''
    await loadOcr()
  } finally { ocrSubmitting.value = false }
}

const openOcrEdit = (row: any) => {
  Object.assign(ocrEdit, {
    id: row.id,
    invoiceNo: row.invoiceNo || '',
    totalAmount: row.totalAmount ? Number(row.totalAmount) : undefined,
    taxAmount: row.taxAmount ? Number(row.taxAmount) : undefined,
    bizType: row.bizType || 2,
    remark: row.remark || ''
  })
  ocrDialog.value = true
}

const submitOcrEdit = async () => {
  if (!ocrEdit.totalAmount || ocrEdit.totalAmount <= 0) { message.warning('请填写大于 0 的票据金额'); return }
  await updateOcr({ ...ocrEdit })
  message.success('校正已保存')
  ocrDialog.value = false
  await loadOcr()
}

const handleConfirmOcr = async (row: any) => {
  await message.confirm(`确认将票据「${row.invoiceNo || row.id}」入账并生成收支凭证？`)
  await confirmOcr(row.id, { bizType: row.bizType, deptId: row.deptId || ocrForm.deptId, payTime: formatDate(new Date()) })
  message.success('已确认入账')
  await loadOcr()
}

const handleTabChange = (name: string) => {
  if (name === 'settlement') loadSettlements()
  if (name === 'ocr') loadOcr()
}

onMounted(async () => {
  await loadRules()
  try {
    depts.value = (await getSimpleDeptList()) || []
    if (depts.value.length && !ocrForm.deptId) ocrForm.deptId = depts.value[0].id
  } catch { depts.value = [] }
  const today = new Date()
  const start = new Date(today.getFullYear(), today.getMonth() - 1, today.getDate())
  const pad = (n: number) => String(n).padStart(2, '0')
  const fmt = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} 00:00:00`
  const fmtEnd = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} 23:59:59`
  settleRange.value = [fmt(start), fmtEnd(today)]
  await loadSettlements()
})
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.error-tip { color: var(--color-palette-c45656); font-size: 12px; line-height: 1.4; margin-top: 4px; }
</style>
