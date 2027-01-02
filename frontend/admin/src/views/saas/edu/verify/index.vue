<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
/**
 * 核销码管理
 *
 * 现场用法：左边选批次、右边看码；顶部一个输入框接扫码枪（扫码枪就是键盘，回车即提交）。
 * 生成的码可以复制或导出，发给报名学员。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as Api from '@/api/saas/verify'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'EduVerify' })

const batches = ref<any[]>([])
const activeBatchId = ref<number>()
const codes = ref<any[]>([])
const stat = ref<any>({ total: 0, used: 0, unused: 0, voided: 0 })
const loading = ref(false)
const keyword = ref('')

const activeBatch = computed(() => batches.value.find((b) => b.id === activeBatchId.value))

const BIZ_TYPES = [
  { value: 1, label: '表单报名' },
  { value: 2, label: '培训签到' },
  { value: 3, label: '活动入场' },
  { value: 4, label: '优惠券' },
  { value: 9, label: '其它' }
]
const bizLabel = (v: number) => BIZ_TYPES.find((t) => t.value === v)?.label || '其它'

const filteredCodes = computed(() => {
  const k = keyword.value.trim().toUpperCase()
  if (!k) return codes.value
  return codes.value.filter((c) => c.code.includes(k))
})

async function loadBatches() {
  const data: any = await Api.getBatchList()
  batches.value = data || []
  if (!activeBatchId.value && batches.value.length) {
    activeBatchId.value = batches.value[0].id
  }
}

async function loadCodes() {
  if (!activeBatchId.value) {
    codes.value = []
    stat.value = { total: 0, used: 0, unused: 0, voided: 0 }
    return
  }
  loading.value = true
  try {
    const [list, s]: any[] = await Promise.all([
      Api.getCodeList(activeBatchId.value),
      Api.getStatistics(activeBatchId.value)
    ])
    codes.value = list || []
    stat.value = s || { total: 0, used: 0, unused: 0, voided: 0 }
  } finally {
    loading.value = false
  }
}

function onBatchChange() {
  keyword.value = ''
  loadCodes()
}

// ---------- 生成 ----------
const genVisible = ref(false)
const generating = ref(false)
const genForm = reactive<any>({ name: '', bizType: 2, count: 100, remark: '' })

function openGenerate() {
  Object.assign(genForm, { name: '', bizType: 2, count: 100, remark: '' })
  genVisible.value = true
}

async function submitGenerate() {
  if (!genForm.name) {
    ElMessage.warning('批次名称必填')
    return
  }
  generating.value = true
  try {
    await Api.generateBatch({ ...genForm })
    ElMessage.success(`已生成 ${genForm.count} 个核销码`)
    genVisible.value = false
    await loadBatches()
    // 新建的批次 id 最大，自动切过去
    activeBatchId.value = batches.value.length ? batches.value[0].id : undefined
    await loadCodes()
  } finally {
    generating.value = false
  }
}

// ---------- 核销 ----------
const consumeInput = ref('')
const consuming = ref(false)

/**
 * 核销
 *
 * 扫码枪输入完会自带一个回车，所以绑定 @keyup.enter。
 * 核销成功后清空输入框并把焦点留在原地，方便连续扫。
 */
async function doConsume() {
  const code = consumeInput.value.trim().toUpperCase()
  if (!code) return
  consuming.value = true
  try {
    const r: any = await Api.consumeCode(code, '后台核销', '')
    ElMessage({
      type: 'success',
      message: `核销成功：${r?.batchName || ''} ${r?.usedCount || 0}/${r?.totalCount || 0}`,
      duration: 4000
    })
    consumeInput.value = ''
    await loadCodes()
  } catch (e: any) {
    // 后端给了明确原因（已用过 / 已作废 / 不存在），原样展示，不要吞成「核销失败」
    console.error('[consume] 核销失败', e)
    ElMessage.error(e?.msg || e?.message || '核销失败，请查看浏览器控制台')
  } finally {
    consuming.value = false
  }
}

// ---------- 行操作 ----------
async function invalidate(row: any) {
  await ElMessageBox.confirm(`作废核销码 ${row.code}？作废后不能用于核销`, '提示', { type: 'warning' })
  await Api.invalidateCode(row.id)
  ElMessage.success('已作废')
  await loadCodes()
}

