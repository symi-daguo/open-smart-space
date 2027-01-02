<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    :model-value="modelValue"
    title="分享给客户"
    width="680px"
    top="5vh"
    @update:model-value="$emit('update:modelValue', $event)"
    @open="load"
  >
    <!-- 生成区 -->
    <div class="sd-form">
      <div class="sd-form__row">
        <label>有效期</label>
        <el-select v-model="expireDays" style="width: 130px">
          <el-option :value="7" label="7 天" />
          <el-option :value="30" label="30 天" />
          <el-option :value="90" label="90 天" />
          <el-option :value="0" label="长期有效" />
        </el-select>
        <label class="ml-12px">模式</label>
        <el-select v-model="mode" style="width: 168px">
          <el-option :value="1" label="演示（只播动画）" />
          <el-option :value="2" label="验收（可控制真机）" />
        </el-select>
      </div>
      <div class="sd-form__row">
        <label>备注</label>
        <el-input v-model="remark" placeholder="例如：发给张先生看方案" maxlength="60" />
      </div>
      <!--
        两个独立开关，和「模式」解耦

        原来 allowDevice 直接绑在 mode===2 上：演示模式下客户连开关都看不到，
        点了完全没反应 —— 而「点了有反应」正是打动客户的地方。
        现在拆开：
          · 允许操作设备：客户能点，画面会响应
          · 模式决定「要不要真的动真机」：演示只改画面，验收才下发
          · 展示报价：客户拿到的本来就是报价单，默认给
      -->
      <div class="sd-form__row">
        <label>允许操作</label>
        <el-switch v-model="allowDevice" />
        <span class="sd-form__hint">
          {{ mode === 1 ? '只改画面，不动现场真机' : '会真的下发到现场设备' }}
        </span>
        <label class="ml-16px">展示报价</label>
        <el-switch v-model="allowPrice" />
        <span class="sd-form__hint">{{ allowPrice ? '客户能看到金额' : '只给方案不给价' }}</span>
      </div>
      <p class="sd-form__tip">
        <Icon icon="mdi:information-outline" :size="14" />
        <span v-if="mode === 1">
          演示模式下客户点场景、点开关，<b>画面都会响应</b>，但<b>不会真的操作现场设备</b>。
        </span>
        <span v-else>
          验收模式会把真实控制权开给客户，请只在业主本人现场核对时使用。
        </span>
      </p>
      <el-button type="primary" :loading="creating" @click="create">
        <Icon icon="mdi:link-variant" class="mr-4px" />生成链接
      </el-button>
    </div>

    <!-- 已有链接 -->
    <el-divider content-position="left">已生成的链接</el-divider>
    <div v-loading="loading" class="sd-list">
      <div v-for="item in list" :key="item.id" class="sd-item" :class="{ 'is-dead': item.status === 1 }">
        <div class="sd-item__main">
          <div class="sd-item__url">{{ urlOf(item) }}</div>
          <div class="sd-item__meta">
            <span>{{ item.mode === 1 ? '演示' : '验收' }}</span>
            <span>创建 {{ fmt(item.createTime) }}</span>
            <span v-if="item.expireTime">到期 {{ fmt(item.expireTime) }}</span>
            <span v-else>长期有效</span>
            <span>打开 {{ item.viewCount || 0 }} 次</span>
            <span v-if="item.lastViewTime">最近打开 {{ fmt(item.lastViewTime) }}</span>
            <!-- 1.0.10 客户回执摘要：分享页点「确认方案」后这里即时变为已确认 -->
            <span v-if="item.confirmed" class="sd-item__ok">已确认 · {{ fmt(item.confirmTime) }}</span>
            <span v-else-if="item.status !== 1" class="sd-item__unconfirmed">客户未确认</span>
            <span v-if="item.receiptCount">
              回执 {{ item.receiptCount }} 条<template v-if="item.pendingReceiptCount">
                · 待处理 {{ item.pendingReceiptCount }}</template
              >
            </span>
            <span v-if="item.status === 1" class="sd-item__revoked">已撤销</span>
          </div>
          <div v-if="item.remark" class="sd-item__remark">{{ item.remark }}</div>
        </div>
        <div class="sd-item__ops">
          <el-button link size="small" type="primary" @click="openActivity(item)">活动轨迹</el-button>
          <el-button v-if="item.status !== 1" link size="small" @click="copy(item)">复制</el-button>
          <el-button v-if="item.status !== 1" link size="small" type="danger" @click="revoke(item)">
            撤销
          </el-button>
        </div>
      </div>
      <p v-if="!loading && !list.length" class="sd-empty">还没有生成过链接</p>
    </div>

    <!-- 客户回执（1.0.10）：方案确认率 + 分享页提交的回执列表，可逐条标记处理 -->
    <el-divider content-position="left">客户回执与确认率</el-divider>
    <div class="sd-rc">
      <div class="sd-rc__stat">
        <div class="sd-rc__rate">
          <span class="sd-rc__rate-num">{{ rateText }}</span>
          <span class="sd-rc__rate-label">方案确认率</span>
        </div>
        <div class="sd-rc__nums">
          <span>已确认方案 <b>{{ stats.confirmedPlanTotal }}</b> / 已分享方案 <b>{{ stats.sharedPlanTotal }}</b></span>
          <span>有效链接 <b>{{ stats.shareTotal }}</b> · 累计打开 <b>{{ stats.viewTotal }}</b> 次</span>
          <span>回执 <b>{{ stats.receiptTotal }}</b> 条 · 待处理 <b>{{ stats.pendingReceiptTotal }}</b></span>
        </div>
      </div>
      <p v-if="stats.byType?.some((t) => t.count > 0)" class="sd-rc__types">
        <span v-for="t in stats.byType" :key="t.receiptType" :class="'is-t' + t.receiptType">
          {{ t.typeName }} {{ t.count }}
        </span>
      </p>
      <div v-loading="receiptLoading" class="sd-rc__list">
        <div
          v-for="r in receipts"
          :key="r.id"
          class="sd-rc__item"
          :class="{ 'is-handled': r.status === 1 }"
        >
          <div class="sd-rc__head">
            <span class="sd-rc__type" :class="'is-t' + r.receiptType">{{ r.receiptTypeName }}</span>
            <span class="sd-rc__who">
              {{ r.contactName || '未留称呼' }}<template v-if="r.contactPhone"> · {{ r.contactPhone }}</template>
            </span>
            <span class="sd-rc__time">{{ fmt(r.createTime) }}</span>
            <span v-if="r.status === 1" class="sd-rc__done">已处理</span>
            <el-button v-else link size="small" type="primary" @click="handle(r)">标记处理</el-button>
          </div>
          <div v-if="r.content" class="sd-rc__content">{{ r.content }}</div>
          <div v-if="r.status === 1 && r.handleRemark" class="sd-rc__reply">
            处理备注：{{ r.handleRemark }}（{{ fmt(r.handleTime) }}）
          </div>
        </div>
        <p v-if="!receiptLoading && !receipts.length" class="sd-empty">
          客户还没有提交回执 —— 分享页底部有「确认方案 / 有疑问 / 预约沟通」，提交后会出现在这里
        </p>
      </div>
    </div>
  </el-dialog>

  <!-- 分享活动轨迹：打开 / 翻页 / 停留 / 回执 / 设备操作时间线 -->
  <el-dialog
    v-model="activityVisible"
    data-testid="activity-timeline"
    title="分享活动轨迹"
    width="560px"
    append-to-body
  >
    <div v-loading="activityLoading">
      <div class="act-summary">
        共 {{ activitySummary.count }} 条记录 · 累计停留 {{ activitySummary.totalDwellSec }} 秒
      </div>
      <el-empty v-if="!activityLoading && !activityList.length" description="暂无活动记录" />
      <div v-for="a in activityList" :key="a.id" class="act-item">
        <div class="act-head">
          <span class="act-type" :class="`t-${a.type}`">{{ typeLabel(a.type) }}</span>
          <span class="act-time">{{ fmt(a.createTime) }}</span>
        </div>
        <div class="act-meta">
          <span v-if="a.pageNo != null">第 {{ a.pageNo }} 页</span>
          <span v-if="a.dwellMs != null">停留 {{ Math.round(Number(a.dwellMs) / 1000) }} 秒</span>
        </div>
        <div v-if="a.detail" class="act-detail">{{ a.detail }}</div>
      </div>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createPlanShare,
  getPlanShareReceiptStats,
  handlePlanShareReceipt,
  listPlanShareReceipts,
  listPlanShares,
  revokePlanShare,
  listPlanShareActivities,
  type PlanShareActivityVO,
  type PlanShareReceiptStatsVO,
  type PlanShareReceiptVO,
  type PlanShareVO
} from '@/api/saas/plan/share'
import { formatDate } from '@/utils/formatTime'

