<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="doc-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" ref="queryFormRef" :inline="true" label-width="82px">
        <el-form-item label="派工单号" prop="dispatchNo">
          <el-input
            v-model="queryParams.dispatchNo"
            placeholder="PGyyyyMMdd"
            clearable
            class="!w-170px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目" prop="projectId">
          <el-select v-model="queryParams.projectId" placeholder="全部项目" clearable filterable class="!w-200px">
            <el-option v-for="p in projectList" :key="p.id" :label="p.name" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in DISPATCH_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm('create')" v-hasPermi="['saas:project:dispatch:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建派工单
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 张派工单
          <span class="sub-hint">同一项目同一阶段只能有一张未作废派工单；结算后工费冻结</span>
        </div>
        <el-button
          type="primary"
          plain
          :disabled="selectedIds.length === 0"
          :loading="batchSubmitting"
          @click="handleBatchSubmitToWanshifu"
          v-hasPermi="['saas:project:dispatch:update']"
        >
          批量派万师傅{{ selectedIds.length ? `（${selectedIds.length}）` : '' }}
        </el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="list"
        class="saas-table"
        row-key="id"
        @selection-change="handleSelectionChange"
      >
        <!-- 只能选「还没派过、状态还没走完」的单，避免误选已完成的 -->
        <el-table-column type="selection" width="46" :selectable="canSelectForBatch" />
        <el-table-column label="派工单" min-width="170">
          <template #default="{ row }">
            <div class="cell-main">{{ row.dispatchNo }}</div>
            <div class="cell-sub">
              {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="项目 / 阶段" min-width="180">
          <template #default="{ row }">
            <div class="cell-main">{{ row.projectName || '项目 #' + row.projectId }}</div>
            <div class="cell-sub">{{ row.stageName || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="施工人员" width="140">
          <template #default="{ row }">
            <div class="cell-main">{{ row.workerName || '未派单' }}</div>
            <div class="cell-sub">
              {{ row.workerPhone || '—' }}
              <span v-if="row.workerTypeLabel"> · {{ row.workerTypeLabel }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="工期" width="160">
          <template #default="{ row }">
            <div class="cell-sub">计划 {{ row.planStartDate || '—' }} ~ {{ row.planEndDate || '—' }}</div>
            <div class="cell-sub">实际 {{ row.actualStartDate || '—' }} ~ {{ row.actualEndDate || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="工费" width="100" align="right">
          <template #default="{ row }">
            <span class="num">{{ money(row.laborFee) }}</span>
          </template>
        </el-table-column>
        <!-- 来源：自有 / 万师傅。第三方单要能看到同步状态和失败原因 -->
        <el-table-column label="来源" width="110" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.source === 2" type="warning" effect="plain" size="small">万师傅</el-tag>
            <span v-else class="cell-sub">自有</span>
            <div
              v-if="row.thirdStatus"
              class="cell-sub"
              :title="row.thirdErrorMsg || `万师傅状态：${row.thirdStatus}`"
            >
              {{ row.thirdStatus === 'submitting' ? '待确认' : row.thirdStatus }}
            </div>
            <div
              v-if="row.thirdErrorMsg"
              class="cell-sub text-[11px]"
              style="color: var(--el-color-danger)"
              :title="row.thirdErrorMsg"
            >
              派单失败
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" effect="light" round>
              {{ row.statusLabel || DISPATCH_STATUS[row.status]?.label || '—' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="236" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openForm('view', row.id)">详情</el-button>
            <el-button
              v-if="!row.thirdOrderNo && row.thirdStatus !== 'submitting' && row.status <= 2"
              link
              type="success"
              @click="handleSubmitToWanshifu(row)"
              v-hasPermi="['saas:project:dispatch:update']"
            >
              派万师傅
            </el-button>
            <el-button
              v-if="row.status <= 4"
              link
              type="primary"
              @click="openForm('edit', row.id)"
              v-hasPermi="['saas:project:dispatch:update']"
            >
              编辑
            </el-button>
            <el-button
              v-if="row.status <= 3"
              link
              type="danger"
              @click="handleCancel(row)"
              v-hasPermi="['saas:project:dispatch:cancel']"
            >
              作废
            </el-button>
            <!-- 关平台单：只有已关联万师傅订单、且还没完工的单才需要 -->
            <el-button
              v-if="row.thirdOrderNo && row.status <= 4"
              link
              type="warning"
              @click="handleCancelWanshifu(row)"
              v-hasPermi="['saas:project:dispatch:update']"
            >
              关平台单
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

    <DispatchForm ref="formRef" :project-list="projectList" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  DISPATCH_STATUS,
  getDispatchPage,
  cancelDispatch,
  getProjectPage,
  submitDispatchToWanshifu,
  cancelWanshifuOrder,
  batchSubmitToWanshifu,
  type DispatchVO
} from '@/api/saas/project'
import DispatchForm from './DispatchForm.vue'

defineOptions({ name: 'SaasProjectDispatch' })

useTitle('项目派工单')

const message = useMessage()
const route = useRoute()

const loading = ref(true)
const list = ref<DispatchVO[]>([])
const total = ref(0)
const queryFormRef = ref()
const formRef = ref()
const projectList = ref<any[]>([])

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  dispatchNo: undefined as string | undefined,
  projectId: undefined as string | undefined,
  status: undefined as number | undefined
})

const statusTag = (status: number) => DISPATCH_STATUS[status]?.type || 'info'

/**
 * 把派工单提交到万师傅。
 *
 * 提交成功只代表万师傅"接收了"，不是下单成功——结果靠回调通知，
 * 所以提示文案写「等待确认」而不是「已派单」。
 */
/**
 * 关闭万师傅订单。
 *
 * 用 prompt 收原因而不是 confirm：万师傅的关单原因会记录在对方系统里，
 * 写清楚对后续对账/纠纷有用（比如"客户取消"和"改期"处理方式完全不同）。
 */
const handleCancelWanshifu = async (row: DispatchVO) => {
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt(
      '关闭后万师傅不再派师傅上门，不可恢复。请填写原因：',
      '关闭万师傅订单',
      {
        inputPlaceholder: '如：客户取消 / 改期 / 客户自行安装',
        inputValidator: (v: string) => (v && v.trim() ? true : '请填写关闭原因'),
        type: 'warning',
        confirmButtonText: '确认关闭',
        cancelButtonText: '取消'
      }
    )
    reason = value.trim()
  } catch {
    return
  }
  try {
    await cancelWanshifuOrder(row.id, reason)
    ElMessage.success('关单请求已提交，等平台确认')
    await getList()
  } catch (e: any) {
    ElMessage.error(e?.message || e?.msg || '关单失败')
  }
}

/** 批量派单：只允许勾选还没派过第三方的单 */
const selectedIds = ref<number[]>([])
const batchSubmitting = ref(false)

const canSelectForBatch = (row: DispatchVO) =>
  !row.thirdOrderNo && row.thirdStatus !== 'submitting' && row.status <= 2

const handleSelectionChange = (rows: DispatchVO[]) => {
  selectedIds.value = rows.map((r) => r.id)
}

/**
 * 批量派给万师傅。
 *
 * 后端逐条提交并返回每条的成败，所以既不假设全部成功、也不假设全部失败，
 * 按实际返回汇总，让用户清楚哪几条没出去。
 */
const handleBatchSubmitToWanshifu = async () => {
  if (selectedIds.value.length === 0) return
  try {
    await ElMessageBox.confirm(
      `确认把选中的 ${selectedIds.value.length} 张派工单提交到万师傅？\n提交后需等平台确认，状态会先变成「待确认」。`,
      '批量派单',
      { type: 'warning', confirmButtonText: '确认提交', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  batchSubmitting.value = true
  try {
    const result: Record<string, string> = await batchSubmitToWanshifu(selectedIds.value)
    const entries = Object.entries(result || {})
    const okCount = entries.filter(([, v]) => v === '已提交').length
    const failList = entries.filter(([, v]) => v !== '已提交')
    if (failList.length === 0) {
      ElMessage.success(`${okCount} 张已全部提交，等待平台确认`)
    } else {
      ElMessage.warning(`${okCount} 张提交成功，${failList.length} 张失败：${failList[0][1]}`)
    }
    selectedIds.value = []
    await getList()
  } catch (e: any) {
    ElMessage.error(e?.message || e?.msg || '批量提交失败')
  } finally {
    batchSubmitting.value = false
  }
}

const handleSubmitToWanshifu = async (row: DispatchVO) => {
  try {
    await ElMessageBox.confirm(
      `确认把【${row.dispatchNo}】提交到万师傅平台？\n提交后需等平台确认，状态会先变成「待确认」。`,
      '派单到万师傅',
      { type: 'warning', confirmButtonText: '确认提交', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await submitDispatchToWanshifu(row.id)
    ElMessage.success('已提交，等待万师傅确认')
    await getList()
  } catch (e: any) {
    ElMessage.error(e?.message || e?.msg || '提交失败')
  }
}
const money = (value?: number) => (value == null ? '0.00' : Number(value).toFixed(2))

const getList = async () => {
  loading.value = true
  try {
    const data = await getDispatchPage(queryParams)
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
  queryParams.dispatchNo = undefined
  queryParams.projectId = undefined
  queryParams.status = undefined
  handleQuery()
}

const openForm = (mode: 'create' | 'edit' | 'view', id?: number) => {
  formRef.value?.open(mode, id)
}

const handleCancel = async (row: DispatchVO) => {
  await message.delConfirm(`作废派工单「${row.dispatchNo}」？作废后该阶段可以重新派工，原单保留可查。`)
  await cancelDispatch(row.id, '手工作废')
  message.success('已作废')
  await getList()
}

onMounted(async () => {
  // 从项目列表「单据 → 派工单」跳过来时带 projectId，直接按项目过滤
  // 雪花 id 是 19 位，超过 JS 安全整数，必须原样透传字符串，不能 Number()
  const pid = route.query.projectId == null ? undefined : String(route.query.projectId)
  if (pid) queryParams.projectId = pid
  await getList()
  const page = await getProjectPage({ pageNo: 1, pageSize: 100 })
  projectList.value = page?.list || []
})
</script>

<style lang="scss" scoped>
.doc-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.left-hint {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  b {
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }
}

.sub-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary);
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.num {
  font-variant-numeric: tabular-nums;
}
</style>
