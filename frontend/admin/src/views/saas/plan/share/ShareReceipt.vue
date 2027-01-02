<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="sr" :class="{ 'is-confirmed': confirmed }">
    <!-- 已确认态：告诉客户已经收到确认，不用再点一次；仍可补充疑问 / 调整 -->
    <div v-if="confirmed" class="sr-bar sr-bar--done">
      <Icon icon="mdi:check-decagram" :size="18" class="sr-bar__ok" />
      <span class="sr-bar__done-text">
        您已确认本方案<template v-if="confirmTimeText"> · {{ confirmTimeText }}</template>
      </span>
      <button type="button" class="sr-link" @click="open(2)">有疑问 / 想调整</button>
      <button type="button" class="sr-link" @click="open(4)">预约沟通</button>
    </div>

    <!-- 未确认态：客户看完随手就能给回执（确认方案是主按钮） -->
    <div v-else class="sr-bar">
      <span class="sr-bar__hint">看完方案，给设计师一个回执</span>
      <button type="button" class="sr-btn sr-btn--primary" @click="open(1)">
        <Icon icon="mdi:check-circle-outline" :size="16" class="mr-4px" />确认方案
      </button>
      <button type="button" class="sr-btn" @click="open(2)">有疑问</button>
      <button type="button" class="sr-btn" @click="open(4)">预约沟通</button>
    </div>

    <el-dialog
      v-model="dialogOpen"
      :title="dialogTitle"
      width="480px"
      append-to-body
      :close-on-click-modal="!submitting"
      @closed="resetForm"
    >
      <div class="sr-form">
        <div class="sr-form__types">
          <button
            v-for="t in TYPE_OPTIONS"
            :key="t.value"
            type="button"
            class="sr-type"
            :class="{ 'is-active': form.receiptType === t.value }"
            @click="form.receiptType = t.value"
          >
            <Icon :icon="t.icon" :size="16" class="mr-4px" />{{ t.label }}
          </button>
        </div>
        <p class="sr-form__tip">{{ tipText }}</p>

        <div class="sr-form__row">
          <label>称呼</label>
          <el-input v-model="form.contactName" maxlength="60" placeholder="怎么称呼您（可不填）" />
        </div>
        <div class="sr-form__row">
          <label>联系电话</label>
          <el-input v-model="form.contactPhone" maxlength="30" placeholder="方便设计师回电（可不填）" />
        </div>
        <div class="sr-form__row sr-form__row--area">
          <label>留言</label>
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            :placeholder="contentPlaceholder"
          />
        </div>
      </div>
      <template #footer>
        <el-button :disabled="submitting" @click="dialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">提交回执</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { submitSharedReceipt, type PlanShareReceiptType, type SharedReceiptSubmitResp } from '@/api/saas/plan/share'

defineOptions({ name: 'ShareReceipt' })

const props = withDefaults(
  defineProps<{
    token: string
    planName?: string
    /** 是否已确认（父组件来自分享公开数据 / 提交成功后的返回值） */
    confirmed?: boolean
    /** 最近一次确认时间（ISO 字符串，来自公开数据） */
    confirmTime?: string | null
  }>(),
  { planName: '', confirmed: false, confirmTime: null }
)

const emit = defineEmits<{
  (e: 'update:confirmed', v: boolean): void
  (e: 'submitted', resp: SharedReceiptSubmitResp): void
}>()

const TYPE_OPTIONS: Array<{ value: PlanShareReceiptType; label: string; icon: string }> = [
  { value: 1, label: '确认方案', icon: 'mdi:check-circle-outline' },
  { value: 2, label: '有疑问', icon: 'mdi:help-circle-outline' },
  { value: 3, label: '想调整方案', icon: 'mdi:tune-variant' },
  { value: 4, label: '预约沟通', icon: 'mdi:phone-outline' }
]

const dialogOpen = ref(false)
const submitting = ref(false)
const confirmTimeLocal = ref<string | null>(props.confirmTime || null)

const form = reactive<{
  receiptType: PlanShareReceiptType
  contactName: string
  contactPhone: string
  content: string
}>({
  receiptType: 1,
  contactName: '',
  contactPhone: '',
  content: ''
})

const dialogTitle = computed(() => {
  const t = TYPE_OPTIONS.find((x) => x.value === form.receiptType)
  return t ? `${t.label} · 回执` : '方案回执'
})

const tipText = computed(() => {
  switch (form.receiptType) {
    case 1:
      return '确认后设计师会收到回执并尽快与您联系；如对配置或报价有补充，可在下方留言。'
    case 2:
      return '把疑问写下来，设计师会逐条答复；方便的话留下电话，我们会主动联系您。'
    case 3:
      return '想改配置、换产品或调预算都可以写在这里，设计师会按您的意见出新版方案。'
    default:
      return '留下方便的联系方式，设计师会和您预约沟通时间（到店 / 上门 / 电话均可）。'
  }
})

const contentPlaceholder = computed(() => {
  switch (form.receiptType) {
    case 1:
      return '例如：方案和报价没问题，按这个推进（可不填）'
    case 2:
      return '例如：客厅灯光为什么配两路？报价里安装费怎么算？'
    case 3:
      return '例如：主卧想把空调换成风管机，预算控制在 2.5 万以内'
    default:
      return '例如：周六下午方便，希望到店聊一下方案'
  }
})

