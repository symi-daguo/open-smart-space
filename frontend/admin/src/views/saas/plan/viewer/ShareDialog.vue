<template>
  <el-dialog
    :model-value="modelValue"
    title="分享给客户"
    width="620px"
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
            <span v-if="item.status === 1" class="sd-item__revoked">已撤销</span>
          </div>
          <div v-if="item.remark" class="sd-item__remark">{{ item.remark }}</div>
        </div>
        <div class="sd-item__ops">
          <el-button v-if="item.status !== 1" link size="small" @click="copy(item)">复制</el-button>
          <el-button v-if="item.status !== 1" link size="small" type="danger" @click="revoke(item)">
            撤销
          </el-button>
        </div>
      </div>
      <p v-if="!loading && !list.length" class="sd-empty">还没有生成过链接</p>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createPlanShare,
  listPlanShares,
  revokePlanShare,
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

const load = async () => {
  if (!props.planId) {
    return
  }
  loading.value = true
  try {
    list.value = await listPlanShares(props.planId)
  } catch (e: any) {
    ElMessage.error(e?.message || '读取分享记录失败')
  } finally {
    loading.value = false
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
</style>
