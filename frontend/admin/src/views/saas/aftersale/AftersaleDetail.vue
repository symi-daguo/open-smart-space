<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-drawer v-model="visible" :size="'700px'" :with-header="false" append-to-body>
    <div class="detail" v-loading="loading">
      <template v-if="detail">
        <!-- 头部：单号 + 状态，先回答「这单现在到哪一步了」 -->
        <div class="head">
          <div class="head-left">
            <div class="ticket-no">{{ detail.ticketNo }}</div>
            <div class="head-tags">
              <el-tag :type="AFTERSALE_STATUS[detail.status]?.type || 'info'" effect="dark" round>
                {{ AFTERSALE_STATUS[detail.status]?.label || '未知' }}
              </el-tag>
              <el-tag
                v-if="detail.urgency === 2"
                type="danger"
                effect="plain"
                round
              >
                紧急
              </el-tag>
              <el-tag v-if="detail.isFree" type="success" effect="plain" round>保修免费</el-tag>
              <el-tag v-if="detail.isSecondVisit" type="warning" effect="plain" round>二次上门</el-tag>
            </div>
          </div>
          <el-button class="close-btn" link @click="visible = false">
            <Icon icon="ep:close" />
          </el-button>
        </div>

        <el-descriptions :column="2" border class="block">
          <el-descriptions-item label="客户">
            {{ detail.customerName || '—' }}
            <el-tag v-if="detail.customerDeleted" size="small" type="info" class="ml-4px">已删除</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="售后类型">{{ detail.typeName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="联系人">{{ detail.contactName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="联系电话">{{ detail.contactPhone || '—' }}</el-descriptions-item>
          <el-descriptions-item label="服务地址" :span="2">{{ detail.address || '—' }}</el-descriptions-item>
          <el-descriptions-item label="来源">{{ AFTERSALE_SOURCE[detail.source]?.label || '—' }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ formatDate(detail.createTime, 'YYYY-MM-DD HH:mm') }}</el-descriptions-item>
          <el-descriptions-item label="处理人">{{ detail.assignUserName || '未派单' }}</el-descriptions-item>
          <el-descriptions-item label="关联项目">
            {{ detail.projectId ? '#' + detail.projectId : '无（独立售后）' }}
          </el-descriptions-item>
          <el-descriptions-item label="设备型号">{{ detail.deviceModel || '—' }}</el-descriptions-item>
          <el-descriptions-item label="设备序列号">{{ detail.sn || '—' }}</el-descriptions-item>
          <el-descriptions-item label="安装位置">{{ detail.installLocation || '—' }}</el-descriptions-item>
          <el-descriptions-item label="保修截止">{{ detail.warrantyEndDate || '—' }}</el-descriptions-item>
          <el-descriptions-item label="二次上门">{{ detail.isSecondVisit ? '是' : '否' }}</el-descriptions-item>
        </el-descriptions>

        <div class="block">
          <div class="block-title">问题描述</div>
          <div class="problem">{{ detail.problemDesc || '—' }}</div>
          <div v-if="detail.images?.length" class="images">
            <el-image
              v-for="(img, i) in detail.images"
              :key="i"
              :src="img"
              :preview-src-list="detail.images"
              :initial-index="i"
              fit="cover"
              class="thumb"
              preview-teleported
            />
          </div>
        </div>

        <div v-if="detail.status >= 4" class="block">
          <div class="block-title">处理结果</div>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="解决方式">{{ detail.solutionName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="费用">
              <span :class="{ free: detail.isFree }">
                {{ detail.isFree ? '免费（保修）' : '¥' + fmt(detail.feeAmount) }}
              </span>
            </el-descriptions-item>
            <el-descriptions-item label="成本">¥{{ fmt(detail.costAmount) }}</el-descriptions-item>
            <el-descriptions-item label="售后毛利">
              ¥{{ fmt(Number(detail.feeAmount || 0) - Number(detail.costAmount || 0)) }}
            </el-descriptions-item>
            <el-descriptions-item label="处理说明" :span="2">{{ detail.solutionDesc || '—' }}</el-descriptions-item>
          </el-descriptions>
        </div>

        <!-- 时间轴：这单发生过什么，按时间倒序不可能讲清楚，必须正序 -->
        <div class="block">
          <div class="block-title">流转记录</div>
          <el-timeline class="timeline">
            <el-timeline-item
              v-for="log in logs"
              :key="log.id"
              :color="AFTERSALE_ACTION[log.action]?.color || $palette['c9cad6']"
              :timestamp="formatDate(log.createTime, 'YYYY-MM-DD HH:mm')"
              placement="top"
            >
              <div class="log-title">{{ AFTERSALE_ACTION[log.action]?.label || log.action }}</div>
              <div class="log-sub">
                <span>{{ log.operatorName || '系统' }}</span>
                <span v-if="log.remark" class="log-remark">· {{ log.remark }}</span>
              </div>
            </el-timeline-item>
          </el-timeline>
          <el-empty v-if="logs.length === 0" description="暂无流转记录" :image-size="60" />
        </div>
      </template>
    </div>

    <template #footer>
      <div v-if="detail" class="footer">
        <el-button
          v-if="detail.status === 1"
          v-hasPermi="['saas:aftersale:update']"
          @click="handleEdit"
        >
          编辑
        </el-button>
        <el-button
          v-if="detail.status === 2"
          v-hasPermi="['saas:aftersale:accept']"
          :loading="acting"
          :disabled="acting"
          @click="handleAccept"
        >
          接单
        </el-button>
        <el-button
          v-if="detail.status === 3"
          v-hasPermi="['saas:aftersale:accept']"
          :loading="acting"
          :disabled="acting"
          @click="handleArrive"
        >
          已到达现场
        </el-button>
        <el-button
          v-if="detail.status === 3"
          type="primary"
          v-hasPermi="['saas:aftersale:finish']"
          @click="openFinish"
        >
          完成工单
        </el-button>
        <el-button
          v-if="detail.status === 4"
          type="success"
          v-hasPermi="['saas:aftersale:close']"
          :loading="acting"
          :disabled="acting"
          @click="handleClose"
        >
          关单
        </el-button>
        <el-button
          v-if="detail.status === 2 || detail.status === 3"
          v-hasPermi="['saas:aftersale:accept', 'saas:aftersale:assign']"
          :disabled="acting"
          @click="handleReject"
        >
          退回
        </el-button>
        <el-button
          v-if="detail.status === 1 || detail.status === 2"
          v-hasPermi="['saas:aftersale:update', 'saas:aftersale:assign']"
          :disabled="acting"
          @click="handleCancel"
        >
          取消
        </el-button>
        <el-button
          v-if="detail.status === 1"
          type="primary"
          v-hasPermi="['saas:aftersale:assign']"
          @click="openAssign"
        >
          派单
        </el-button>
      </div>
    </template>

    <!-- 派单弹窗：选一个师傅 -->
    <el-dialog v-model="assignVisible" title="派单" width="420px" append-to-body>
      <el-select v-model="assignUserId" placeholder="选择处理人" filterable class="!w-full">
        <el-option v-for="u in userOptions" :key="u.id" :label="u.nickname" :value="u.id" />
      </el-select>
      <template #footer>
        <el-button @click="assignVisible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="handleAssign">确认派单</el-button>
      </template>
    </el-dialog>

    <!-- 完成弹窗：解决方式 + 费用；费用为 0 自动算保修免费 -->
    <el-dialog v-model="finishVisible" title="完成工单" width="520px" append-to-body>
      <el-form label-width="92px">
        <el-form-item label="解决方式" required>
          <el-select v-model="finishForm.solutionId" placeholder="选择解决方式" class="!w-full">
            <el-option v-for="s in solutionOptions" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="处理说明">
          <el-input
            v-model="finishForm.solutionDesc"
            type="textarea"
            :rows="3"
            maxlength="300"
            show-word-limit
            placeholder="例如：更换温控探头，重新抽真空加氟，试机 30 分钟正常"
          />
        </el-form-item>
        <el-form-item label="本次成本">
          <el-input-number v-model="finishForm.costAmount" :min="0" :precision="2" :controls="false" class="!w-full" />
        </el-form-item>
        <el-form-item label="收取费用">
          <el-input-number v-model="finishForm.feeAmount" :min="0" :precision="2" :controls="false" class="!w-full" />
          <div class="tip">保修期内填 0，系统自动标记为「保修免费」。</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="finishVisible = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="handleFinish">确认完成</el-button>
      </template>
    </el-dialog>
  </el-drawer>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { formatDate } from '@/utils/formatTime'
import { getSimpleUserList } from '@/api/system/user'
import {
  AFTERSALE_STATUS,
  AFTERSALE_ACTION,
  AFTERSALE_SOURCE,
  getAftersale,
  getAftersaleLog,
  assignAftersale,
  acceptAftersale,
  arriveAftersale,
  finishAftersale,
  closeAftersale,
  rejectAftersale,
  cancelAftersale,
  getSolutionList
} from '@/api/saas/aftersale'

defineOptions({ name: 'SaasAftersaleDetail' })

const emit = defineEmits(['refresh', 'edit'])
const message = useMessage()

const visible = ref(false)
const loading = ref(false)
const acting = ref(false)
const detail = ref<any>(null)
const logs = ref<any[]>([])

const assignVisible = ref(false)
const assignUserId = ref<number>()
const userOptions = ref<any[]>([])

const finishVisible = ref(false)
const solutionOptions = ref<any[]>([])
const finishForm = ref({ solutionId: undefined as number | undefined, solutionDesc: '', costAmount: 0, feeAmount: 0 })

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

const load = async (id: number) => {
  loading.value = true
  try {
    detail.value = await getAftersale(id)
    logs.value = (await getAftersaleLog(id)) || []
  } finally {
    loading.value = false
  }
}

const open = async (id: number) => {
  visible.value = true
  assignVisible.value = false
  finishVisible.value = false
  detail.value = null
  logs.value = []
  await load(id)
  if (!detail.value) {
    message.warning('工单不存在或已被删除')
    visible.value = false
  }
}
defineExpose({ open })

/** 动作成功后：抽屉自己刷新 + 通知列表刷新（列表的状态卡数字也在变） */
const afterAction = async (tip: string) => {
  message.success(tip)
  await load(detail.value.id)
  emit('refresh')
}

const handleEdit = async () => {
  // 先关抽屉再开编辑弹窗，避免两个遮罩叠在一起
  const id = detail.value.id
  visible.value = false
  emit('edit', id)
}

const openAssign = async () => {
  if (userOptions.value.length === 0) {
    userOptions.value = (await getSimpleUserList()) || []
  }
  assignUserId.value = undefined
  assignVisible.value = true
}

const handleAssign = async () => {
  if (!assignUserId.value) {
    message.warning('请选择处理人')
    return
  }
  acting.value = true
  try {
    await assignAftersale({ id: detail.value.id, assignUserId: assignUserId.value })
    assignVisible.value = false
    await afterAction('已派单，等待接单')
  } finally {
    acting.value = false
  }
}

const handleAccept = async () => {
  await message.confirm('确认接单？接单后工单进入「服务中」。')
  acting.value = true
  try {
    await acceptAftersale(detail.value.id)
    await afterAction('已接单')
  } finally {
    acting.value = false
  }
}

const handleArrive = async () => {
  acting.value = true
  try {
    await arriveAftersale(detail.value.id)
    await afterAction('已登记到达时间')
  } finally {
    acting.value = false
  }
}

const openFinish = async () => {
  if (solutionOptions.value.length === 0) {
    solutionOptions.value = ((await getSolutionList()) || []).filter((s: any) => s.status === 0)
  }
  finishForm.value = { solutionId: undefined, solutionDesc: '', costAmount: 0, feeAmount: 0 }
  finishVisible.value = true
}

const handleFinish = async () => {
  if (!finishForm.value.solutionId) {
    message.warning('请选择解决方式')
    return
  }
  acting.value = true
  try {
    await finishAftersale({ id: detail.value.id, ...finishForm.value })
    finishVisible.value = false
    await afterAction('工单已完成')
  } finally {
    acting.value = false
  }
}

const handleClose = async () => {
  await message.confirm('确认关单？关单后工单归档，不能再修改。')
  acting.value = true
  try {
    await closeAftersale(detail.value.id)
    await afterAction('已关单')
  } finally {
    acting.value = false
  }
}

const handleReject = async () => {
  const { value } = await message.prompt('填写退回原因（会记入流转日志）', '退回工单')
  acting.value = true
  try {
    await rejectAftersale(detail.value.id, value)
    await afterAction('已退回待派单')
  } finally {
    acting.value = false
  }
}

const handleCancel = async () => {
  const { value } = await message.prompt('填写取消原因（会记入流转日志）', '取消工单')
  acting.value = true
  try {
    await cancelAftersale(detail.value.id, value)
    await afterAction('工单已取消')
  } finally {
    acting.value = false
  }
}

onMounted(() => {
  // 用户与解决方式都是低频小表，首次打开抽屉时再拉，不拖慢列表首屏；
  // 没有 system:user:list 权限的角色拉不到人，派单时再看空列表即可，不影响看单
  getSimpleUserList()
    .then((list) => (userOptions.value = list || []))
    .catch(() => (userOptions.value = []))
})
</script>

<style lang="scss" scoped>
.detail {
  padding: 4px 4px 12px;
  min-height: 200px;
}

.head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;

  .ticket-no {
    font-size: 20px;
    font-weight: 700;
    color: var(--text-primary, var(--color-palette-17407f));
    font-variant-numeric: tabular-nums;
  }

  .head-tags {
    margin-top: 8px;
    display: flex;
    gap: 8px;
  }

  .close-btn {
    font-size: 18px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.block {
  margin-top: 16px;

  .block-title {
    font-size: 13px;
    font-weight: 600;
    color: var(--text-primary, var(--color-palette-17407f));
    margin-bottom: 8px;
    padding-left: 8px;
    border-left: 3px solid var(--color-palette-2157ac);
  }
}

.problem {
  white-space: pre-wrap;
  line-height: 1.7;
  color: var(--text-primary, var(--color-palette-17407f));
  background: var(--surface-subtle);
  border-radius: 8px;
  padding: 12px 12px;
}

.images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;

  .thumb {
    width: 84px;
    height: 84px;
    border-radius: 8px;
  }
}

.free {
  color: var(--color-palette-10b981);
  font-weight: 600;
}

.timeline {
  padding-left: 4px;
  margin-top: 4px;

  .log-title {
    font-size: 13px;
    font-weight: 600;
    color: var(--text-primary, var(--color-palette-17407f));
  }

  .log-sub {
    margin-top: 4px;
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }

  .log-remark {
    margin-left: 4px;
  }
}

.tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.4;
}

.footer {
  display: flex;
  justify-content: flex-end;
  gap: 4px;
}
</style>