const props = defineProps<{
  modelValue: boolean
  planId: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
}>()

const loading = ref(false)
const creating = ref(false)
const list = ref<PlanShareVO[]>([])
/** 默认一周：客户看完方案有时间反馈，又不至于长期挂在外面 */
const expireDays = ref(7)
const mode = ref(1)

// ==================== 活动轨迹时间线 ====================

const activityVisible = ref(false)
const activityLoading = ref(false)
const activityList = ref<PlanShareActivityVO[]>([])
const activitySummary = ref({ count: 0, totalDwellSec: 0 })

const typeLabel = (type: string) => {
  switch (type) {
    case 'open':
      return '打开'
    case 'page':
      return '翻页'
    case 'dwell':
      return '停留'
    case 'receipt':
      return '回执'
    case 'control':
      return '设备操作'
    default:
      return type || '其他'
  }
}

const openActivity = async (item: PlanShareVO) => {
  activityVisible.value = true
  activityLoading.value = true
  activityList.value = []
  activitySummary.value = { count: 0, totalDwellSec: 0 }
  try {
    const list = await listPlanShareActivities({ shareId: item.id })
    activityList.value = list || []
    const totalDwellMs = activityList.value.reduce((s, a) => s + (Number(a.dwellMs) || 0), 0)
    activitySummary.value = {
      count: activityList.value.length,
      totalDwellSec: Math.round(totalDwellMs / 1000)
    }
  } catch {
    activityList.value = []
  } finally {
    activityLoading.value = false
  }
}
/** 客户能不能点设备（默认开：点了有反应才有说服力） */
const allowDevice = ref(true)
/** 给不给客户看报价（默认开：客户拿到的就是报价单） */
const allowPrice = ref(true)
const remark = ref('')

