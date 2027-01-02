<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="plan-export">
    <ContentWrap>
      <el-form :inline="true" class="-mb-15px">
        <el-form-item label="方案">
          <el-select
            v-model="planId"
            filterable
            remote
            :remote-method="searchPlans"
            :loading="planLoading"
            placeholder="输入方案名称搜索"
            style="width: 380px"
            @change="loadSummary"
          >
            <el-option v-for="p in planOptions" :key="p.id" :label="`${p.planNo || ''} ${p.name}`" :value="p.id">
              <span class="tabular-nums">{{ p.planNo }}</span>
              <span class="ml-8px">{{ p.name }}</span>
              <span class="option-sub">{{ p.customerName || '—' }}</span>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item v-if="summary">
          <span class="summary-tip">
            {{ summary.planNo }} · {{ summary.customerName || '未填客户' }} ·
            {{ summary.itemCount }} 个点位 / {{ summary.roomCount }} 个房间 / {{ summary.productCount }} 种产品
          </span>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <el-empty v-if="!planId" description="先选择一个方案，再导出对应文件" />

    <div v-else class="card-grid">
      <el-card v-for="card in cards" :key="card.key" shadow="hover" class="export-card">
        <template #header>
          <div class="card-head">
            <Icon :icon="card.icon" class="card-icon" />
            <span class="card-title">{{ card.title }}</span>
          </div>
        </template>

        <p class="card-desc">{{ card.desc }}</p>

        <div class="card-meta">
          <span class="meta-strong">{{ summary?.itemCount ?? 0 }}</span>
          <span class="cell-sub">条点位</span>
        </div>

        <div v-if="card.key === 'ha-config'" class="card-note">
          <Icon icon="ep:info-filled" class="mr-4px" />
          产品库没有 entity_id 字段，只生成按房间分组的 group 骨架，entities 需现场填写
        </div>

        <div class="card-actions">
          <template v-if="card.formats">
            <el-button
              v-for="f in card.formats"
              :key="f.value"
              type="primary"
              plain
              :loading="loadingKey === card.key + f.value"
              v-hasPermi="['saas:plan:export']"
              @click="handleExport(card, f.value)"
            >
              {{ f.label }}
            </el-button>
          </template>
          <el-button
            v-else
            type="primary"
            plain
            :loading="loadingKey === card.key"
            v-hasPermi="['saas:plan:export']"
            @click="handleExport(card)"
          >
            下载 YAML
          </el-button>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import download from '@/utils/download'
import {
  getPlanOptions,
  getExportSummary,
  exportDeviceList,
  exportCommissioning,
  exportHaConfig
} from '@/api/saas/plan/convert'
import type { ExportSummary, PlanOption } from '@/api/saas/plan/convert'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'SaasPlanExport' })

const message = useMessage()
const route = useRoute()

const planId = ref('')
const planOptions = ref<PlanOption[]>([])
const planLoading = ref(false)
const summary = ref<ExportSummary>()
const loadingKey = ref('')

interface ExportCard {
  key: 'device-list' | 'commissioning' | 'ha-config'
  title: string
  icon: string
  desc: string
  ext: string
  typeLabel: string
  formats?: { label: string; value: 'csv' | 'json' }[]
}

const cards: ExportCard[] = [
  {
    key: 'device-list',
    title: '设备点位表',
    icon: 'ep:list',
    desc: '按房间分组，一个点位一行：房间 / 点位类型 / 产品名称 / 品牌 / 型号 / 数量 / 备注。给业主与项目经理对单用。',
    ext: 'csv',
    typeLabel: '设备点位表',
    formats: [
      { label: 'CSV（Excel）', value: 'csv' },
      { label: 'JSON', value: 'json' }
    ]
  },
  {
    key: 'commissioning',
    title: '调试清单',
    icon: 'ep:tools',
    desc: '给现场师傅打印签字：序号 / 房间 / 设备名称 / 安装位置 / 点位类型 / 产品型号 / 数量，另留调试状态与备注两列空栏。',
    ext: 'csv',
    typeLabel: '调试清单',
    formats: [
      { label: 'CSV（Excel）', value: 'csv' },
      { label: 'JSON', value: 'json' }
    ]
  },
  {
    key: 'ha-config',
    title: 'HA 配置片段',
    icon: 'ep:document',
    desc: '按房间生成 Home Assistant 的 group 骨架，可直接粘到 configuration.yaml 或作为 add-on 的 include。',
    ext: 'yaml',
    typeLabel: 'HA配置'
  }
]

