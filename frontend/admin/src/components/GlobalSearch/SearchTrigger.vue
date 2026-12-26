<script lang="ts" setup>
import { Icon } from '@/components/Icon'
import { openGlobalSearch } from './state'

defineProps<{ color?: string }>()
</script>

<template>
  <button
    type="button"
    class="gs-trigger"
    :aria-label="'搜索'"
    @click="openGlobalSearch"
  >
    <Icon icon="ep:search" :color="color" />
  </button>
</template>

<style lang="scss" scoped>
.gs-trigger {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  background: transparent;
  border: 0;
  cursor: pointer;
}
</style>
