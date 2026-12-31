<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    文案编辑抽屉

    数据页（空间/场景/设备/户型）只给标题输入框，正文一栏直接不出现 ——
    让它能编辑却保存不上，比不让编辑更让人火大。
  -->
  <el-drawer v-model="visible" :title="drawerTitle" size="520px" append-to-body>
    <div v-if="form.type" class="de">
      <div class="de__field">
        <label>页标题</label>
        <el-input v-model="form.heading" maxlength="200" show-word-limit placeholder="这一页的标题" />
      </div>

      <el-alert
        v-if="form.editable === false"
        type="info"
        :closable="false"
        show-icon
        title="这一页的正文由系统生成"
        description="空间、场景、设备、户型四类页面按当前点位与设备实时装配，保证册子和图纸始终一致。你只需要决定标题与是否展示。"
        class="de__alert"
      />

      <template v-else>
        <div class="de__field">
          <label>副标题</label>
          <el-input v-model="form.subtitle" maxlength="200" placeholder="一行补充说明，可留空" />
        </div>

        <div class="de__field">
          <label>正文</label>
          <el-input
            v-model="form.body"
            type="textarea"
            :rows="6"
            maxlength="8000"
            show-word-limit
            placeholder="写客户看得懂的话：这套方案解决了什么、覆盖了哪些空间"
          />
        </div>

        <div class="de__field">
          <label>
            要点（一行一条）
            <span class="de__count" :class="{ 'is-over': bulletLines.length > maxBullets }">
              {{ bulletLines.length }} / 最多 {{ maxBullets }} 条
            </span>
          </label>
          <el-input
            v-model="bulletsText"
            type="textarea"
            :rows="5"
            placeholder="例如：&#10;客厅 185 ㎡ · 6 个点位&#10;主卧 42 ㎡ · 4 个点位"
          />
          <!-- 存进去却不显示，用户会以为系统丢了内容，所以当场说清楚 -->
          <p v-if="bulletLines.length > maxBullets" class="de__warn">
            超出 {{ bulletLines.length - maxBullets }} 条不会保存，请删到 {{ maxBullets }} 条以内
          </p>
        </div>

        <div class="de__field">
          <label>底部引言</label>
          <el-input v-model="form.quote" maxlength="400" placeholder="一页一句收束语，可留空" />
        </div>

        <div class="de__field">
          <label>
            讲解稿
            <span class="de__hint">只在编辑器里显示，客户看到的册子不含这一栏</span>
          </label>
          <el-input
            v-model="form.narration"
            type="textarea"
            :rows="4"
            maxlength="8000"
            placeholder="销售当面讲解时照着说的话"
          />
        </div>
      </template>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :disabled="overLimit" @click="confirm">确定</el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { DocPageVO } from '@/api/saas/plan/doc'

defineOptions({ name: 'DocPageEditor' })

const props = defineProps<{
  modelValue: boolean
  page: DocPageVO | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: [page: DocPageVO]
}>()

/** 与后端 sanitize 的上限保持一致，前端先卡住省一次失败的保存 */
const maxBullets = 8

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v)
})

const drawerTitle = computed(() =>
  props.page?.editable === false ? `改标题 · ${props.page?.label}` : `编辑 · ${props.page?.label}`
)

const form = ref<DocPageVO>({ type: '', label: '' })
const bulletsText = ref('')

const bulletLines = computed(() =>
  bulletsText.value
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
)

const overLimit = computed(() => bulletLines.value.length > maxBullets)

/**
 * 每次打开都从 page 复制一份
 *
 * 直接拿引用改的话，取消也会把改动留在页面上 —— 用户点「取消」却发现内容变了，
 * 这种小事会让人不再信任这个界面。
 */
watch(
  () => [props.modelValue, props.page] as const,
  ([open, page]) => {
    if (!open || !page) {
      return
    }
    form.value = { ...page, bullets: [...(page.bullets || [])] }
    bulletsText.value = (page.bullets || []).join('\n')
  },
  { immediate: true }
)

const confirm = () => {
  emit('confirm', {
    ...form.value,
    bullets: bulletLines.value.slice(0, maxBullets)
  })
  visible.value = false
}
</script>

<style scoped>
.de {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.de__field {
  display: flex;
  flex-direction: column;
  gap: 6px;

  label {
    display: flex;
    gap: 8px;
    align-items: baseline;
    font-size: 13px;
    font-weight: 500;
    color: var(--text-primary);
  }
}

.de__count {
  margin-left: auto;
  font-size: 11px;
  font-weight: 400;
  color: var(--text-placeholder);

  &.is-over {
    color: var(--danger-text);
  }
}

.de__hint {
  font-size: 11px;
  font-weight: 400;
  color: var(--text-placeholder);
}

.de__warn {
  margin: 0;
  font-size: 11.5px;
  color: var(--danger-text);
}

.de__alert {
  margin-bottom: 2px;
}
</style>