const searchPlans = async (keyword: string) => {
  planLoading.value = true
  try {
    const data = await getPlanOptions({ pageNo: 1, pageSize: 20, name: keyword || undefined })
    planOptions.value = data.list || []
  } finally {
    planLoading.value = false
  }
}

const loadSummary = async () => {
  if (!planId.value) return
  summary.value = await getExportSummary(planId.value)
}

const today = () => formatDate(new Date(), 'YYYYMMDD')

/**
 * 文件名与后端 Content-Disposition 保持同一套规则
 * （{planNo}_{客户名}_{类型}_{yyyyMMdd}.ext）：
 * 前端拿的是 Blob，读不到后端设的文件名，不统一就会出现「同一个文件两种名字」。
 */
const buildFileName = (card: ExportCard, ext: string) => {
  const planNo = summary.value?.planNo || 'PLAN'
  const customer = summary.value?.customerName || '未填客户'
  const safe = (text: string) => text.replace(/[\\/:*?"<>|]/g, '_')
  return `${safe(planNo)}_${safe(customer)}_${card.typeLabel}_${today()}.${ext}`
}

const handleExport = async (card: ExportCard, format: 'csv' | 'json' = 'csv') => {
  if (!planId.value) return
  loadingKey.value = card.key + (card.formats ? format : '')
  try {
    let blob: any
    if (card.key === 'device-list') {
      blob = await exportDeviceList(planId.value, format)
    } else if (card.key === 'commissioning') {
      blob = await exportCommissioning(planId.value, format)
    } else {
      blob = await exportHaConfig(planId.value)
    }
    const fileName = buildFileName(card, format)

    if (format === 'csv') {
      // download.excel 的 MIME 是 application/vnd.ms-excel，扩展名 .csv，
      // 双击用 Excel 打开即按列分列（后端已带 UTF-8 BOM，中文不会乱码）
      download.excel(blob as unknown as Blob, fileName)
    } else if (format === 'json') {
      download.json(blob as unknown as Blob, fileName)
    } else {
      // YAML 没有对应的 download 方法，直接走 Blob（与 IoT 的 frp 配置下载同一做法）
      const url = URL.createObjectURL(new Blob([blob], { type: 'text/yaml;charset=utf-8' }))
      const link = document.createElement('a')
      link.href = url
      link.download = fileName
      link.click()
      URL.revokeObjectURL(url)
    }
    message.success('已开始下载')
  } finally {
    loadingKey.value = ''
  }
}

onMounted(async () => {
  await searchPlans('')
  const queryPlanId = route.query.planId as string | undefined
  if (queryPlanId) {
    planId.value = queryPlanId
    await loadSummary()
  }
})
</script>

<style lang="scss" scoped>
.plan-export {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 16px;
}
.export-card {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.card-head {
  display: flex;
  align-items: center;
  gap: 8px;
}
.card-icon {
  color: var(--accent-text);
  font-size: 16px;
}
.card-title {
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}
.card-desc {
  margin: 0 0 12px;
  font-size: 13px;
  line-height: 20px;
  color: var(--text-secondary, var(--color-palette-6b6b80));
  min-height: 60px;
}
.card-meta {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 8px;
}
.meta-strong {
  font-size: 22px;
  font-weight: 600;
  color: var(--accent-text);
}
.card-note {
  display: flex;
  align-items: flex-start;
  font-size: 12px;
  line-height: 18px;
  color: var(--color-palette-b26a00);
  background: var(--state-warning-bg);
  border-radius: 4px;
  padding: 8px 8px;
  margin-bottom: 8px;
}
.card-actions {
  display: flex;
  gap: 8px;
  margin-top: auto;
}
.summary-tip {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-6b6b80));
}
.option-sub {
  float: right;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-size: 12px;
}
.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
.ml-8px {
  margin-left: 8px;
}
.mr-4px {
  margin-right: 4px;
}
</style>
