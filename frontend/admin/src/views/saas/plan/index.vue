<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="plan-page">
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="方案名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="请输入方案名称"
            clearable
            class="!w-210px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="方案编号" prop="planNo">
          <el-input
            v-model="queryParams.planNo"
            placeholder="请输入方案编号"
            clearable
            class="!w-170px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="项目名称" prop="projectName">
          <el-input
            v-model="queryParams.projectName"
            placeholder="请输入项目名称"
            clearable
            class="!w-190px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in PLAN_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openEditor()" v-hasPermi="['saas:plan:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建方案
          </el-button>
          <!--
            两种视图看的是同一批方案，但回答的问题不同：
              卡片 = 交付视角（图传了没 / 点位布了没 / 设备绑了没 / 链接发出去没）
              表格 = 财务视角（金额 / 折扣 / 毛利 / 毛利率）
            所以不合并成一列，而是让人自己选。默认交付 ——
            进方案列表的人绝大多数是去干活的，不是来核毛利的。
          -->
          <el-radio-group v-model="viewMode" class="ml-10px">
            <el-radio-button value="card">
              <Icon icon="ep:grid" class="mr-3px" />交付
            </el-radio-button>
            <el-radio-button value="table">
              <Icon icon="ep:list" class="mr-3px" />财务
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <!-- 交付视图：卡片，一眼看出每套方案卡在哪一步 -->
    <ContentWrap v-if="viewMode === 'card'">
      <PlanCardList
        ref="cardRef"
        :params="queryParams"
        :ai-enabled="aiEnabled"
        @design="(it) => openDesigner(it.planId)"
        @view="(it) => openViewer(it.planId)"
        @share="(it) => openViewer(it.planId, true)"
        @action="onCardAction"
        @create="openEditor()"
      />
    </ContentWrap>

    <!-- 财务视图：表格，成本口径与「成本核算」弹窗一致 -->
    <ContentWrap v-if="viewMode === 'table'">
      <PlanFinanceTable
        ref="tableRef"
        :params="queryParams"
        :ai-enabled="aiEnabled"
        @edit="openEditor"
        @design="openDesigner"
        @action="onTableAction"
      />
    </ContentWrap>

    <PlanEditor ref="editorRef" @success="refreshCurrent" />
    <SaveAsTemplateDialog ref="templateRef" />

    <el-dialog v-model="costVisible" title="方案成本核算" :width="'min(960px, calc(100vw - 24px))'" append-to-body>
      <CostPanel v-if="costPlanId" :plan-id="costPlanId" />
    </el-dialog>

    <!-- 方案页「AI 生成（调 A）」结果：只在对接位开启并被点击后出现 -->
    <el-dialog
      v-model="aiResultVisible"
      title="AI 方案草稿（调 A）"
      :width="'min(560px, calc(100vw - 24px))'"
      append-to-body
    >
      <div v-if="aiResult" class="plan-ai-result">
        <p class="plan-ai-result__line">
          已对接 A 侧方案：<code>{{ aiResult.aiExtPlanId }}</code>
        </p>
        <p v-if="aiResult.aiSyncedAt" class="plan-ai-result__line">
          同步时间：{{ formatDate(aiResult.aiSyncedAt, 'YYYY-MM-DD HH:mm:ss') }}
        </p>
        <p v-if="aiResult.reused" class="plan-ai-result__hint">
          该方案此前已生成过 AI 方案，本次直接复用，未重复调用 A。
        </p>
        <img
          v-if="aiResult.aiCoverUrl"
          class="plan-ai-result__cover"
          :src="aiResult.aiCoverUrl"
          alt="A 侧方案封面图"
        />
        <div class="plan-ai-result__actions">
          <el-button v-if="aiResult.aiWebUrl" type="primary" @click="openAiWebUrl">
            在 A 中查看方案
          </el-button>
          <el-button @click="aiResultVisible = false">关闭</el-button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { PLAN_STATUS } from '@/api/saas/plan'
import PlanEditor from './PlanEditor.vue'
import PlanCardList from './PlanCardList.vue'
import PlanFinanceTable from './PlanFinanceTable.vue'
import CostPanel from './CostPanel.vue'
import SaveAsTemplateDialog from './template/SaveAsTemplateDialog.vue'
import { usePlanActions } from './usePlanActions'
import type { PlanDeliveryVO } from '@/api/saas/plan/delivery'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'SaasPlan' })

/** 卡片与表格数据源不同，各自持有引用，刷新时只刷当前那个 */
const viewMode = ref<'card' | 'table'>('card')
const cardRef = ref()
const tableRef = ref()

const queryParams = reactive({
  name: undefined,
  planNo: undefined,
  projectName: undefined,
  status: undefined as number | undefined
})

const {
  editorRef,
  templateRef,
  costVisible,
  costPlanId,
  openEditor,
  openDesigner,
  openViewer,
  handleMoreAction,
  aiEnabled,
  loadAiStatus,
  aiResultVisible,
  aiResult,
  openAiWebUrl
} = usePlanActions()

/** 对接位状态只在进页面时查一次：默认关闭，配了 A 侧地址与密钥才显示「AI 生成」 */
onMounted(loadAiStatus)

/** 刷新当前视图：卡片走交付概览、表格走成本分页，不能一律调同一个 */
const refreshCurrent = () => {
  if (viewMode.value === 'card') {
    cardRef.value?.reload()
  } else {
    tableRef.value?.reload()
  }
}

const handleQuery = () => refreshCurrent()

const resetQuery = () => {
  queryParams.name = undefined
  queryParams.planNo = undefined
  queryParams.projectName = undefined
  queryParams.status = undefined
  handleQuery()
}

/**
 * 切换视图时补一次数据
 *
 * 表格只在切过去时才查成本（成本 SQL 比交付概览重得多）。
 * 不补的话切过去是空的，要等用户再点一次搜索 —— 看着像坏了。
 */
watch(viewMode, (mode) => {
  if (mode === 'table') {
    tableRef.value?.reload()
  }
})

/** 卡片上的「更多」：删除后需要刷新，其他动作只是跳转 */
const onCardAction = async (cmd: string, item: PlanDeliveryVO) => {
  const changed = await handleMoreAction(cmd, { ...item, planId: String(item.planId) })
  if (changed) {
    refreshCurrent()
  }
}

const onTableAction = async (cmd: string, row: any) => {
  const changed = await handleMoreAction(cmd, row)
  if (changed) {
    refreshCurrent()
  }
}
</script>


<style scoped>
.plan-ai-result__line {
  margin: 0 0 8px;
  color: var(--el-text-color-regular);
  word-break: break-all;
}

.plan-ai-result__hint {
  margin: 0 0 8px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.plan-ai-result__cover {
  display: block;
  max-width: 100%;
  max-height: 320px;
  margin: 8px 0;
  border-radius: 8px;
}

.plan-ai-result__actions {
  display: flex;
  gap: 8px;
  margin-top: 14px;
}
</style>
