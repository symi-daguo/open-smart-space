<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
/**
 * 签到抽奖 · 管理端
 *
 * 一个活动可同时开签到与抽奖：签到得积分与次数，抽奖消耗次数。
 * 奖品图标用 Iconify 的 MDI 集合（Apache 2.0 可商用），存图标名而不是图片，
 * 换图只改一个名字，也不用担心素材版权。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as Api from '@/api/saas/mkt/game'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'EduGame' })

const activities = ref<any[]>([])
const activeId = ref<number>()
const prizes = ref<any[]>([])
const draws = ref<any[]>([])
const loading = ref(false)
const tab = ref<'prize' | 'draw'>('prize')

const active = computed(() => activities.value.find((a) => a.id === activeId.value))

const TYPE_OPTIONS = [
  { value: 1, label: '只签到' },
  { value: 2, label: '只抽奖' },
  { value: 3, label: '签到 + 抽奖' }
]
const PRIZE_TYPES = [
  { value: 1, label: '实物' },
  { value: 2, label: '积分' },
  { value: 3, label: '谢谢参与' }
]
const STATUS_TEXT = { 0: '草稿', 1: '进行中', 2: '已结束' }

/** 常用图标候选：MDI 都是矢量高清、Apache 2.0 可商用 */
const ICON_HINTS = [
  'mdi:trophy-variant', 'mdi:medal', 'mdi:cup', 'mdi:notebook', 'mdi:star-circle',
  'mdi:star-circle-outline', 'mdi:ticket-percent', 'mdi:key-chain-variant',
  'mdi:emoticon-sad-outline', 'mdi:gift', 'mdi:wallet-giftcard', 'mdi:crown'
]

const fmtTime = (v: any) => {
  if (!v) return '-'
  const n = Number(v)
  const d = Number.isFinite(n) && n > 1_000_000_000_000 ? new Date(n) : new Date(v as any)
  return isNaN(d.getTime()) ? String(v) : formatDate(d)
}

async function loadActivities() {
  const data: any = await Api.getActivityList()
  activities.value = data || []
  if (!activeId.value && activities.value.length) {
    activeId.value = activities.value[0].id
  }
}

async function loadDetail() {
  if (!activeId.value) {
    prizes.value = []
    draws.value = []
    return
  }
  loading.value = true
  try {
    const [p, d]: any[] = await Promise.all([
      Api.getPrizeList(activeId.value),
      Api.getDrawList(activeId.value, 100)
    ])
    prizes.value = p || []
    draws.value = d || []
  } finally {
    loading.value = false
  }
}

function onActivityChange() {
  loadDetail()
}

// ---------- 活动 ----------
const actVisible = ref(false)
const actForm = reactive<any>({ id: undefined, name: '', type: 3, signPoints: 5, drawCost: 0, streakBonus: '{"3":10,"7":30}', startDate: '', endDate: '', remark: '' })

function openActivity() {
  Object.assign(actForm, {
    id: undefined, name: '', type: 3, signPoints: 5, drawCost: 0,
    streakBonus: '{"3":10,"7":30}', startDate: '', endDate: '', remark: ''
  })
  actVisible.value = true
}

async function submitActivity() {
  if (!actForm.name) {
    ElMessage.warning('活动名称必填')
    return
  }
  const payload: any = { ...actForm }
  if (!payload.startDate) delete payload.startDate
  if (!payload.endDate) delete payload.endDate
  await Api.createActivity(payload)
  ElMessage.success('活动已创建，已自动带 8 个默认奖品')
  actVisible.value = false
  await loadActivities()
  activeId.value = activities.value.length ? activities.value[0].id : undefined
  await loadDetail()
}

async function toggleStatus() {
  if (!active.value) return
  const next = active.value.status === 1 ? 2 : 1
  await Api.updateActivityStatus(active.value.id, next)
  ElMessage.success(next === 1 ? '活动已开始' : '活动已结束')
  await loadActivities()
}

// ---------- 奖品 ----------
const prizeVisible = ref(false)
const prizeForm = reactive<any>({ id: undefined, activityId: undefined, name: '', prizeType: 1, points: 0, total: 0, weight: 100, iconName: '', status: 1 })

function openPrize(row?: any) {
  if (!activeId.value) {
    ElMessage.warning('先选一个活动')
    return
  }
  if (row) {
    Object.assign(prizeForm, { ...row })
  } else {
    Object.assign(prizeForm, {
      id: undefined, activityId: activeId.value, name: '', prizeType: 1,
      points: 0, total: 1, weight: 10, iconName: 'mdi:gift', status: 1
    })
  }
  prizeVisible.value = true
}

