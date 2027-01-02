<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script setup lang="ts">
/**
 * 导师评分 · 管理端
 *
 * 业务见 docs/plan/主站导师打分小程序-完整工作流程图.md。
 * 一条链路：建活动 → 加场次（选排课自动带讲师）→ 开启 2 分钟打分 → 关闭 → 开奖 →
 * 全部场次结束后结算出榜。
 *
 * 打分本身由小程序匿名提交（@PermitAll），这里只管规则与看数。
 */
import QRCode from 'qrcode'
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as Api from '@/api/saas/scoring'
import * as TeacherApi from '@/api/saas/edu/teacher'

defineOptions({ name: 'EduScoring' })

const events = ref<any[]>([])
const activeEventId = ref<number>()
const sessions = ref<any[]>([])
const results = ref<any[]>([])
const teachers = ref<any[]>([])
const loading = ref(false)
const tab = ref<'session' | 'result'>('session')

const activeEvent = computed(() => events.value.find((e) => e.id === activeEventId.value))

/**
 * 本地倒计时：后端给 remainSeconds，前端按真实时间差递减，不轮询。
 *
 * 不能用「每秒 +1 的全局秒表」：浏览器切标签页/休眠时 setInterval 会被节流甚至暂停，
 * 秒表比真实时间走得慢，倒计时就会偏大 —— 主持人以为还剩 80 秒，其实早就该关了。
 * 记下这行数据到手的时间点，之后每次都用 Date.now() 的差值算。
 */
const nowTs = ref(Date.now())
let timer: number | undefined

const remainOf = (row: any) => {
  if (row.status !== 1 || !row.remainSeconds) return 0
  // 行对象是每次 loadSessions 新建的，__at 随对象一起重置，正好当这一轮计时的起点
  if (!(row as any).__at) {
    ;(row as any).__at = Date.now()
    ;(row as any).__base = row.remainSeconds
  }
  const left = (row as any).__base - (nowTs.value - (row as any).__at) / 1000
  return Math.max(0, Math.round(left))
}
const statusText = (v: number) =>
  ({ 0: '未开始', 1: '打分中', 2: '已关闭', 3: '已抽奖', 4: '已结束' }[v] ?? '-')
const statusType = (v: number) =>
  (({ 0: 'info', 1: 'success', 2: 'warning', 3: 'primary', 4: '' }[v] ?? 'info') as any)

// ---------- 活动 ----------
const eventDialog = ref(false)
const eventForm = reactive<any>({ id: undefined, name: '', description: '', scoreSeconds: 120, remark: '' })

async function loadEvents() {
  const data: any = await Api.getEventList()
  events.value = data || []
  // 默认选「有场次的活动」：库里常留着建好却没排场的活动，若直接取第一个，
  // 进来就是「还没有场次」，看着像页面坏了。sessionCount 由活动列表接口一并返回，不额外查。
  if (!activeEventId.value && events.value.length) {
    const withSessions = events.value.find((e) => Number(e.sessionCount) > 0)
    activeEventId.value = (withSessions || events.value[0]).id
  }
}

function openEventCreate() {
  Object.assign(eventForm, { id: undefined, name: '', description: '', scoreSeconds: 120, remark: '' })
  eventDialog.value = true
}

async function submitEvent() {
  if (!eventForm.name) {
    ElMessage.warning('活动名称必填')
    return
  }
  if (eventForm.id) {
    await Api.updateEvent({ ...eventForm })
  } else {
    await Api.createEvent({ ...eventForm })
  }
  ElMessage.success('已保存')
  eventDialog.value = false
  await loadEvents()
  await loadSessions()
}

async function startEvent() {
  if (!activeEventId.value) return
  await Api.startEvent(activeEventId.value)
  ElMessage.success('活动已开始')
  await loadEvents()
}