/**
 * 链接后缀由前端拼
 *
 * 后端不知道用户从哪个地址进来的（内网 IP / 正式域名 / 反代前缀都可能），
 * 由它拼一个只会在其中某种情况下是错的链接。
 */
const urlOf = (item: PlanShareVO) => `${window.location.origin}/share/plan/${item.token}`

const fmt = (ts?: number | null) => (ts ? formatDate(ts, 'YYYY-MM-DD HH:mm') : '—')

/** 1.0.10 客户回执与方案确认率（口径：已确认方案数 ÷ 已分享方案数 × 100%） */
const receipts = ref<PlanShareReceiptVO[]>([])
const receiptLoading = ref(false)
const stats = ref<PlanShareReceiptStatsVO>({
  planTotal: 0,
  sharedPlanTotal: 0,
  confirmedPlanTotal: 0,
  confirmRate: 0,
  shareTotal: 0,
  confirmedShareTotal: 0,
  viewTotal: 0,
  receiptTotal: 0,
  pendingReceiptTotal: 0,
  byType: []
})
const rateText = computed(() => {
  const n = Number(stats.value.confirmRate) || 0
  return `${Number.isInteger(n) ? n : n.toFixed(1)}%`
})

const load = async () => {
  if (!props.planId) {
    return
  }
  loading.value = true
  receiptLoading.value = true
  try {
    // 回执 / 统计失败不阻塞链接列表：左下链接区是主功能，回执是增强信息
    const [shares, rcpts, st] = await Promise.all([
      listPlanShares(props.planId),
      listPlanShareReceipts(props.planId).catch(() => [] as PlanShareReceiptVO[]),
      getPlanShareReceiptStats(props.planId).catch(() => null)
    ])
    list.value = shares
    receipts.value = rcpts || []
    if (st) {
      stats.value = st
    }
  } catch (e: any) {
    ElMessage.error(e?.message || '读取分享记录失败')
  } finally {
    loading.value = false
    receiptLoading.value = false
  }
}

const handle = async (r: PlanShareReceiptVO) => {
  let remark = ''
  try {
    const res = await ElMessageBox.prompt(
      '处理备注（可不填），会记录在这条回执下面，方便后续复盘。',
      `处理回执 · ${r.receiptTypeName}`,
      {
        confirmButtonText: '标记已处理',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：已电话沟通，周六上门复尺',
        inputValidator: (v: string) => !v || v.length <= 255 || '备注最多 255 字'
      }
    )
    remark = String(res.value || '').trim()
  } catch {
    return
  }
  try {
    await handlePlanShareReceipt(r.id, remark || undefined)
    ElMessage.success('已标记处理')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '处理失败')
  }
}

const copyText = async (text: string) => {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('链接已复制，可直接发给客户')
  } catch {
    // 非 https 或浏览器不给剪贴板权限时，退回到让用户自己复制
    ElMessage.warning('浏览器不允许自动复制，请手动选中链接复制')
  }
}

const create = async () => {
  creating.value = true
  try {
    const created = await createPlanShare({
      planId: props.planId,
      mode: mode.value,
      allowDevice: allowDevice.value,
      allowPrice: allowPrice.value,
      expireDays: expireDays.value,
      remark: remark.value
    })
    await load()
    await copyText(urlOf(created))
  } catch (e: any) {
    ElMessage.error(e?.message || '生成链接失败')
  } finally {
    creating.value = false
  }
}