async function reset(row: any) {
  await ElMessageBox.confirm(`把 ${row.code} 重置为未使用？`, '提示', { type: 'info' })
  await Api.resetCode(row.id)
  ElMessage.success('已重置')
  await loadCodes()
}

async function remove(row: any) {
  await ElMessageBox.confirm(`删除核销码 ${row.code}？`, '提示', { type: 'warning' })
  await Api.deleteCode(row.id)
  ElMessage.success('已删除')
  await loadCodes()
}

async function removeBatch() {
  if (!activeBatchId.value) return
  await ElMessageBox.confirm(
    `删除批次「${activeBatch.value?.name}」及其下全部核销码？不可恢复`,
    '危险操作',
    { type: 'warning' }
  )
  await Api.deleteBatch(activeBatchId.value)
  ElMessage.success('批次已删除')
  activeBatchId.value = undefined
  await loadBatches()
  await loadCodes()
}

/** 复制全部未使用的码，方便发群 */
async function copyUnused() {
  const list = codes.value.filter((c) => c.status === 0).map((c) => c.code)
  if (!list.length) {
    ElMessage.warning('这一批没有未使用的码')
    return
  }
  try {
    await navigator.clipboard.writeText(list.join('\n'))
    ElMessage.success(`已复制 ${list.length} 个未使用的码`)
  } catch {
    ElMessage.error('浏览器不允许写剪贴板，请手动选择复制')
  }
}

const statusText = (v: number) => ({ 0: '未使用', 1: '已核销', 2: '已作废' }[v] ?? '-')
const statusType = (v: number) => ({ 0: 'info', 1: 'success', 2: 'danger' }[v] ?? 'info')

/**
 * 时间格式化
 *
 * 后端 LocalDateTime 序列化出来是毫秒数字，直接塞进表格会显示成 1793955185493。
 * 这里兼容三种形态：毫秒数字 / ISO 字符串 / Date。
 */
const fmtTime = (v: any) => {
  if (!v) return '-'
  const n = Number(v)
  const d = Number.isFinite(n) && n > 1_000_000_000_000 ? new Date(n) : new Date(v as any)
  return isNaN(d.getTime()) ? String(v) : formatDate(d)
}

onMounted(async () => {
  await loadBatches()
  await loadCodes()
})
</script>