// ---------- 场次 ----------
/**
 * 当前正在打分的场次
 *
 * 现场只允许一场在打分：主持人开错场次的话，学员会不知道该给谁打，
 * 后台也没法判断票到底属于哪一场。
 */
const scoringSession = computed(() => sessions.value.find((s) => s.status === 1))

/**
 * 这一场能不能「开启打分」
 *
 * 三个条件缺一不可，与后端开窗约束一一对应（后端也会拒，界面只是提前挡一下）：
 *   ① 当前没有别的场次在打分
 *   ② 本场还没开始过（已关闭/已抽奖的不能再开）
 *   ③ 前面的场次都已结束（不能跳过还没讲的场次）
 */
const canOpen = (row: any) => {
  if (scoringSession.value) return false
  if (row.status !== 0) return false
  return !sessions.value.some(
    (s) => (s.sessionNo ?? 0) < (row.sessionNo ?? 0) && (s.status ?? 0) < 2
  )
}

/** 不能开启的原因，直接显示在按钮位置，省得主持人去猜 */
const openBlockReason = (row: any) => {
  if (row.status === 1) return '打分中'
  if (row.status === 2) return '已关闭'
  if (row.status === 3) return '已抽奖'
  if (row.status === 4) return '已结束'
  if (scoringSession.value) return `第 ${scoringSession.value.sessionNo} 场在打分`
  const prev = sessions.value.find(
    (s) => (s.sessionNo ?? 0) < (row.sessionNo ?? 0) && (s.status ?? 0) < 2
  )
  return prev ? `第 ${prev.sessionNo} 场未结束` : ''
}