const copy = (item: PlanShareVO) => copyText(urlOf(item))

const revoke = async (item: PlanShareVO) => {
  try {
    await ElMessageBox.confirm(
      '撤销后这个链接立刻打不开，客户那边再点会提示「链接已撤销」。已经发出去的聊天记录不会消失。',
      '撤销这条链接？',
      { type: 'warning', confirmButtonText: '撤销', cancelButtonText: '再想想' }
    )
  } catch {
    return
  }
  try {
    await revokePlanShare(item.id)
    ElMessage.success('已撤销')
    await load()
  } catch (e: any) {
    ElMessage.error(e?.message || '撤销失败')
  }
}
</script>

<style lang="scss" scoped>
.sd-form {
  padding: 12px;
  background: var(--surface-subtle);
  border-radius: 8px;
}

.sd-form__row {
  display: flex;
  gap: 6px;
  align-items: center;
  margin-bottom: 10px;

  label {
    flex-shrink: 0;
    font-size: 13px;
    color: var(--text-regular);
    /* 不换行：不加的话「备注」会被后面的输入框挤成竖排两个字 */
    white-space: nowrap;
  }
}

.sd-form__tip {
  display: flex;
  gap: 6px;
  align-items: flex-start;
  margin: 0 0 10px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary);
}

.sd-list {
  max-height: 260px;
  overflow-y: auto;
}

.sd-item {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid var(--border-light);

  &.is-dead {
    opacity: 0.5;
  }
}

.sd-item__main {
  min-width: 0;
}

.sd-item__url {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--text-primary);
  overflow-wrap: anywhere;
}

.sd-item__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-secondary);
}

.sd-item__revoked {
  color: var(--danger-text);
}

.sd-item__remark {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-placeholder);
}

.sd-item__ops {
  display: flex;
  flex-shrink: 0;
}

.sd-empty {
  padding: 18px 0;
  font-size: 12px;
  color: var(--text-placeholder);
  text-align: center;
}

/* 开关后面的小字说明，弱化处理 */
.sd-form__hint {
  margin-left: 6px;
  font-size: 12px;
  color: var(--text-secondary);
}

/* ============ 1.0.10 客户回执摘要 / 列表 ============ */
.sd-item__ok {
  color: var(--accent-text);
  font-weight: 600;
}

.sd-item__unconfirmed {
  color: var(--text-placeholder);
}

.sd-rc__stat {
  display: flex;
  gap: 16px;
  align-items: center;
  padding: 10px 12px;
  background: var(--surface-subtle);
  border-radius: 8px;
}

.sd-rc__rate {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 92px;
  padding-right: 14px;
  border-right: 1px solid var(--border-light);
}

.sd-rc__rate-num {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.1;
  color: var(--accent-text);
}

.sd-rc__rate-label {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-secondary);
}

.sd-rc__nums {
  display: flex;
  flex-direction: column;
  gap: 3px;
  font-size: 12px;
  color: var(--text-secondary);

  b {
    color: var(--text-primary);
  }
}

.sd-rc__types {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--text-secondary);
}

.sd-rc__list {
  max-height: 220px;
  margin-top: 8px;
  overflow-y: auto;
}

.sd-rc__item {
  padding: 8px 0;
  border-bottom: 1px solid var(--border-light);

  &:last-child {
    border-bottom: none;
  }

  &.is-handled {
    opacity: 0.72;
  }
}

.sd-rc__head {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
  align-items: center;
  font-size: 12px;
}

.sd-rc__type {
  padding: 0 7px;
  font-size: 11px;
  font-weight: 600;
  line-height: 18px;
  color: var(--text-secondary);
  background: var(--surface-subtle);
  border-radius: 9px;

  &.is-t1 {
    color: var(--accent-text);
    background: var(--state-info-bg);
  }

  &.is-t2 {
    color: var(--warning-text);
    background: var(--state-warning-bg);
  }

  &.is-t3 {
    color: var(--danger-text);
    background: var(--state-danger-bg);
  }

  &.is-t4 {
    color: var(--el-color-primary, var(--color-palette-409eff));
    background: rgba(64, 158, 255, 0.1);
  }
}

.sd-rc__who {
  font-weight: 600;
  color: var(--text-primary);
}

.sd-rc__time {
  margin-left: auto;
  font-size: 11px;
  color: var(--text-placeholder);
}

.sd-rc__done {
  font-size: 11px;
  color: var(--accent-text);
}

.sd-rc__content {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-regular);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.sd-rc__reply {
  margin-top: 4px;
  font-size: 11px;
  line-height: 1.5;
  color: var(--text-secondary);
}
</style>
