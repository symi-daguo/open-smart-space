<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="campaign-page">
    <ContentWrap>
      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <el-tab-pane label="获客活动" name="campaign">
          <el-form :inline="true" :model="query" label-width="70px">
            <el-form-item label="活动名称">
              <el-input v-model="query.name" placeholder="活动名称" clearable class="!w-200px" @keyup.enter="load" />
            </el-form-item>
            <el-form-item label="状态">
              <el-select v-model="query.status" placeholder="全部" clearable class="!w-130px" @change="load">
                <el-option v-for="(v, k) in STATUSES" :key="k" :label="v" :value="Number(k)" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button @click="load">查询</el-button>
              <el-button type="primary" @click="openForm()"><Icon icon="ep:plus" class="mr-5px" /> 新增活动</el-button>
            </el-form-item>
          </el-form>
          <el-table v-loading="loading" :data="list" class="mt-15px" row-key="id">
            <el-table-column prop="name" label="活动名称" min-width="180" />
            <el-table-column prop="channel" label="渠道" width="130" />
            <el-table-column prop="budget" label="预算" width="120" />
            <el-table-column prop="leadCount" label="线索数" width="100" />
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : row.status === 2 ? 'info' : 'warning'">
                  {{ STATUSES[row.status] || '草稿' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="周期" min-width="220">
              <template #default="{ row }">{{ row.startDate || '-' }} ~ {{ row.endDate || '-' }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openForm(row)">编辑</el-button>
                <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="经营地图" name="map">
          <el-table v-loading="mapLoading" :data="mapList" row-key="deptId">
            <el-table-column prop="deptName" label="门店 / 部门" min-width="180" />
            <el-table-column prop="customerCount" label="客户数" width="130" />
            <el-table-column prop="projectCount" label="项目数" width="130" />
            <el-table-column prop="campaignCount" label="获客活动数" width="140" />
            <el-table-column prop="campaignLeadCount" label="累计线索数" width="140" />

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </ContentWrap>

    <el-dialog v-model="dialog" title="获客活动" width="540px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="活动名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="渠道"><el-input v-model="form.channel" placeholder="例如：门店自然客 / 老客转介绍 / 线上内容" /></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" class="w-full">
            <el-option v-for="(v, k) in STATUSES" :key="k" :label="v" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item label="预算"><el-input v-model="form.budget" /></el-form-item>
        <el-form-item label="线索数"><el-input-number v-model="form.leadCount" :min="0" /></el-form-item>
        <el-form-item label="开始日期">
          <el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD" class="w-full" />
        </el-form-item>
        <el-form-item label="结束日期">
          <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" class="w-full" />
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteCampaign, getCampaignPage, getOperatingMap, saveCampaign } from '@/api/saas/customer/campaign'

const STATUSES: Record<number, string> = { 0: '草稿', 1: '进行中', 2: '已结束' }
const activeTab = ref('campaign')
const loading = ref(false)
const mapLoading = ref(false)
const list = ref<any[]>([])
const mapList = ref<any[]>([])
const query = reactive<any>({ name: '', status: undefined, pageNo: 1, pageSize: 20 })
const dialog = ref(false)
const form = reactive<any>({})

async function load() {
  loading.value = true
  try {
    const res: any = await getCampaignPage(query)
    list.value = res.list || res.data?.list || []
  } finally { loading.value = false }
}
async function loadMap() {
  mapLoading.value = true
  try {
    const res: any = await getOperatingMap()
    mapList.value = Array.isArray(res) ? res : res.data || []
  } finally { mapLoading.value = false }
}
function onTabChange(name: string) { if (name === 'map') loadMap() }
function openForm(row?: any) {
  Object.keys(form).forEach((k) => delete form[k])
  Object.assign(form, row ? { ...row } : { status: 0, leadCount: 0 })
  dialog.value = true
}
async function submitForm() {
  try {
    await saveCampaign(form)
    ElMessage.success('已保存')
    dialog.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.msg || e?.message || '保存失败')
  }
}
async function handleDelete(row: any) {
  await ElMessageBox.confirm(`确认删除获客活动「${row.name}」？`, '提示', { type: 'warning' })
  try {
    await deleteCampaign(row.id)
    ElMessage.success('已删除')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.msg || e?.message || '删除失败')
  }
}
onMounted(load)
</script>
