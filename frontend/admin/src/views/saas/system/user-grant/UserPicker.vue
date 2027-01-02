<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <ContentWrap class="user-panel">
    <div class="panel-head">
      <span class="panel-title">员工</span>
      <span class="panel-count">{{ users.length }}</span>
    </div>
    <div class="user-search">
      <el-input
        v-model="keyword"
        placeholder="账号 / 姓名 / 手机号"
        clearable
        @keyup.enter="load"
        @clear="load"
      >
        <template #append>
          <el-button @click="load"><Icon icon="ep:search" /></el-button>
        </template>
      </el-input>
    </div>
    <el-scrollbar height="520px" v-loading="loading">
      <div
        v-for="user in users"
        :key="user.id"
        class="user-item"
        :class="{ active: user.id === selectedId }"
        @click="select(user)"
      >
        <div class="user-name">
          {{ user.nickname || user.username }}
          <el-tag v-if="user.status === 1" size="small" type="info">停用</el-tag>
        </div>
        <div class="user-sub">{{ user.username }}</div>
      </div>
      <el-empty v-if="!loading && users.length === 0" description="没有匹配的员工" :image-size="60" />
    </el-scrollbar>
  </ContentWrap>
</template>
<script lang="ts" setup>
import type { UserOptionVO } from '@/api/saas/system/user-grant'
import { getUserOptions } from '@/api/saas/system/user-grant'

/**
 * 授权页左侧的员工选择器
 *
 * 单独拆出来有两个原因：index.vue 会被撑到 400 行以上；以及
 * 「从哪里来」这件事只在这里处理 —— 从用户管理页跳过来会带 initialId，
 * 这个员工不一定在搜索结果前 100 条里，需要补一条占位项。
 */
defineOptions({ name: 'SaasUserGrantUserPicker' })

const props = defineProps<{
  /** 从用户管理页跳过来时带的员工编号 */
  initialId?: string | number
}>()

const emit = defineEmits(['select'])

const users = ref<UserOptionVO[]>([])
const loading = ref(false)
const keyword = ref('')
const selectedId = ref<string | number | undefined>(undefined)

const load = async () => {
  loading.value = true
  try {
    users.value = (await getUserOptions(keyword.value)) || []
    ensureSelectedVisible()
  } finally {
    loading.value = false
  }
}

/** 选中的员工不在列表里时补一条占位，否则左侧一个高亮项都没有，看起来像没选中 */
const ensureSelectedVisible = () => {
  if (!selectedId.value || users.value.some((user) => String(user.id) === String(selectedId.value))) {
    return
  }
  const placeholder: UserOptionVO = {
    id: selectedId.value,
    username: `#${selectedId.value}`,
    nickname: '当前员工'
  }
  users.value = [placeholder, ...users.value]
}

const select = (user: UserOptionVO) => {
  selectedId.value = user.id
  emit('select', user)
}

onMounted(async () => {
  selectedId.value = props.initialId
  await load()
  const initial = users.value.find((user) => String(user.id) === String(selectedId.value))
  if (initial) {
    emit('select', initial)
  }
})
</script>

<style lang="scss" scoped>
.user-panel {
  flex: 0 0 300px;
  width: 300px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.panel-title {
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.panel-count {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.user-search {
  margin-bottom: 8px;
}

.user-item {
  padding: 8px 12px;
  border-radius: 8px;
  cursor: pointer;

  &:hover {
    background: var(--el-fill-color-light, var(--color-palette-f5f7fa));
  }

  &.active {
    background: var(--el-color-primary-light-9, var(--color-palette-ecf5ff));
  }
}

.user-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  color: var(--text-primary, var(--color-palette-17407f));
}

.user-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
