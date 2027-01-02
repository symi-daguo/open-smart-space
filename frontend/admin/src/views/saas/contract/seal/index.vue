<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="seal-page">
    <ContentWrap>
      <div class="toolbar">
        <div class="toolbar-tip">
          印章用于合同签署盖章；建议上传透明背景 PNG（正方形 200~400px），盖出来边缘才干净
        </div>
        <div class="toolbar-actions">
          <el-button @click="getList"><Icon icon="ep:refresh" class="mr-5px" />刷新</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm()"
            v-hasPermi="['saas:contract:seal:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" />新增印章
          </el-button>
        </div>
      </div>
    </ContentWrap>

    <ContentWrap v-loading="loading">
      <el-empty
        v-if="!loading && list.length === 0"
        description="还没有印章，先上传一枚企业公章"
      />
      <div v-else class="seal-grid">
        <div
          v-for="seal in list"
          :key="seal.id"
          class="seal-card"
          :class="{ 'is-default': seal.isDefault }"
        >
          <div class="seal-thumb">
            <img
              v-if="seal.imageUrl"
              :src="seal.imageUrl"
              :style="{ opacity: (seal.opacity ?? 100) / 100 }"
              alt=""
            />
            <Icon v-else icon="ep:picture" :size="30" />
            <span v-if="seal.isDefault" class="default-badge">默认</span>
          </div>

          <div class="seal-name" :title="seal.name">{{ seal.name }}</div>
          <div class="seal-meta">
            <el-tag size="small" effect="plain">{{ SEAL_TYPE[seal.type] || '未分类' }}</el-tag>
            <span class="seal-dim">
              {{ seal.width && seal.height ? `${seal.width}×${seal.height}` : '尺寸未知' }}
            </span>
          </div>

          <div class="seal-actions">
            <el-button
              link
              type="primary"
              :disabled="seal.isDefault"
              @click="handleSetDefault(seal)"
              v-hasPermi="['saas:contract:seal:update']"
            >
              {{ seal.isDefault ? '当前默认' : '设为默认' }}
            </el-button>
            <el-button
              link
              type="primary"
              @click="openForm(seal)"
              v-hasPermi="['saas:contract:seal:update']"
            >
              编辑
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(seal)"
              v-hasPermi="['saas:contract:seal:delete']"
            >
              删除
            </el-button>
          </div>
        </div>
      </div>
    </ContentWrap>

    <SealForm ref="formRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { SEAL_TYPE, deleteSeal, getSealList, setDefaultSeal, type SealVO } from '@/api/saas/contract'
import SealForm from './SealForm.vue'

defineOptions({ name: 'SaasContractSeal' })

useTitle('电子印章')

const message = useMessage()
const loading = ref(false)
const list = ref<SealVO[]>([])
const formRef = ref()

const getList = async () => {
  loading.value = true
  try {
    list.value = await getSealList()
  } finally {
    loading.value = false
  }
}

const openForm = (seal?: SealVO) => {
  formRef.value.open(seal)
}

/** 默认章互斥由后端保证，前端只负责把最新列表刷回来 */
const handleSetDefault = async (seal: SealVO) => {
  await setDefaultSeal(seal.id as number)
  message.success(`「${seal.name}」已设为默认印章`)
  await getList()
}

const handleDelete = async (seal: SealVO) => {
  await message.delConfirm(`确定删除印章「${seal.name}」吗？已签署的合同不受影响。`)
  await deleteSeal(seal.id as number)
  message.success('删除成功')
  await getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.seal-page {
  display: flex;
  flex-direction: column;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.toolbar-tip {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  line-height: 1.6;
}

.seal-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(208px, 1fr));
  gap: 16px;
}

.seal-card {
  border: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  border-radius: 8px;
  padding: 12px;
  background: var(--surface-card, var(--color-palette-ffffff));
  transition: border-color 0.2s, box-shadow 0.2s;

  &:hover {
    border-color: var(--brand-primary, var(--color-palette-2157ac));
    box-shadow: 0 4px 14px rgb(33 87 172 / 8%);
  }

  &.is-default {
    border-color: var(--brand-primary, var(--color-palette-2157ac));
  }
}

/* 棋盘格底：印章是透明 PNG，纯白底看不出透明区域是否抠干净 */
.seal-thumb {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 128px;
  border-radius: 8px;
  overflow: hidden;
  color: var(--text-placeholder, var(--color-palette-a8a8b8));
  background-color: var(--color-palette-ffffff);
  background-image: linear-gradient(45deg, var(--color-palette-f2f2f7) 25%, transparent 25%),
    linear-gradient(-45deg, var(--color-palette-f2f2f7) 25%, transparent 25%),
    linear-gradient(45deg, transparent 75%, var(--color-palette-f2f2f7) 75%),
    linear-gradient(-45deg, transparent 75%, var(--color-palette-f2f2f7) 75%);
  background-size: 16px 16px;
  background-position: 0 0, 0 8px, 8px -8px, -8px 0;

  img {
    max-width: 100%;
    max-height: 100%;
    object-fit: contain;
  }
}

.default-badge {
  position: absolute;
  top: 6px;
  right: 6px;
  padding: 4px 8px;
  border-radius: 8px;
  font-size: 11px;
  line-height: 18px;
  color: var(--color-palette-ffffff);
  background: var(--brand-gradient, linear-gradient(135deg, var(--color-palette-2157ac), var(--color-palette-2e6bd6)));
}

.seal-name {
  margin-top: 12px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.seal-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}

.seal-dim {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  font-variant-numeric: tabular-nums;
}

.seal-actions {
  display: flex;
  align-items: center;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--border-subtle, var(--color-palette-f0f0f5));
}
</style>
