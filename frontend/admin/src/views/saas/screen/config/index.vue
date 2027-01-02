<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="screen-cfg">
    <ContentWrap>
      <el-alert type="info" :closable="false" class="mb-12px">
        <template #title>
          大屏上显示哪些卡片由这里决定，改完立即生效（大屏 60 秒刷新一次）。
          电视免登录打开时，「待处理工单」「未签约项目」会自动隐藏 ——
          它们要登录才有数据，挂个 0 会误导人。
          数据范围：选门店就只统计该门店；设备状态那张卡还能限定显示哪几类设备。
        </template>
      </el-alert>

      <div class="share-bar">
        <span class="share-label">电视访问地址</span>
        <el-input :model-value="screenUrl" readonly size="small" class="share-input" />
        <el-button size="small" @click="copyScreenUrl">复制</el-button>
        <el-button size="small" type="warning" plain @click="onResetToken">重置地址</el-button>
        <span class="cfg-tip">地址凭不可枚举的 token 取数，重置后旧地址立即失效</span>
      </div>

      <el-table v-loading="loading" :data="list" border>
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="typeTag(row.widgetType)">{{ typeLabel(row.widgetType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="组件" prop="widgetKey" width="180" />
        <el-table-column label="显示名称" min-width="150">
          <template #default="{ row }">
            <el-input v-model="row.label" size="small" @change="onSave(row)" />
          </template>
        </el-table-column>
        <el-table-column label="排序" width="110">
          <template #default="{ row }">
            <el-input-number
              v-model="row.sort"
              :min="0"
              :max="999"
              size="small"
              controls-position="right"
              @change="onSave(row)"
            />
          </template>
        </el-table-column>
        <el-table-column label="数据范围 / 参数" min-width="200">
          <template #default="{ row }">
            <!-- 门店与设备类型是两个独立参数，必须能同时出现：
                 设备状态那张卡两样都要（看哪个门店的、看哪几类设备）。
                 原来写成 v-if / v-else-if，panel.devices 命中了第一个分支，
                 第二个输入框永远不显示 —— 用户根本没法配设备类型。 -->
            <div v-if="needProject(row.widgetKey)" class="cfg-field">
              <el-select
                v-model="row._projectId"
                size="small"
                clearable
                placeholder="全部门店"
                class="!w-100%"
                @change="onProjectChange(row)"
              >
                <el-option v-for="p in projects" :key="p.id" :label="p.name" :value="p.id" />
              </el-select>
            </div>
            <div v-if="needDomains(row.widgetKey)" class="cfg-field">
              <el-input
                v-model="row._domains"
                size="small"
                placeholder="设备类型，如 light,switch（留空=全部）"
                @change="onDomainsChange(row)"
              />
            </div>
            <span v-if="!needProject(row.widgetKey) && !needDomains(row.widgetKey)" class="cfg-tip">
              不需要参数
            </span>
          </template>
        </el-table-column>
        <el-table-column label="在大屏显示" width="120">
          <template #default="{ row }">
            <el-switch v-model="row.enabled" @change="onSave(row)" />
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <div class="cfg-foot">
        <el-button @click="preview">打开大屏预览</el-button>
        <span class="cfg-tip">预览会在新标签页打开 /screen（免登录页面）</span>
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'SaasScreenConfig' })

import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ContentWrap } from '@/components/ContentWrap'
import {
  getScreenWidgetList,
  updateScreenWidget,
  getScreenShareToken,
  resetScreenShareToken
} from '@/api/saas/screen'
import { getProjectPage } from '@/api/saas/project'

const loading = ref(false)
const list = ref<any[]>([])
const projects = ref<{ id: number; name: string }[]>([])
const shareToken = ref('')

/** 电视端地址：token 是唯一凭据，不能再靠 tenant-id 猜租户 */
const screenUrl = computed(() =>
  shareToken.value
    ? `${window.location.origin}/screen?token=${encodeURIComponent(shareToken.value)}`
    : ''
)

/** 这些卡片的数按门店切分 */
function needProject(key: string) {
  return key.startsWith('energy.') || key.startsWith('device.') || key === 'panel.devices'
}

/** 只有设备状态能限定显示哪几类设备 */
function needDomains(key: string) {
  return key === 'panel.devices'
}

function parseCfg(row: any) {
  try {
    return row.configJson ? JSON.parse(row.configJson) : {}
  } catch {
    return {}
  }
}

function onProjectChange(row: any) {
  const cfg = parseCfg(row)
  if (row._projectId) cfg.projectId = row._projectId
  else delete cfg.projectId
  saveCfg(row, cfg)
}

function onDomainsChange(row: any) {
  const cfg = parseCfg(row)
  const arr = String(row._domains || '').split(',').map((x: string) => x.trim()).filter(Boolean)
  if (arr.length) cfg.domains = arr
  else delete cfg.domains
  saveCfg(row, cfg)
}

async function saveCfg(row: any, cfg: any) {
  row.configJson = Object.keys(cfg).length ? JSON.stringify(cfg) : ''
  await onSave(row)
}

const typeLabel = (t: string) =>
  t === 'kpi' ? '数字卡' : t === 'chart' ? '图表' : t === 'panel' ? '面板' : t
const typeTag = (t: string) => (t === 'kpi' ? 'primary' : t === 'chart' ? 'success' : 'warning')

async function load() {
  loading.value = true
  try {
    const raw = (await getScreenWidgetList()) || []
    list.value = raw.map((w: any) => {
      const cfg = parseCfg(w)
      return { ...w, _projectId: cfg.projectId ?? null, _domains: (cfg.domains || []).join(',') }
    })
  } finally {
    loading.value = false
  }
}

async function onSave(row: any) {
  try {
    await updateScreenWidget({
      id: row.id,
      label: row.label,
      enabled: row.enabled,
      sort: row.sort,
      configJson: row.configJson
    })
    ElMessage.success('已保存')
  } catch {
    // 失败时回读一次，避免界面停在「看起来改了其实没改」的状态
    load()
  }
}

function preview() {
  window.open(screenUrl.value || '/screen', '_blank')
}

async function loadShareToken() {
  try {
    const d = await getScreenShareToken()
    shareToken.value = d?.token || ''
  } catch {
    // 取不到地址不影响组件配置本身
  }
}

async function copyScreenUrl() {
  if (!screenUrl.value) return
  try {
    await navigator.clipboard.writeText(screenUrl.value)
    ElMessage.success('已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择地址复制')
  }
}

async function onResetToken() {
  try {
    await ElMessageBox.confirm('重置后旧的大屏地址会立即失效，需要在电视上重新打开新地址。', '重置大屏地址', {
      type: 'warning'
    })
  } catch {
    return
  }
  const d = await resetScreenShareToken()
  shareToken.value = d?.token || ''
  ElMessage.success('已重置')
}

async function loadProjects() {
  try {
    // 只取前 100 个：大屏的数据范围一般就几个门店，不需要分页
    const d = await getProjectPage({ pageNo: 1, pageSize: 100 })
    projects.value = (d?.list || []).map((x: any) => ({ id: x.id, name: x.name }))
  } catch {
    // 项目列表拿不到不影响配置页面本身，下拉留空即可
  }
}

onMounted(() => {
  load()
  loadProjects()
  loadShareToken()
})
</script>

<style lang="scss" scoped>
.screen-cfg { padding: 8px; }

.share-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.share-label {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.share-input { width: 420px; }

.cfg-field + .cfg-field {
  margin-top: 8px;
}

.cfg-foot {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
}

.cfg-tip { font-size: 12px; color: var(--text-secondary, var(--color-palette-8a8a9e)); }
</style>
