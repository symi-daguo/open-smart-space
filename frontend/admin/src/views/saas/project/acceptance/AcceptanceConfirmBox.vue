<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="confirm-box">
    <div class="box-title"><Icon icon="ep:stamp" class="mr-5px" />确认验收结论</div>
    <el-radio-group v-model="conclusion">
      <el-radio :value="1">通过</el-radio>
      <el-radio :value="2">需整改</el-radio>
      <el-radio :value="3">不通过</el-radio>
    </el-radio-group>
    <el-input
      v-if="conclusion !== 1"
      v-model="reworkRemark"
      type="textarea"
      :rows="3"
      maxlength="500"
      class="!mt-10px"
      placeholder="整改清单（必填）：返工内容、验收标准、期限"
    />
    <el-input v-model="confirmRemark" maxlength="200" class="!mt-10px" placeholder="确认意见（可留空）" />
    <div class="box-foot">
      <el-button
        type="success"
        :loading="saving"
        @click="submit"
        v-hasPermi="['saas:project:acceptance:confirm']"
      >
        提交结论
      </el-button>
    </div>
    <div class="box-hint">
      <Icon icon="ep:info-filled" class="mr-4px" />
      通过后会回写项目状态：验收最后一个阶段 → 项目已完成，其余阶段 → 项目施工中
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { confirmAcceptance } from '@/api/saas/project'

/**
 * 验收结论区（待确认状态才渲染）
 *
 * 单独成组件的原因：结论一旦提交就是给客户看的凭据，
 * 「念一遍后果再确认」这套交互不属于「填单据」，和表单混在一个文件里最容易在改动中被删掉。
 */
defineOptions({ name: 'ProjectAcceptanceConfirmBox' })

const props = defineProps<{ acceptanceId: number; defaultRework?: string }>()
const emit = defineEmits(['success'])
const message = useMessage()

const saving = ref(false)
const conclusion = ref(1)
const reworkRemark = ref(props.defaultRework || '')
const confirmRemark = ref('')

const submit = async () => {
  if (conclusion.value !== 1 && !reworkRemark.value.trim()) {
    message.error('结论为整改/不通过时必须填写整改项')
    return
  }
  // 通过会改项目状态，所以在确认框里把「改到哪」再念一遍 —— 点错一次就是项目被标成已完成
  const tip =
    conclusion.value === 1
      ? '确认通过？通过后会回写项目状态（最后一个阶段→已完成，其余阶段→施工中），且不可撤销。'
      : '确认该结论？提交后本单进入结论态，返工需重新开一张验收单。'
  await message.confirm(tip, '确认验收结论')
  saving.value = true
  try {
    await confirmAcceptance({
      id: props.acceptanceId,
      conclusion: conclusion.value,
      reworkRemark: reworkRemark.value || undefined,
      confirmRemark: confirmRemark.value || undefined
    })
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