<template>
  <div class="verify-page">
    <!-- 顶部：核销输入 + 生成 -->
    <el-card shadow="never" class="top-card">
      <div class="hd">
        <div class="hd-left">
          <span class="title">核销码</span>
          <el-input
            v-model="consumeInput"
            placeholder="扫码枪扫一下，或手动输入后回车核销"
            style="width: 340px"
            clearable
            @keyup.enter="doConsume"
          >
            <template #prefix><Icon icon="ep:full-screen" :size="14" /></template>
          </el-input>
          <el-button type="primary" :loading="consuming" @click="doConsume">核销</el-button>
        </div>
        <div>
          <el-button @click="loadCodes">刷新</el-button>
          <el-button type="primary" @click="openGenerate" v-hasPermi="['saas:mkt:verify:manage']">生成核销码</el-button>
        </div>
      </div>
    </el-card>

    <div class="body">
      <!-- 左：批次 -->
      <el-card shadow="never" class="batch-card">
        <template #header>
          <div class="card-hd">
            <span>批次</span>
            <el-button v-if="activeBatchId" link type="danger" size="small" v-hasPermi="['saas:mkt:verify:manage']" @click="removeBatch">
              删除本批
            </el-button>
          </div>
        </template>
        <div class="batch-list">
          <div
            v-for="b in batches"
            :key="b.id"
            class="batch-item"
            :class="{ 'is-active': b.id === activeBatchId }"
            @click="((activeBatchId = b.id), onBatchChange())"
          >
            <div class="b-name">{{ b.name }}</div>
            <div class="b-meta">
              <el-tag size="small" type="info">{{ bizLabel(b.bizType) }}</el-tag>
              <span>{{ b.total }} 个</span>
            </div>
          </div>
          <el-empty v-if="!batches.length" description="还没有批次" :image-size="60" />
        </div>
      </el-card>

      <!-- 右：码 -->
      <el-card shadow="never" class="code-card">
        <template #header>
          <div class="card-hd">
            <div class="stat">
              <span>共 <b>{{ stat.total }}</b></span>
              <span class="ok">已核销 <b>{{ stat.used }}</b></span>
              <span>未使用 <b>{{ stat.unused }}</b></span>
              <span class="void">作废 <b>{{ stat.voided }}</b></span>
            </div>
            <div class="tools">
              <el-input v-model="keyword" placeholder="筛选码" size="small" style="width: 150px" clearable />
              <el-button link size="small" @click="copyUnused">复制未使用的码</el-button>
            </div>
          </div>
        </template>

        <el-table v-loading="loading" :data="filteredCodes" border stripe size="small" max-height="calc(100vh - 300px)">
          <el-table-column prop="code" label="核销码" width="130">
            <template #default="{ row }">
              <span class="code-text">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="usedTime" label="核销时间" width="170">
            <template #default="{ row }">{{ fmtTime(row.usedTime) }}</template>
          </el-table-column>
          <el-table-column prop="usedBy" label="核销人" min-width="120">
            <template #default="{ row }">{{ row.usedBy || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="180" align="center">
            <template #default="{ row }">
              <el-button v-if="row.status === 0" link type="warning" size="small" v-hasPermi="['saas:mkt:verify:manage']" @click="invalidate(row)">
                作废
              </el-button>
              <el-button v-if="row.status !== 1" link type="primary" size="small" v-hasPermi="['saas:mkt:verify:manage']" @click="reset(row)">
                重置
              </el-button>
              <el-button link type="danger" size="small" v-hasPermi="['saas:mkt:verify:manage']" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>

          <template #empty>
            <TableEmptyState />
          </template>
        </el-table>
        <el-empty v-if="!codes.length" description="选一个批次，或先生成核销码" :image-size="70" />
      </el-card>
    </div>

    <!-- 生成弹窗 -->
    <el-dialog v-model="genVisible" title="生成核销码" width="520px">
      <el-alert type="info" :closable="false" show-icon style="margin-bottom: 12px">
        <template #title>
          每次生成 1~10000 个，8 位大写字母+数字（已去掉 0/O/I/1 这些手抄容易错的字符）。
        </template>
      </el-alert>
      <el-form :model="genForm" label-width="100px">
        <el-form-item label="批次名称" required>
          <el-input v-model="genForm.name" placeholder="如：秋季班签到" />
        </el-form-item>
        <el-form-item label="用途">
          <el-select v-model="genForm.bizType" style="width: 200px">
            <el-option v-for="t in BIZ_TYPES" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number v-model="genForm.count" :min="1" :max="10000" style="width: 180px" />
          <span class="hint" style="margin-left: 8px">单次最多 10000</span>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="genForm.remark" placeholder="可空" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="genVisible = false">取消</el-button>
        <el-button type="primary" :loading="generating" @click="submitGenerate">生成</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* 页面级内边距交给 AppView 的 --app-content-padding 统一提供，避免与其他页面叠加成 36px */
.top-card {
  margin-bottom: 12px;
}
.hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.hd-left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.title {
  font-size: 16px;
  font-weight: 600;
  margin-right: 6px;
}
.body {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}
.batch-card {
  width: 260px;
  flex: 0 0 260px;
}
.code-card {
  flex: 1;
  min-width: 0;
}
.card-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.batch-list {
  max-height: calc(100vh - 260px);
  overflow-y: auto;
}
.batch-item {
  padding: 8px 10px;
  border-radius: 6px;
  cursor: pointer;
  margin-bottom: 6px;
  border: 1px solid transparent;
  transition: all 0.15s;
}
.batch-item:hover {
  background: var(--el-fill-color-light);
}
.batch-item.is-active {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-5);
}
.b-name {
  font-size: 13px;
  font-weight: 500;
  margin-bottom: 4px;
  word-break: break-all;
}
.b-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.stat {
  display: flex;
  gap: 14px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}
.stat b {
  color: var(--el-color-primary);
  font-size: 15px;
  margin: 0 2px;
}
.stat .ok b {
  color: var(--el-color-success);
}
.stat .void b {
  color: var(--el-color-danger);
}
.tools {
  display: flex;
  align-items: center;
  gap: 8px;
}
.code-text {
  font-family: 'SF Mono', Menlo, Consolas, monospace;
  letter-spacing: 1px;
  font-weight: 600;
}
.hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
