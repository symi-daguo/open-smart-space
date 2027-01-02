<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div>
    <div class="step-bar">
      <span class="step-bar__tip">
        已选 {{ modelValue.length }} / {{ allItems.length }} 个点位，合计 {{ selectedQty }} 件，¥{{ fmt(selectedAmount) }}
      </span>
      <div>
        <el-button link type="primary" @click="selectAll">全选</el-button>
        <el-button link @click="clearAll">清空</el-button>
      </div>
    </div>

    <el-empty v-if="!rooms.length" description="该方案还没有点位" />

    <el-card v-for="room in rooms" :key="room.roomName" shadow="never" class="room-card">
      <template #header>
        <div class="room-head">
          <el-checkbox
            :model-value="isRoomAllSelected(room)"
            :indeterminate="isRoomIndeterminate(room)"
            @change="(checked: boolean) => toggleRoom(room, checked)"
          >
            {{ room.roomName }}
          </el-checkbox>
          <span class="cell-sub">{{ room.items.length }} 个点位</span>
        </div>
      </template>

      <el-checkbox-group :model-value="modelValue" class="item-grid" @update:model-value="emitValue">
        <el-checkbox v-for="item in room.items" :key="item.itemId" :value="item.itemId" class="item-cell">
          <div class="item-main">
            <span>{{ item.productName }}</span>
            <el-tag v-if="item.isGift" type="warning" size="small" effect="plain" class="ml-6px">赠</el-tag>
            <el-tag v-if="item.shortage" type="danger" size="small" effect="plain" class="ml-6px">
              缺 {{ item.gapQty }}
            </el-tag>
          </div>
          <div class="cell-sub">
            {{ item.productModel || '—' }} · {{ item.pointType || '未分类' }} · ×{{ item.quantity }} ·
            ¥{{ fmt(item.finalPrice) }}
          </div>
        </el-checkbox>
      </el-checkbox-group>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ConvertRoom } from '@/api/saas/plan/convert'

defineOptions({ name: 'PlanConvertStepItem' })

const props = defineProps<{
  rooms: ConvertRoom[]
  modelValue: string[]
}>()

const emit = defineEmits(['update:modelValue'])

const fmt = (v: any) => (v == null ? '0.00' : Number(v).toFixed(2))

/** 拍平所有点位：全选与统计都基于它，避免在多处重复遍历房间 */
const allItems = computed(() => props.rooms.flatMap((room) => room.items))

const selectedQty = computed(() =>
  allItems.value.filter((i) => props.modelValue.includes(i.itemId)).reduce((sum, i) => sum + (i.quantity || 0), 0)
)
const selectedAmount = computed(() =>
  allItems.value.filter((i) => props.modelValue.includes(i.itemId)).reduce((sum, i) => sum + (i.amount || 0), 0)
)

const emitValue = (value: any[]) => emit('update:modelValue', value)

const isRoomAllSelected = (room: ConvertRoom) =>
  room.items.length > 0 && room.items.every((i) => props.modelValue.includes(i.itemId))

const isRoomIndeterminate = (room: ConvertRoom) => {
  const hit = room.items.filter((i) => props.modelValue.includes(i.itemId)).length
  return hit > 0 && hit < room.items.length
}

/** 按房间整组勾选：只增删本房间的 id，不动其他房间已选的 */
const toggleRoom = (room: ConvertRoom, checked: boolean) => {
  const ids = room.items.map((i) => i.itemId)
  const rest = props.modelValue.filter((id) => !ids.includes(id))
  emit('update:modelValue', checked ? [...rest, ...ids] : rest)
}

const selectAll = () => emit('update:modelValue', allItems.value.map((i) => i.itemId))
const clearAll = () => emit('update:modelValue', [])
</script>

<style lang="scss" scoped>
.step-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  background: var(--table-header-bg, var(--color-palette-f7f7fa));
  border-radius: 8px;
}
.step-bar__tip {
  font-size: 13px;
  color: var(--text-primary, var(--color-palette-1c1b2e));
}
.room-card {
  margin-top: 12px;
}
.room-head {
  display: flex;
  align-items: center;
  gap: 12px;
}
.item-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 4px 16px;
}
.item-cell {
  height: auto;
  align-items: flex-start;
  margin-right: 0;
  padding: 4px 0;
}
.item-main {
  display: flex;
  align-items: center;
  font-size: 13px;
}
.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 18px;
}
.ml-6px {
  margin-left: 8px;
}
</style>
