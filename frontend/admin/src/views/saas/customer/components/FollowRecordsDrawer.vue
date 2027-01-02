<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-drawer
    :model-value="visible"
    :title="`跟进记录 · ${customerName || ''}`"
    size="560px"
    destroy-on-close
    @update:model-value="emit('update:visible', $event)"
  >
    <div v-loading="loading" class="follow-drawer">
      <el-timeline v-if="records.length > 0" class="follow-timeline">
        <el-timeline-item
          v-for="record in records"
          :key="record.id"
          :timestamp="formatDate(record.createTime, 'YYYY-MM-DD HH:mm')"
          placement="top"
        >
          <div class="follow-item">
            <div class="follow-main">
              <el-tag size="small" effect="plain" round>
                {{ followTypeLabel(record.followType) }}
              </el-tag>
              <span class="follow-content">{{ record.content }}</span>
            </div>
            <div class="follow-meta">
              <span v-if="record.ownerName">跟进人：{{ record.ownerName }}</span>
              <span v-if="record.nextFollowTime">
                下次跟进：{{ formatDate(record.nextFollowTime, 'YYYY-MM-DD HH:mm') }}
              </span>
              <el-button
                link
                type="danger"
                size="small"
                class="follow-delete"
                v-hasPermi="['saas:customer:update']"
                @click="handleDelete(record)"
              >
                删除
              </el-button>
            </div>
          </div>
        </el-timeline-item>
      </el-timeline>
      <el-empty v-else description="暂无跟进记录" :image-size="60" />

      <!-- 新增跟进：方式 + 内容 + 下次跟进时间 -->
      <div class="follow-form">
        <div class="form-title">新增跟进</div>
        <el-form :model="form" label-position="top">
          <el-form-item label="跟进方式">
            <el-select v-model="form.followType" class="!w-full">
              <el-option
                v-for="(v, k) in FOLLOW_TYPE"
                :key="k"
                :label="v.label"
                :value="k"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="跟进内容" required>
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="3"
              maxlength="2000"
              show-word-limit
              placeholder="本次沟通要点、客户反馈、待办事项等"
            />
          </el-form-item>
          <el-form-item label="下次跟进时间（可选）">
            <el-date-picker
              v-model="form.nextFollowTime"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              placeholder="选择下次跟进时间"
              class="!w-full"
            />
          </el-form-item>
          <el-button
            type="primary"
            :loading="submitting"
            class="!w-full"
            v-hasPermi="['saas:customer:update']"
            @click="handleSubmit"
          >
            保存跟进
          </el-button>
        </el-form>
      </div>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import {
  FOLLOW_TYPE,
  followTypeLabel,
  getFollowRecordList,
  createFollowRecord,
  deleteFollowRecord,
  type FollowRecordVO
} from '@/api/saas/customer'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'FollowRecordsDrawer' })

const props = defineProps<{
  visible: boolean
  customerId?: number
  customerName?: string
}>()

const emit = defineEmits<{
  'update:visible': [visible: boolean]
  refresh: []
}>()

const message = useMessage()
const loading = ref(false)
const submitting = ref(false)
const records = ref<FollowRecordVO[]>([])

const form = ref({
  followType: 'phone',
  content: '',
  nextFollowTime: undefined as string | undefined
})

const loadList = async () => {
  if (!props.customerId) return
  loading.value = true
  try {
    records.value = (await getFollowRecordList(props.customerId)) || []
  } finally {
    loading.value = false
  }
}

const resetForm = () => {
  form.value = { followType: 'phone', content: '', nextFollowTime: undefined }
}

const handleSubmit = async () => {
  if (!props.customerId) return
  if (!form.value.content || !form.value.content.trim()) {
    message.warning('请填写跟进内容')
    return
  }
  submitting.value = true
  try {
    await createFollowRecord({
      customerId: props.customerId,
      followType: form.value.followType,
      content: form.value.content.trim(),
      nextFollowTime: form.value.nextFollowTime
    })
    message.success('跟进记录已保存')
    resetForm()
    await loadList()
    emit('refresh')
  } finally {
    submitting.value = false
  }
}

const handleDelete = async (record: FollowRecordVO) => {
  await message.confirm('确定删除这条跟进记录吗？删除后不可恢复。')
  await deleteFollowRecord(record.id!)
  message.success('已删除')
  await loadList()
  emit('refresh')
}

watch(
  () => props.visible,
  (open) => {
    if (open) {
      resetForm()
      loadList()
    }
  }
)
</script>

<style lang="scss" scoped>
.follow-drawer {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.follow-timeline {
  padding-left: 4px;
}

.follow-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.follow-main {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.follow-content {
  color: var(--text-primary, var(--color-palette-17407f));
  line-height: 1.6;
  white-space: pre-wrap;
}

.follow-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.follow-delete {
  margin-left: auto;
}

.follow-form {
  padding-top: 8px;
  border-top: 1px solid var(--border-base, var(--color-palette-e8e8ef));
}

.form-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin-bottom: 12px;
}
</style>