async function submitPrize() {
  if (!prizeForm.name) {
    ElMessage.warning('奖品名称必填')
    return
  }
  if (prizeForm.id) {
    await Api.updatePrize({ ...prizeForm })
  } else {
    await Api.createPrize({ ...prizeForm })
  }
  ElMessage.success('已保存')
  prizeVisible.value = false
  await loadDetail()
}

async function removePrize(row: any) {
  await ElMessageBox.confirm(`删除奖品「${row.name}」？`, '提示', { type: 'warning' })
  await Api.deletePrize(row.id)
  ElMessage.success('已删除')
  await loadDetail()
}

const totalWeight = computed(() => prizes.value.reduce((s, p) => s + (p.weight || 0), 0))
/** 权重占比，只是给运营一个直观参考；真实概率还受库存影响 */
const weightPct = (w: number) => (totalWeight.value ? ((w / totalWeight.value) * 100).toFixed(1) + '%' : '-')

onMounted(async () => {
  await loadActivities()
  await loadDetail()
})
</script>

<template>
  <div class="game-page">
    <el-card shadow="never">
      <template #header>
        <div class="hd">
          <div class="hd-left">
            <span class="title">签到抽奖</span>
            <el-select v-model="activeId" placeholder="选择活动" style="width: 240px" @change="onActivityChange">
              <el-option v-for="a in activities" :key="a.id" :label="a.name" :value="a.id" />
            </el-select>
            <el-tag v-if="active" size="small" :type="active.status === 1 ? 'success' : 'info'">
              {{ STATUS_TEXT[active.status] || '-' }}
            </el-tag>
            <el-tag v-if="active" size="small" type="warning">
              权重合计 {{ totalWeight }}
            </el-tag>
          </div>
          <div>
            <el-button @click="openActivity" v-hasPermi="['saas:mkt:game:manage']">新建活动</el-button>
            <el-button v-if="active" :type="active.status === 1 ? 'danger' : 'success'" v-hasPermi="['saas:mkt:game:manage']" @click="toggleStatus">
              {{ active.status === 1 ? '结束活动' : '开始活动' }}
            </el-button>
          </div>
        </div>
      </template>

      <el-alert type="info" :closable="false" show-icon style="margin-bottom: 12px">
        <template #title>
          签到一次得 {{ active?.signPoints || 1 }} 积分的 1 次抽奖机会；抽奖按权重轮盘，
          权重是相对值不是百分比（改一个不用凑别的）。奖品图标用的是开源图标库 MDI，可商用。
        </template>
      </el-alert>

      <el-tabs v-model="tab">
        <el-tab-pane label="奖品设置" name="prize">
          <div class="bar">
            <el-button type="primary" size="small" @click="openPrize()" v-hasPermi="['saas:mkt:game:manage']">新增奖品</el-button>
            <el-button size="small" @click="loadDetail">刷新</el-button>
          </div>
          <el-table v-loading="loading" :data="prizes" border stripe size="small">
            <el-table-column label="图标" width="70" align="center">
              <template #default="{ row }">
                <div class="icon-cell">
                  <Icon v-if="row.iconName" :icon="row.iconName" :size="26" />
                  <span v-else class="no-icon">—</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="name" label="奖品" min-width="150" />
            <el-table-column label="类型" width="90" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="row.prizeType === 3 ? 'info' : row.prizeType === 2 ? 'warning' : 'success'">
                  {{ PRIZE_TYPES.find((t) => t.value === row.prizeType)?.label || '-' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="points" label="积分" width="80" align="center">
              <template #default="{ row }">{{ row.prizeType === 2 ? row.points : '-' }}</template>
            </el-table-column>
            <el-table-column label="库存" width="110" align="center">
              <template #default="{ row }">
                <span v-if="row.total === 0" class="unlimited">不限量</span>
                <span v-else :class="{ empty: row.remaining <= 0 }">{{ row.remaining }} / {{ row.total }}</span>
              </template>
            </el-table-column>
            <el-table-column label="权重" width="110" align="center">
              <template #default="{ row }">{{ row.weight }}（{{ weightPct(row.weight) }}）</template>
            </el-table-column>
            <el-table-column prop="iconName" label="图标名" min-width="180" show-overflow-tooltip />
            <el-table-column label="操作" width="130" align="center">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openPrize(row)" v-hasPermi="['saas:mkt:game:manage']">编辑</el-button>
                <el-button link type="danger" size="small" @click="removePrize(row)" v-hasPermi="['saas:mkt:game:manage']">删除</el-button>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <el-empty v-if="!prizes.length" description="还没有奖品，新建活动会自动带 8 个默认奖品" :image-size="70" />
        </el-tab-pane>

        <el-tab-pane label="中奖记录" name="draw">
          <div class="bar">
            <el-button size="small" @click="loadDetail">刷新</el-button>
          </div>
          <el-table :data="draws" border stripe size="small" max-height="520">
            <el-table-column prop="prizeName" label="奖品" min-width="160" />
            <el-table-column label="用户" min-width="180">
              <template #default="{ row }">{{ row.openid?.slice(0, 14) }}</template>
            </el-table-column>
            <el-table-column prop="points" label="积分" width="80" align="center">
              <template #default="{ row }">{{ row.points || '-' }}</template>
            </el-table-column>
            <el-table-column label="时间" width="170">
              <template #default="{ row }">{{ fmtTime(row.createTime) }}</template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <el-empty v-if="!draws.length" description="还没有中奖记录" :image-size="70" />
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 新建活动 -->
    <el-dialog v-model="actVisible" title="新建活动" width="560px">
      <el-form :model="actForm" label-width="110px">
        <el-form-item label="活动名称" required>
          <el-input v-model="actForm.name" placeholder="如：秋季班签到抽奖" />
        </el-form-item>
        <el-form-item label="玩法">
          <el-select v-model="actForm.type" style="width: 200px">
            <el-option v-for="t in TYPE_OPTIONS" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="每日签到积分">
          <el-input-number v-model="actForm.signPoints" :min="1" style="width: 140px" />
          <span class="hint" style="margin-left: 8px">同时送 1 次抽奖机会</span>
        </el-form-item>
        <el-form-item label="连签加成">
          <el-input v-model="actForm.streakBonus" placeholder='{"3":10,"7":30}' />
          <div class="hint">JSON：连签第 3 天额外 10 分、第 7 天额外 30 分</div>
        </el-form-item>
        <el-form-item label="抽奖消耗积分">
          <el-input-number v-model="actForm.drawCost" :min="0" style="width: 140px" />
          <span class="hint" style="margin-left: 8px">0 表示只消耗次数</span>
        </el-form-item>
        <el-form-item label="起止日期">
          <el-date-picker v-model="actForm.startDate" type="date" value-format="YYYY-MM-DD" placeholder="开始" style="width: 160px" />
          <span style="margin: 0 6px">~</span>
          <el-date-picker v-model="actForm.endDate" type="date" value-format="YYYY-MM-DD" placeholder="结束" style="width: 160px" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="actVisible = false">取消</el-button>
        <el-button type="primary" @click="submitActivity">创建</el-button>
      </template>
    </el-dialog>

    <!-- 奖品编辑 -->
    <el-dialog v-model="prizeVisible" :title="prizeForm.id ? '编辑奖品' : '新增奖品'" width="560px">
      <el-form :model="prizeForm" label-width="110px">
        <el-form-item label="奖品名称" required>
          <el-input v-model="prizeForm.name" placeholder="如：一等奖 保温杯" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="prizeForm.prizeType" style="width: 160px">
            <el-option v-for="t in PRIZE_TYPES" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="prizeForm.prizeType === 2" label="积分">
          <el-input-number v-model="prizeForm.points" :min="1" style="width: 140px" />
        </el-form-item>
        <el-form-item label="库存数量">
          <el-input-number v-model="prizeForm.total" :min="0" style="width: 140px" />
          <span class="hint" style="margin-left: 8px">0 表示不限量（积分奖与谢谢参与）</span>
        </el-form-item>
        <el-form-item label="权重">
          <el-input-number v-model="prizeForm.weight" :min="1" :max="1000" style="width: 140px" />
          <span class="hint" style="margin-left: 8px">相对值，占比 {{ weightPct(prizeForm.weight) }}</span>
        </el-form-item>
        <el-form-item label="图标">
          <el-input v-model="prizeForm.iconName" placeholder="mdi:cup">
            <template #prepend>
              <Icon v-if="prizeForm.iconName" :icon="prizeForm.iconName" :size="18" />
              <span v-else>图标</span>
            </template>
          </el-input>
          <div class="hint">
            用开源图标名（MDI，Apache 2.0 可商用）。常用：
            <el-tag
              v-for="i in ICON_HINTS"
              :key="i"
              size="small"
              class="icon-tag"
              @click="prizeForm.iconName = i"
            >
              <Icon :icon="i" :size="14" /> {{ i.replace('mdi:', '') }}
            </el-tag>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="prizeVisible = false">取消</el-button>
        <el-button type="primary" @click="submitPrize">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* 页面级内边距交给 AppView 的 --app-content-padding 统一提供，避免与其他页面叠加成 36px */
.hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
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
}
.bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.icon-cell {
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--el-color-primary);
}
.no-icon {
  color: var(--el-text-color-placeholder);
}
.unlimited {
  color: var(--el-color-success);
  font-size: 12px;
}
.empty {
  color: var(--el-color-danger);
  font-weight: 600;
}
.hint {
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}
.icon-tag {
  margin: 2px 4px 2px 0;
  cursor: pointer;
}
</style>