const confirmTimeText = computed(() => {
  if (!confirmTimeLocal.value) return ''
  const d = new Date(confirmTimeLocal.value)
  if (Number.isNaN(d.getTime())) return ''
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
})

const open = (type: PlanShareReceiptType) => {
  form.receiptType = type
  dialogOpen.value = true
}

const resetForm = () => {
  form.contactName = ''
  form.contactPhone = ''
  form.content = ''
}

const submit = async () => {
  if (submitting.value) return
  const phone = form.contactPhone.trim()
  // 宽松校验（与后端一致：5–30 位数字，可带 + - 括号 空格）；不填不校验
  if (phone && !/^[0-9+\-() ]{5,30}$/.test(phone)) {
    ElMessage.warning('联系电话格式不对，请填 5–30 位数字（可带 + - 空格）')
    return
  }
  submitting.value = true
  try {
    const resp = await submitSharedReceipt(props.token, {
      receiptType: form.receiptType,
      content: form.content.trim() || undefined,
      contactName: form.contactName.trim() || undefined,
      contactPhone: phone || undefined
    })
    emit('update:confirmed', Boolean(resp.confirmed))
    if (resp.confirmed) {
      confirmTimeLocal.value = resp.confirmTime || new Date().toISOString()
    }
    emit('submitted', resp)
    dialogOpen.value = false
    ElMessage.success(
      resp.receiptType === 1
        ? '已确认方案，设计师会尽快与您联系'
        : '回执已提交，设计师会尽快与您联系'
    )
  } catch (e: any) {
    ElMessage.error(e?.message || '提交失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}
</script>

<style lang="scss" scoped>
/*
 * 底部悬浮回执条（v1.0.10）
 *
 * 分享页很长（演示区 + 报价 + 整本册子），如果只放在正文某一节里，
 * 客户看嗨了直接关掉页面都不会看到「确认方案」。
 * 固定底部一条轻量操作条：不挡正文（页面底部预留 padding，见 share/index.vue），
 * 滚动到任何位置都能一键给回执。z-index 25：高于顶栏 20，低于全屏交互 PPT（PlanReader）。
 */
.sr {
  position: fixed;
  bottom: 14px;
  left: 50%;
  z-index: 25;
  width: calc(100% - 24px);
  max-width: 760px;
  transform: translateX(-50%);
}

.sr-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: center;
  padding: 10px 14px;
  font-size: 13px;
  background: var(--surface-card);
  border: 1px solid var(--border-base);
  border-radius: 14px;
  box-shadow: 0 10px 30px rgba(15, 23, 42, 0.16);
}

.sr-bar--done {
  gap: 10px;
  color: var(--text-primary);
  background: var(--surface-card);
  border-color: var(--brand-primary);
}

.sr-bar__ok {
  flex-shrink: 0;
  color: var(--brand-primary);
}

.sr-bar__done-text {
  font-weight: 600;
}

.sr-bar__hint {
  margin-right: 2px;
  color: var(--text-secondary);
}

.sr-btn {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  padding: 6px 14px;
  font-size: 13px;
  line-height: 20px;
  color: var(--text-primary);
  cursor: pointer;
  background: var(--surface-subtle);
  border: 1px solid var(--border-base);
  border-radius: 999px;
  transition: all 0.15s;

  &:hover {
    border-color: var(--brand-primary);
    color: var(--accent-text);
  }
}

.sr-btn--primary {
  font-weight: 600;
  color: var(--color-palette-ffffff);
  background: var(--brand-primary);
  border-color: var(--brand-primary);

  &:hover {
    color: var(--color-palette-ffffff);
    background: var(--brand-primary-end, var(--brand-primary));
    opacity: 0.92;
  }
}

.sr-link {
  padding: 2px 4px;
  font-size: 12px;
  color: var(--accent-text);
  cursor: pointer;
  background: none;
  border: none;

  &:hover {
    text-decoration: underline;
  }
}

/* ============ 表单 ============ */
.sr-form__types {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.sr-type {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  padding: 6px 12px;
  font-size: 13px;
  color: var(--text-regular);
  cursor: pointer;
  background: var(--surface-subtle);
  border: 1px solid var(--border-base);
  border-radius: 999px;
  transition: all 0.15s;

  &.is-active {
    font-weight: 600;
    color: var(--accent-text);
    background: var(--state-info-bg);
    border-color: var(--brand-primary);
  }
}

.sr-form__tip {
  margin: 10px 0 12px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary);
}

.sr-form__row {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-bottom: 10px;

  label {
    flex-shrink: 0;
    width: 60px;
    font-size: 13px;
    color: var(--text-regular);
  }
}

.sr-form__row--area {
  align-items: flex-start;
}

@media (max-width: 640px) {
  .sr-bar__hint {
    display: none;
  }

  .sr-btn {
    padding: 6px 12px;
  }
}

@media print {
  .sr {
    display: none !important;
  }
}
</style>