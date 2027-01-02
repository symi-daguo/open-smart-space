<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="confirm-box">
    <div class="box-title"><Icon icon="ep:stamp" class="mr-5px" />客户确认结论</div>
    <el-radio-group v-model="conclusion">
      <el-radio value="confirm">确认接受</el-radio>
      <el-radio value="reject">拒绝</el-radio>
    </el-radio-group>
    <el-input
      v-model="confirmRemark"
      type="textarea"
      :rows="3"
      maxlength="500"
      class="!mt-10px"
      :placeholder="conclusion === 'reject' ? '拒绝原因（可留空）' : '确认意见（可留空）'"
    />
    <div class="box-foot">
      <el-button
        type="success"
        :loading="saving"
        @click="submit"
        v-hasPermi="['saas:project:change-order:confirm']"
      >
        提交结论
      </el-button>
    </div>
    <div class="box-hint">
      <Icon icon="ep:info-filled" class="mr-4px" />
      结论提交后单据进入结论态，内容不可再改；后续如需调整请重新开变更单
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { confirmChangeOrder, rejectChangeOrder } from '@/api/saas/project/change-order'

/**
 * 变更单确认结论区（待客户确认状态才渲染）
 *
 * 结论一旦提交就是给客户看的凭据，「念一遍后果再确认」这套交互
 * 不属于「填单据」，和表单混在一个文件里最容易在改动中被删掉。
 */
defineOptions({ name: 'ProjectChangeOrderConfirmBox' })

const props = defineProps<{ orderId: number | string; orderNo?: string }>()
const emit = defineEmits(['success'])
const message = useMessage()

const saving = ref(false)
const conclusion = ref<'confirm' | 'reject'>('confirm')
const confirmRemark = ref('')

const submit = async () => {
  const tip =
    conclusion.value === 'confirm'
      ? `确认接受变更单「${props.orderNo || props.orderId}」？提交后单据进入已确认状态，内容不可再改。`
      : `确认拒绝变更单「${props.orderNo || props.orderId}」？拒绝后该变更需重新开单处理。`
  await message.confirm(tip, '确认变更单结论')
  saving.value = true
  try {
    if (conclusion.value === 'confirm') {
      await confirmChangeOrder({ id: props.orderId, confirmRemark: confirmRemark.value || undefined })
    } else {
      await rejectChangeOrder({ id: props.orderId, confirmRemark: confirmRemark.value || undefined })
    }
    message.success('结论已提交')
    emit('success')
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.confirm-box {
  margin-top: 16px;
  padding: 16px;
  border-radius: 8px;
  background: var(--surface-subtle);
  border: 1px dashed var(--color-palette-d8d6f5);
}

.box-title {
  display: flex;
  align-items: center;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
  margin-bottom: 12px;
}

.box-foot {
  margin-top: 12px;
  text-align: right;
}

.box-hint {
  display: flex;
  align-items: center;
  margin-top: 12px;
  font-size: 12px;
  color: var(--color-palette-d97706);
}
</style>
