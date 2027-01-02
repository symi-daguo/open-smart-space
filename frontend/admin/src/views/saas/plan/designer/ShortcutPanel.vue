<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    data-testid="shortcut-panel"
    title="快捷键"
    width="420px"
    :close-on-click-modal="true"
    append-to-body
    @closed="emit('close')"
  >
    <div class="shortcut-list">
      <div v-for="item in shortcuts" :key="item.keys.join(' ')" class="shortcut-row">
        <span class="shortcut-keys">
          <kbd v-for="k in item.keys" :key="k" class="shortcut-kbd">{{ k }}</kbd>
        </span>
        <span class="shortcut-desc">{{ item.desc }}</span>
      </div>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
/**
 * v1.0.13 快捷键一览面板
 *
 * 由 index.vue 监听「?」键打开，Esc 关闭；面板只做展示，不拦截键盘事件。
 */
import { computed, ref } from 'vue'

const props = defineProps<{ modelValue?: boolean }>()
const emit = defineEmits<{ (e: 'close'): void }>()

const visible = computed({
  get: () => props.modelValue ?? false,
  set: (v: boolean) => {
    if (!v) emit('close')
  }
})

interface ShortcutItem {
  keys: string[]
  desc: string
}

const shortcuts: ShortcutItem[] = [
  { keys: ['Ctrl', 'Z'], desc: '撤销上一步' },
  { keys: ['Ctrl', 'Shift', 'Z'], desc: '重做' },
  { keys: ['Ctrl', 'Y'], desc: '重做' },
  { keys: ['↑', '↓', '←', '→'], desc: '微调选中的点位 / 房间（Shift 加大步长）' },
  { keys: ['+', '='], desc: '放大画布' },
  { keys: ['-'], desc: '缩小画布' },
  { keys: ['0'], desc: '适应视图' },
  { keys: ['D'], desc: '尺寸标注模式（两点落标注）' },
  { keys: ['A'], desc: '放置 AP 点位模式' },
  { keys: ['Enter'], desc: '完成多边形绘制' },
  { keys: ['Esc'], desc: '取消当前绘制 / 关闭面板' },
  { keys: ['?'], desc: '打开 / 关闭本快捷键面板' }
]
</script>

<style lang="scss" scoped>
.shortcut-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.shortcut-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-size: 13px;
  color: var(--text-regular, var(--color-palette-4b4b5e));
}

.shortcut-keys {
  display: inline-flex;
  gap: 4px;
  flex-shrink: 0;
}

.shortcut-kbd {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 26px;
  padding: 2px 6px;
  font-size: 11px;
  font-family: inherit;
  color: var(--text-regular, var(--color-palette-4b4b5e));
  background: var(--bg-color-secondary, var(--color-palette-f5f6fa));
  border: 1px solid var(--border-color, var(--color-palette-e5e7eb));
  border-radius: 4px;
}

.shortcut-desc {
  text-align: right;
}
</style>
