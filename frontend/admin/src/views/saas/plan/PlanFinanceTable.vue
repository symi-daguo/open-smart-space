<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div>
    <el-table v-loading="loading" :data="list" class="saas-table" row-key="planId">
      <el-table-column label="方案编号" prop="planNo" width="132" class-name="tabular-nums" />
      <el-table-column label="方案名称" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="cell-main">{{ row.name || row.planName }}</div>
          <div v-if="row.projectName" class="cell-sub">{{ row.projectName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="客户" width="110">
        <template #default="{ row }">
          {{ row.customerName || '—' }}
        </template>
      </el-table-column>
      <el-table-column label="折扣" width="90" align="center" class-name="tabular-nums">
        <template #default="{ row }">
          <el-tag v-if="row.discount && row.discount < 1" type="warning" effect="plain" size="small">
            {{ (Number(row.discount) * 10).toFixed(1) }} 折
          </el-tag>
          <span v-else class="text-muted">原价</span>
        </template>
      </el-table-column>
      <el-table-column width="152" align="right" class-name="tabular-nums">
        <template #header>
          <el-tooltip content="所有产品的市场价合计（未打折）" placement="top">
            <span class="th-tip">原价合计</span>
          </el-tooltip>
        </template>
        <template #default="{ row }">
          <span class="strike">¥{{ fmt(row.totalAmount) }}</span>
        </template>
      </el-table-column>
      <el-table-column width="152" align="right" class-name="tabular-nums">
        <template #header>
          <el-tooltip
            content="产品折后金额 + 安装费 + 调试费。安装调试费另计，所以可能高于原价合计。"
            placement="top"
          >
            <span class="th-tip">应付合计 <el-icon><QuestionFilled /></el-icon></span>
          </el-tooltip>
        </template>
        <template #default="{ row }">
          <span class="amount">¥{{ fmt(row.finalAmount) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="毛利" width="122" align="right" class-name="tabular-nums">
        <template #header>
          <el-tooltip
            content="方案毛利率 = (实收 − 产品成本) / 实收。成本含赠品与安装调试费，低于 15% 建议复核。"
            placement="top"
          >
            <span class="th-tip">毛利</span>
          </el-tooltip>
        </template>
        <template #default="{ row }">
          <!-- grossRate 由 /saas/plan/cost/page 按**当前**成本价算好，
               前端不再自己算一遍 —— 之前用 plan_main 的冻结快照，
               成本价一改就和成本弹窗对不上了 -->
          <template v-if="row.grossRate != null">
            <div :class="grossClass(row)">{{ Number(row.grossRate).toFixed(1) }}%</div>
            <div class="cell-sub">¥{{ fmt(row.costAmount) }} 成本</div>
          </template>
          <el-tooltip v-else content="成本价未维护，或方案没有明细" placement="top">
            <span class="text-muted">—</span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="92" align="center">
        <template #default="{ row }">
          <el-tag :type="PLAN_STATUS[row.status]?.type || 'info'" effect="light" round>
            {{ PLAN_STATUS[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="140" class-name="tabular-nums">
        <template #default="{ row }">
          {{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}
        </template>
      </el-table-column>
      <!-- 8 个按钮平铺会把宽度撑到 420px，把「毛利」整列遮住。
           改成「编辑 / 设计」两个高频 + 「更多」下拉装其余 6 个，宽度压到 160px。 -->
      <el-table-column label="操作" width="160" fixed="right" align="center">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            @click="$emit('edit', row.planId)"
            v-hasPermi="['saas:plan:update']"
          >
            编辑
          </el-button>
          <el-button
            link
            type="primary"
            @click="$emit('design', row.planId)"
            v-hasPermi="['saas:plan:query']"
          >
            设计
          </el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => $emit('action', cmd, row)">
            <el-button link type="primary">
              更多<Icon icon="ep:arrow-down" class="ml-2px" />
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-if="hasPermi(['saas:plan:create'])" command="copy">
                  另存为新方案
                </el-dropdown-item>
                <el-dropdown-item v-if="hasPermi(['saas:plan:create'])" command="template">
                  存为模板
                </el-dropdown-item>
                <el-dropdown-item v-if="hasPermi(['saas:plan:query'])" command="material">
                  材料
                </el-dropdown-item>
                <el-dropdown-item v-if="hasPermi(['saas:plan:query'])" command="cost">
                  成本
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="props.aiEnabled && hasPermi(['saas:plan:update'])"
                  command="ai"
                >
                  AI 生成（调 A）
                </el-dropdown-item>
                <el-dropdown-item v-if="hasPermi(['saas:plan:convert'])" command="convert">
                  下单
                </el-dropdown-item>
                <el-dropdown-item v-if="hasPermi(['saas:plan:export'])" command="export">
                  导出
                </el-dropdown-item>
                <el-dropdown-item v-if="hasPermi(['saas:plan:delete'])" command="delete" divided>
                  删除
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>

      <template #empty>
        <TableEmptyState />
      </template>
    </el-table>

    <Pagination
      :total="total"
      v-model:page="pageNo"
      v-model:limit="pageSize"
      @pagination="getList"
    />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { QuestionFilled } from '@element-plus/icons-vue'
import { formatDate } from '@/utils/formatTime'
import { PLAN_STATUS, getPlanCostPage } from '@/api/saas/plan'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'PlanFinanceTable' })

const props = defineProps<{
  /** 与交付视图共用同一份搜索条件 */
  params: Record<string, any>
  /** 方案 AI 生成对接位是否开启（B-1，默认关闭） */
  aiEnabled?: boolean
}>()

defineEmits<{
  edit: [id: string]
  design: [id: string]
  action: [cmd: string, row: any]
}>()

const loading = ref(false)
const list = ref<any[]>([])
const total = ref(0)
const pageNo = ref(1)
const pageSize = ref(20)

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

/**
 * 毛利率不在前端算 —— 后端 /saas/plan/cost/page 已经按当前成本价算好了。
 *
 * 这里只负责配色：<15% 红、15-30% 橙、>30% 绿，和产品库的毛利列保持一致。
 * 之所以坚持用后端那个数：列表和「成本」弹窗必须是同一个口径，
 * 否则销售按列表的 20% 让价、签完才发现弹窗里是 -20%。
 */
const grossClass = (row: any) => {
  const r = row.grossRate == null ? null : Number(row.grossRate)
  if (r == null) return 'text-muted'
  if (r < 15) return 'text-danger'
  if (r < 30) return 'text-warning'
  return 'text-success'
}

const hasPermi = (perms: string[]) => checkPermi(perms)

const getList = async () => {
  loading.value = true
  try {
    // 列表直接调成本分页：一次拿到「方案 + 实时成本 + 毛利 + 毛利率」
    const d = await getPlanCostPage({
      pageNo: pageNo.value,
      pageSize: pageSize.value,
      name: props.params.name || undefined,
      planNo: props.params.planNo || undefined,
      projectName: props.params.projectName || undefined,
      status: props.params.status ?? undefined
    })
    list.value = d.list
    total.value = d.total
  } finally {
    loading.value = false
  }
}

const reload = () => {
  pageNo.value = 1
  getList()
}

defineExpose({ reload })

onMounted(getList)
</script>
