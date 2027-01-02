<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="alert-page">
    <ContentWrap>
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <!-- ============ 告警规则 ============ -->
        <el-tab-pane label="告警规则" name="rule">
          <el-form class="-mb-15px" :model="ruleQuery" :inline="true" label-width="76px">
            <el-form-item label="规则名称" prop="name">
              <el-input
                v-model="ruleQuery.name"
                placeholder="规则名称"
                clearable
                class="!w-200px"
                @keyup.enter="handleRuleQuery"
              />
            </el-form-item>
            <el-form-item label="类型" prop="type">
              <el-select v-model="ruleQuery.type" placeholder="全部" clearable class="!w-150px">
                <el-option
                  v-for="(v, k) in ALERT_TYPE"
                  :key="k"
                  :label="v.label"
                  :value="Number(k)"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="状态" prop="enabled">
              <el-select v-model="ruleQuery.enabled" placeholder="全部" clearable class="!w-120px">
                <el-option label="已启用" :value="true" />
                <el-option label="已停用" :value="false" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button @click="handleRuleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
              <el-button @click="handleRuleReset"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
              <el-button
                v-hasPermi="['saas:iot:alert:create']"
                type="primary"
                plain
                @click="handleCreate"
              >
                <Icon icon="ep:plus" class="mr-5px" /> 新建规则
              </el-button>
              <el-button v-hasPermi="['saas:iot:alert:query']" :loading="testing" @click="handleTestNotify">
                <Icon icon="ep:bell" class="mr-5px" /> 测试通知
              </el-button>
            </el-form-item>
          </el-form>

          <el-table v-loading="ruleLoading" :data="ruleList" class="mt-15px">
            <el-table-column label="规则名称" min-width="180">
              <template #default="{ row }">
                <div class="cell-main">{{ row.name }}</div>
                <div v-if="row.remark" class="cell-sub">{{ row.remark }}</div>
              </template>
            </el-table-column>
            <el-table-column label="类型" width="130">
              <template #default="{ row }">
                {{ ALERT_TYPE[row.type]?.label || '—' }}
              </template>
            </el-table-column>
            <el-table-column label="监控对象" width="120">
              <template #default="{ row }">
                <span v-if="row.targetId == null" class="text-muted">全部</span>
                <span v-else>{{ row.type === 1 ? '实例' : '设备' }} #{{ row.targetId }}</span>
              </template>
            </el-table-column>
            <el-table-column label="触发条件" min-width="140">
              <template #default="{ row }">
                <span v-if="row.type === 3 && row.threshold != null">
                  {{ ALERT_OPERATOR[row.operator]?.label || row.operator }} {{ row.threshold }}
                </span>
                <span v-else class="text-muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="级别" width="90">
              <template #default="{ row }">
                <el-tag :type="ALERT_LEVEL[row.level]?.type || 'info'" size="small">
                  {{ ALERT_LEVEL[row.level]?.label || '—' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="通知" width="130">
              <template #default="{ row }">
                {{ ALERT_NOTIFY_CHANNEL[row.notifyChannel]?.label || '—' }}
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'info'" size="small">
                  {{ row.enabled ? '已启用' : '已停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-hasPermi="['saas:iot:alert:update']"
                  type="primary"
                  link
                  @click="handleEdit(row)"
                >
                  编辑
                </el-button>
                <el-button
                  v-hasPermi="['saas:iot:alert:delete']"
                  type="danger"
                  link
                  @click="handleDelete(row)"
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
            v-model:page="ruleQuery.pageNo"
            v-model:limit="ruleQuery.pageSize"
            :total="ruleTotal"
            @pagination="getRuleList"
          />
        </el-tab-pane>

        <!-- ============ 告警事件 ============ -->
        <el-tab-pane label="告警事件" name="event">
          <el-form class="-mb-15px" :model="eventQuery" :inline="true" label-width="76px">
            <el-form-item label="对象名" prop="objectName">
              <el-input
                v-model="eventQuery.objectName"
                placeholder="设备/实例名"
                clearable
                class="!w-180px"
                @keyup.enter="handleEventQuery"
              />
            </el-form-item>
            <el-form-item label="级别" prop="level">
              <el-select v-model="eventQuery.level" placeholder="全部" clearable class="!w-130px">
                <el-option
                  v-for="(v, k) in ALERT_LEVEL"
                  :key="k"
                  :label="v.label"
                  :value="Number(k)"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="通知状态" prop="notifyStatus">
              <el-select v-model="eventQuery.notifyStatus" placeholder="全部" clearable class="!w-140px">
                <el-option
                  v-for="(v, k) in ALERT_NOTIFY_STATUS"
                  :key="k"
                  :label="v.label"
                  :value="Number(k)"
                />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button @click="handleEventQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
              <el-button @click="handleEventReset"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
            </el-form-item>
          </el-form>

          <el-table v-loading="eventLoading" :data="eventList" class="mt-15px">
            <el-table-column label="发生时间" width="150">
              <template #default="{ row }">
                {{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}
              </template>
            </el-table-column>
            <el-table-column label="规则" min-width="150">
              <template #default="{ row }">{{ row.ruleName || '—' }}</template>
            </el-table-column>
            <el-table-column label="对象" min-width="160">
              <template #default="{ row }">
                <div class="cell-main">{{ row.objectName || '—' }}</div>
                <div class="cell-sub">{{ row.objectType === 1 ? '实例' : '设备' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="级别" width="90">
              <template #default="{ row }">
                <el-tag :type="ALERT_LEVEL[row.level]?.type || 'info'" size="small">
                  {{ ALERT_LEVEL[row.level]?.label || '—' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="内容" min-width="220">
              <template #default="{ row }">
                <div>{{ row.message || '—' }}</div>
                <div v-if="row.triggerValue" class="cell-sub">触发值 {{ row.triggerValue }}</div>
              </template>
            </el-table-column>
            <el-table-column label="通知" width="120">
              <template #default="{ row }">
                <el-tag
                  :type="ALERT_NOTIFY_STATUS[row.notifyStatus]?.type || 'info'"
                  size="small"
                >
                  {{ ALERT_NOTIFY_STATUS[row.notifyStatus]?.label || '—' }}
                </el-tag>
                <div v-if="row.notifyError" class="cell-sub">{{ row.notifyError }}</div>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>

          <Pagination
            v-model:page="eventQuery.pageNo"
            v-model:limit="eventQuery.pageSize"
            :total="eventTotal"
            @pagination="getEventList"
          />
        </el-tab-pane>
      </el-tabs>
    </ContentWrap>

    <AlertForm ref="formRef" @success="getRuleList" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import {
  ALERT_LEVEL,
  ALERT_NOTIFY_CHANNEL,
  ALERT_NOTIFY_STATUS,
  ALERT_OPERATOR,
  ALERT_TYPE,
  deleteAlertRule,
  getAlertEventPage,
  getAlertRulePage,
  testAlertNotify
} from '@/api/saas/iot/alert'
import AlertForm from './AlertForm.vue'

defineOptions({ name: 'SaasIotAlert' })

useTitle('告警配置')

const activeTab = ref('rule')
const formRef = ref()

// ---------- 规则 ----------
const ruleLoading = ref(false)
const ruleList = ref<any[]>([])
const ruleTotal = ref(0)
const ruleQuery = reactive({
  pageNo: 1,
  pageSize: 10,
  name: '',
  type: undefined as number | undefined,
  enabled: undefined as boolean | undefined
})

const getRuleList = async () => {
  ruleLoading.value = true
  try {
    const data = await getAlertRulePage(ruleQuery)
    ruleList.value = data.list || []
    ruleTotal.value = data.total || 0
  } finally {
    ruleLoading.value = false
  }
}

const handleRuleQuery = () => {
  ruleQuery.pageNo = 1
  getRuleList()
}

const handleRuleReset = () => {
  ruleQuery.name = ''
  ruleQuery.type = undefined
  ruleQuery.enabled = undefined
  handleRuleQuery()
}

const handleCreate = () => {
  formRef.value?.open()
}

const handleEdit = (row: any) => {
  formRef.value?.open(row.id)
}

const handleDelete = async (row: any) => {
  try {
    await ElMessageBox.confirm(`确定删除规则「${row.name}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteAlertRule(row.id)
  ElMessage.success('已删除')
  getRuleList()
}

// ---------- 测试通知 ----------
const testing = ref(false)
const handleTestNotify = async () => {
  testing.value = true
  try {
    const data = await testAlertNotify()
    // 后端返回 success=false 时不是异常，是「webhook 没配」，要如实告诉用户
    if (data?.success) {
      ElMessage.success('测试消息已发送')
    } else {
      ElMessage.warning(data?.message || '未配置通知渠道，消息未发送')
    }
  } finally {
    testing.value = false
  }
}

// ---------- 事件 ----------
const eventLoading = ref(false)
const eventList = ref<any[]>([])
const eventTotal = ref(0)
const eventQuery = reactive({
  pageNo: 1,
  pageSize: 10,
  objectName: '',
  level: undefined as number | undefined,
  notifyStatus: undefined as number | undefined
})

const getEventList = async () => {
  eventLoading.value = true
  try {
    const data = await getAlertEventPage(eventQuery)
    eventList.value = data.list || []
    eventTotal.value = data.total || 0
  } finally {
    eventLoading.value = false
  }
}

const handleEventQuery = () => {
  eventQuery.pageNo = 1
  getEventList()
}

const handleEventReset = () => {
  eventQuery.objectName = ''
  eventQuery.level = undefined
  eventQuery.notifyStatus = undefined
  handleEventQuery()
}

// ---------- tab 切换时懒加载 ----------
const eventLoaded = ref(false)
const handleTabChange = (name: string) => {
  if (name === 'event' && !eventLoaded.value) {
    eventLoaded.value = true
    getEventList()
  }
}

onMounted(() => {
  getRuleList()
})
</script>

<style lang="scss" scoped>
.alert-page {
  .cell-main {
    font-weight: 500;
    color: var(--text-primary, var(--el-text-color-primary));
  }

  .cell-sub {
    margin-top: 4px;
    font-size: 12px;
    color: var(--text-secondary, var(--el-text-color-secondary));
  }

  .text-muted {
    color: var(--el-text-color-placeholder);
  }
}
</style>