async function loadSessions() {
  if (!activeEventId.value) {
    sessions.value = []
    return
  }
  loading.value = true
  try {
    const data: any = await Api.getSessionList(activeEventId.value)
    sessions.value = data || []
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const t: any = await TeacherApi.getTeacherList()
  teachers.value = t || []
}

const sessionDialog = ref(false)
const sessionForm = reactive<any>({ id: undefined, eventId: undefined, scheduleId: undefined, teacherId: undefined, sessionNo: undefined, remark: '' })

function openSessionCreate() {
  if (!activeEventId.value) {
    ElMessage.warning('先选一个活动')
    return
  }
  Object.assign(sessionForm, {
    id: undefined,
    eventId: activeEventId.value,
    scheduleId: undefined,
    teacherId: undefined,
    sessionNo: undefined,
    remark: ''
  })
  sessionDialog.value = true
}

async function submitSession() {
  if (!sessionForm.teacherId) {
    ElMessage.warning('讲师必填')
    return
  }
  if (sessionForm.id) {
    await Api.updateSession({ ...sessionForm })
  } else {
    await Api.createSession({ ...sessionForm })
  }
  ElMessage.success('已保存')
  sessionDialog.value = false
  await loadSessions()
}

async function removeSession(row: any) {
  await ElMessageBox.confirm(`删除第 ${row.sessionNo} 场（${row.teacherName || '未命名'}）？`, '提示', {
    type: 'warning'
  })
  await Api.deleteSession(row.id)
  ElMessage.success('已删除')
  await loadSessions()
}

async function open(row: any) {
  await Api.openScoring(row.id)
  ElMessage.success('打分窗口已开启，倒计时开始')
  await loadSessions()
}

async function close(row: any) {
  await ElMessageBox.confirm('关闭后本场永久不能补打，确定？', '提示', { type: 'warning' })
  await Api.closeScoring(row.id)
  ElMessage.success('已关闭')
  await loadSessions()
}

// ---------- 打分记录 ----------
const scoreDialog = ref(false)
const scoreList = ref<any[]>([])
const scoreSession = ref<any>(null)

async function viewScores(row: any) {
  const data: any = await Api.getScoreList(row.id)
  scoreList.value = data || []
  scoreSession.value = row
  scoreDialog.value = true
}

async function invalidate(row: any) {
  const { value } = await ElMessageBox.prompt('作废原因（会留痕）', '作废这条打分', {
    inputPlaceholder: '如：现场确认是误操作'
  })
  await Api.invalidateScore(row.id, value || '后台标记异常')
  ElMessage.success('已作废')
  await viewScores(scoreSession.value)
  await loadSessions()
}

// ---------- 抽奖 ----------
const drawDialog = ref(false)
/** 本场参与抽奖的人数（= 有效票数）。开奖弹窗里给个提示，不阻塞开奖 */
const drawVoteCount = ref(0)

/** 扫码打分：文档图一要求「学员扫码进入本场打分页」，这里把该场 H5 链接生成二维码 */
const qrDialog = ref(false)
const qrImage = ref('')
const qrLink = ref('')
const qrSession = ref<any>(null)
/** 本地调试地址手机扫不到，弹窗里要明确提示 */
const qrIsLocalhost = ref(false)

async function showQr(row: any) {
  qrSession.value = row
  const origin = location.origin
  qrIsLocalhost.value = /localhost|127\.0\.0\.1/.test(origin)
  const link = `${origin}/score/index.html?sessionId=${row.id}&tenantId=${row.tenantId ?? 1}`
  qrLink.value = link
  qrImage.value = await QRCode.toDataURL(link, { width: 320, margin: 1, errorCorrectionLevel: 'M' })
  qrDialog.value = true
}

async function copyQrLink() {
  try {
    await navigator.clipboard.writeText(qrLink.value)
    ElMessage.success('打分链接已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选中链接复制')
  }
}

/**
 * 大屏转盘：新窗口打开独立投屏页。
 * 用 location.origin 而不是写死域名——本地调试与云端同一份代码，二维码那套已经踩过这个坑。
 */
function openScreen(row: any) {
  const url = `${location.origin}/draw/index.html?sessionId=${row.id}&tenantId=${row.tenantId ?? 1}`
  window.open(url, '_blank', 'noopener')
}

const drawRow = ref<any>(null)

/** 本场已经开过几次奖（一场可以抽多个礼品：一等奖/二等奖/纪念奖…） */
const drawTimes = ref(0)

async function doDraw(row: any, prizeName = '现场奖品') {
  // 提示用：本场有多少人具备抽奖资格（没打分的不在名单内，不影响本次开奖）
  drawVoteCount.value = Number(row?.voteCount || 0)
  const data: any = await Api.drawWinner(row.id, prizeName)
  drawRow.value = data
  // 记一下累计次数，弹窗里显示「本场第 N 次」，主持人知道奖品发到第几轮了
  try {
    const list: any = await Api.getDrawList(row.id)
    drawTimes.value = Array.isArray(list) ? list.length : 1
  } catch {
    drawTimes.value = 1
  }
  drawDialog.value = true
  await loadSessions()
}

/**
 * 同一场继续抽下一个礼品。
 * 候选由后端排掉已中奖的人，所以抽出来的人不会和前面几轮重复；
 * 全抽完了后端会回「本场打分的人都已经中过奖了」。
 */
async function drawAgain(row: any) {
  let prize = '现场奖品'
  try {
    const { value } = await ElMessageBox.prompt('这一轮抽什么奖品？', '继续抽奖', {
      inputValue: '现场奖品',
      confirmButtonText: '开始抽奖',
      cancelButtonText: '取消',
      inputPlaceholder: '例如：二等奖 · 保温杯',
    })
    prize = String(value || '').trim() || '现场奖品'
  } catch {
    return // 用户取消
  }
  await doDraw(row, prize)
}

/**
 * 查看本场中奖记录。
 * 自动开奖（到点自动抽）之后场次直接变「已抽奖」，没有这个入口主持就看不到中奖人。
 */
async function viewDraw(row: any) {
  const list: any = await Api.getDrawList(row.id)
  const arr = Array.isArray(list) ? list : []
  // 优先看还没确认的那条（自动抽出来等人确认的）
  // 接口按 id 倒序（最新在前），所以 arr[0] 才是最后一轮；arr[length-1] 是第一轮
  const pending = arr.find((d: any) => d.status === 0)
  const latest = pending || arr[0]
  if (!latest) {
    ElMessage.warning('本场还没有抽奖记录')
    return
  }
  drawRow.value = latest
  drawVoteCount.value = Number(row.voteCount || 0)
  drawTimes.value = arr.length
  drawDialog.value = true
}

async function confirmDraw(arrived: boolean) {
  if (!drawRow.value) return
  // 后端在「未到场弃奖」时会自动再抽一次并把新中奖者返回（流程图：自动弃奖→重新开奖）
  const next: any = await Api.confirmDraw(
    drawRow.value.id,
    arrived,
    arrived ? '现场确认到场' : '现场未到场，弃奖'
  )
  await loadSessions()
  if (!arrived && next && next.id) {
    // 抽到新人了：弹窗原地刷新，主持人不用再点一次「开奖」
    drawRow.value = next
    ElMessage.success('已弃奖，系统已自动抽出下一位')
    return
  }
  drawDialog.value = false
  ElMessage.success(arrived ? '已确认发奖' : '已弃奖；本场已无可抽候选人')
}

// ---------- 结算 ----------
async function settle() {
  if (!activeEventId.value) return
  await ElMessageBox.confirm(
    '按「有票导师最低票数」作为基准 N，剔除每人超出部分的低分票后汇总排名。可重复执行。',
    '结算并生成榜单',
    { type: 'info' }
  )
  const data: any = await Api.settleEvent(activeEventId.value)
  results.value = data || []
  tab.value = 'result'
  ElMessage.success(`结算完成，${results.value.length} 位讲师上榜`)
  await loadEvents()
}

async function loadResults() {
  if (!activeEventId.value) {
    results.value = []
    return
  }
  const data: any = await Api.getResultList(activeEventId.value)
  results.value = data || []
}

function onEventChange() {
  loadSessions()
  loadResults()
}

onMounted(async () => {
  await loadOptions()
  await loadEvents()
  await loadSessions()
  await loadResults()
  timer = window.setInterval(() => (nowTs.value = Date.now()), 1000)
})

onUnmounted(() => {
  if (timer) window.clearInterval(timer)
})
</script>

<template>
  <div class="scoring-page">
    <el-card shadow="never">
      <template #header>
        <div class="hd">
          <div class="hd-left">
            <span class="title">导师评分</span>
            <el-select
              v-model="activeEventId"
              placeholder="选择活动"
              style="width: 300px"
              @change="onEventChange"
            >
              <el-option
                v-for="e in events"
                :key="e.id"
                :label="`${e.name}（${e.sessionCount || 0} 场）`"
                :value="e.id"
              />
            </el-select>
            <el-tag v-if="activeEvent" size="small" type="info">
              场次 {{ activeEvent.sessionCount || 0 }} / 有效票 {{ activeEvent.voteCount || 0 }}
            </el-tag>
            <el-tag v-if="activeEvent?.baseN" size="small" type="warning">
              基准 N = {{ activeEvent.baseN }}
            </el-tag>
          </div>
          <div>
            <el-button @click="openEventCreate" v-hasPermi="['saas:scoring:manage']">新建活动</el-button>
            <el-button v-if="activeEvent?.status === 0" type="success" @click="startEvent" v-hasPermi="['saas:scoring:manage']">开始活动</el-button>
            <el-button type="primary" :disabled="!activeEventId" @click="settle" v-hasPermi="['saas:scoring:manage']">结算出榜</el-button>
          </div>
        </div>
      </template>

      <el-tabs v-model="tab">
        <el-tab-pane label="场次管理" name="session">
          <el-alert
            :type="scoringSession ? 'warning' : 'info'"
            :closable="false"
            show-icon
            style="margin-bottom: 12px"
          >
            <template #title>
              <template v-if="scoringSession">
                第 {{ scoringSession.sessionNo }} 场（{{ scoringSession.teacherName || '未命名' }}）正在打分，
                剩余 {{ remainOf(scoringSession) }} 秒。这一场关闭前，不能开启其他场次。
              </template>
              <template v-else>
                讲师讲完后点「开启打分」才开始计时（{{ activeEvent?.scoreSeconds || 120 }} 秒）。
                到点自动关闭、永久不能补打；同一 openid 本场只能投一票。
              </template>
            </template>
          </el-alert>

          <div class="bar">
            <el-button type="primary" size="small" @click="openSessionCreate" v-hasPermi="['saas:scoring:manage']">新增场次</el-button>
            <el-button size="small" @click="loadSessions">刷新</el-button>
          </div>

          <el-table v-loading="loading" :data="sessions" border stripe size="small">
            <el-table-column prop="sessionNo" label="场次" width="70" align="center" />
            <el-table-column prop="teacherName" label="讲师" min-width="120">
              <template #default="{ row }">{{ row.teacherName || `#${row.teacherId}` }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="voteCount" label="有效票" width="90" align="center" />
            <el-table-column label="剩余" width="90" align="center">
              <template #default="{ row }">
                <span v-if="row.status === 1" :class="{ closing: remainOf(row) <= 20 }">
                  {{ remainOf(row) }}s
                </span>
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" min-width="280" align="center">
              <template #default="{ row }">
                <el-button
                  v-if="canOpen(row)"
                  link
                  type="primary"
                  size="small"
                  v-hasPermi="['saas:scoring:manage']"
                  @click="open(row)"
                >
                  开启打分
                </el-button>
                <span v-else-if="row.status === 0" class="blocked">{{ openBlockReason(row) }}</span>
                <el-button v-if="row.status === 1" link type="warning" size="small" v-hasPermi="['saas:scoring:manage']" @click="close(row)">
                  关闭打分
                </el-button>
                <el-button
                  v-if="row.status === 2"
                  link
                  type="success"
                  size="small"
                  :disabled="!row.voteCount"
                  v-hasPermi="['saas:scoring:manage']"
                  @click="doDraw(row)"
                >
                  开奖
                </el-button>
                <el-button
                  v-if="row.status === 0 || row.status === 1"
                  link
                  size="small"
                  v-hasPermi="['saas:scoring:query']"
                  @click="showQr(row)"
                >
                  二维码
                </el-button>
                <el-button v-if="row.status === 3" link type="success" size="small" v-hasPermi="['saas:scoring:query']" @click="viewDraw(row)">
                  中奖
                </el-button>
                <el-button
                  v-if="row.status === 3"
                  link
                  type="warning"
                  size="small"
                  :disabled="!row.voteCount"
                  v-hasPermi="['saas:scoring:manage']"
                  @click="drawAgain(row)"
                >
                  继续抽奖
                </el-button>
                <el-button v-if="row.status >= 1" link type="primary" size="small" v-hasPermi="['saas:scoring:query']" @click="openScreen(row)">
                  大屏
                </el-button>
                <el-button link size="small" v-hasPermi="['saas:scoring:query']" @click="viewScores(row)">打分记录</el-button>
                <el-button link type="danger" size="small" v-hasPermi="['saas:scoring:manage']" @click="removeSession(row)">删除</el-button>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <el-empty v-if="!sessions.length" description="还没有场次，先「新增场次」" />
        </el-tab-pane>

        <el-tab-pane label="榜单" name="result">
          <div class="bar">
            <el-button size="small" @click="loadResults">刷新</el-button>
            <span class="hint">
              最终成绩 = 保留 N 张有效票的 5 维度**逐项求和**（满分 N×50，不是平均分）；0 票讲师不进榜
            </span>
          </div>
          <el-table :data="results" border stripe size="small">
            <el-table-column prop="rankNo" label="名次" width="70" align="center">
              <template #default="{ row }">
                <el-tag v-if="row.rankNo <= 3" type="danger" size="small">{{ row.rankNo }}</el-tag>
                <span v-else>{{ row.rankNo }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="teacherName" label="讲师" min-width="140" />
            <el-table-column prop="validVotes" label="有效票 K" width="100" align="center" />
            <el-table-column prop="baseN" label="基准 N" width="90" align="center" />
            <el-table-column prop="droppedVotes" label="剔除差额" width="100" align="center" />
            <!-- 五维分项总分：保留的 N 张票逐维求和，不是平均分 -->
            <el-table-column label="五维总分（保留 N 票逐项求和）" align="center">
              <el-table-column prop="d1Total" label="专业度" width="80" align="center" />
              <el-table-column prop="d2Total" label="实用性" width="80" align="center" />
              <el-table-column prop="d3Total" label="表达力" width="80" align="center" />
              <el-table-column prop="d4Total" label="课件" width="80" align="center" />
              <el-table-column prop="d5Total" label="启发性" width="80" align="center" />
            </el-table-column>
            <el-table-column prop="finalScore" label="最终成绩" width="110" align="center">
              <template #default="{ row }">
                <b>{{ row.finalScore }}</b>
              </template>
            </el-table-column>
            <el-table-column label="平均分" width="100" align="center">
              <template #default="{ row }">
                {{ row.baseN ? (row.finalScore / row.baseN / 5).toFixed(2) : '-' }}
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <el-empty v-if="!results.length" description="还没结算，点右上「结算出榜」" />
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 活动 -->
    <el-dialog v-model="eventDialog" :title="eventForm.id ? '编辑活动' : '新建活动'" width="520px">
      <el-form :model="eventForm" label-width="110px">
        <el-form-item label="活动名称" required>
          <el-input v-model="eventForm.name" placeholder="如：秋季讲师评比" />
        </el-form-item>
        <el-form-item label="每场时长">
          <el-input-number v-model="eventForm.scoreSeconds" :min="10" :max="600" style="width: 160px" />
          <span class="hint" style="margin-left: 8px">秒，原文固定 120</span>
        </el-form-item>
        <el-form-item label="活动说明">
          <el-input v-model="eventForm.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="eventDialog = false">取消</el-button>
        <el-button type="primary" @click="submitEvent" v-hasPermi="['saas:scoring:manage']">保存</el-button>
      </template>
    </el-dialog>

    <!-- 场次 -->
    <el-dialog v-model="sessionDialog" title="新增场次" width="520px">
      <el-form :model="sessionForm" label-width="110px">
        <el-form-item label="排课课次">
          <el-input v-model.number="sessionForm.scheduleId" placeholder="可空；填了会带出讲师" />
          <div class="hint">有些场合讲师临时上场、没有排课，可以留空只选讲师</div>
        </el-form-item>
        <el-form-item label="讲师" required>
          <el-select v-model="sessionForm.teacherId" filterable style="width: 100%">
            <el-option v-for="t in teachers" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="第几场">
          <el-input-number v-model="sessionForm.sessionNo" :min="1" style="width: 160px" />
          <span class="hint" style="margin-left: 8px">留空自动排到末尾</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="sessionDialog = false">取消</el-button>
        <el-button type="primary" @click="submitSession" v-hasPermi="['saas:scoring:manage']">保存</el-button>
      </template>
    </el-dialog>

    <!-- 打分记录 -->
    <el-dialog v-model="scoreDialog" :title="`打分记录 · 第 ${scoreSession?.sessionNo} 场`" :width="'min(860px, calc(100vw - 24px))'">
      <el-table :data="scoreList" border stripe size="small" max-height="460">
        <el-table-column prop="nickname" label="用户" width="130">
          <template #default="{ row }">{{ row.nickname || row.openid?.slice(0, 10) }}</template>
        </el-table-column>
        <el-table-column prop="d1Major" label="专业度" width="80" align="center" />
        <el-table-column prop="d2Practical" label="实用性" width="80" align="center" />
        <el-table-column prop="d3Expression" label="表达力" width="80" align="center" />
        <el-table-column prop="d4Courseware" label="课件" width="80" align="center" />
        <el-table-column prop="d5Inspiring" label="启发性" width="80" align="center" />
        <el-table-column prop="total" label="总分" width="80" align="center">
          <template #default="{ row }"><b>{{ row.total }}</b></template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.invalid ? 'danger' : 'success'" size="small">
              {{ row.invalid ? '已作废' : '有效' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button v-if="!row.invalid" link type="danger" size="small" v-hasPermi="['saas:scoring:manage']" @click="invalidate(row)">
              作废
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <el-empty v-if="!scoreList.length" description="这场还没有人打分" />
    </el-dialog>

    <!-- 抽奖 -->
    <el-dialog v-model="qrDialog" title="扫码打分" width="400px">
      <div class="qr-box">
        <div class="qr-title">{{ qrSession?.teacherName }} · 第 {{ qrSession?.sessionNo }} 场</div>
        <img v-if="qrImage" :src="qrImage" class="qr-img" alt="打分二维码" />
        <el-input :model-value="qrLink" readonly size="small" class="qr-link" />
        <el-button size="small" type="primary" plain @click="copyQrLink">复制链接</el-button>
        <el-alert
          v-if="qrIsLocalhost"
          type="warning"
          :closable="false"
          show-icon
          title="当前是本地地址，手机扫不到"
          description="请用局域网 IP 或正式域名打开后台，再生成二维码投屏。"
          class="qr-tip"
        />
        <div class="hint qr-hint">
          学员微信扫码进入，一人一场只能提交一次；<br />提交后才有本场抽奖资格。
        </div>
      </div>
    </el-dialog>

    <el-dialog v-model="drawDialog" title="开奖结果" width="460px">
      <div class="winner">
        <div class="winner-name">{{ drawRow?.winnerNickname || drawRow?.winnerOpenid?.slice(0, 12) }}</div>
        <div class="hint">
          奖品：{{ drawRow?.prizeName || '现场奖品' }}
          <span v-if="drawTimes > 1" style="color: var(--el-color-warning)">· 本场第 {{ drawTimes }} 次开奖</span>
        </div>
        <div class="hint">
          本场共 <b>{{ drawVoteCount }}</b> 人具备抽奖资格（已提交打分）
          <span v-if="drawVoteCount === 0" style="color: var(--el-color-danger)">— 本场还没有人打分</span>
        </div>
      </div>
      <el-alert type="warning" :closable="false" show-icon>
        确认对方在场后点「确认到场」；不在场点「未到场弃奖」，可重新开奖。
      </el-alert>
      <template #footer>
        <el-button type="danger" plain @click="confirmDraw(false)" v-hasPermi="['saas:scoring:manage']">未到场弃奖</el-button>
        <el-button type="primary" @click="confirmDraw(true)" v-hasPermi="['saas:scoring:manage']">确认到场</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.qr-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.qr-title {
  font-size: 15px;
  font-weight: 600;
}

.qr-img {
  width: 260px;
  height: 260px;
  background: var(--color-palette-ffffff);
  padding: 8px;
  border-radius: 6px;
}

.qr-link {
  width: 100%;
}

.qr-tip {
  width: 100%;
}

.qr-hint {
  text-align: center;
  line-height: 1.6;
}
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
.hint {
  font-size: 12px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}
.closing {
  color: var(--el-color-danger);
  font-weight: 600;
}
.blocked {
  font-size: 12px;
  color: var(--el-text-color-placeholder);
}
.winner {
  text-align: center;
  padding: 18px 0;
}
.winner-name {
  font-size: 26px;
  font-weight: 700;
  letter-spacing: 1px;
}
</style>
