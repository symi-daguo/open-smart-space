<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="image-page">
    <!-- 左：分组树 -->
    <ContentWrap class="group-pane" :body-style="{ padding: '12px', minHeight: '520px' }">
      <div class="pane-head">
        <span class="pane-title">图片分组</span>
        <el-button
          v-hasPermi="['saas:product:image:group:create']"
          link
          type="primary"
          @click="openGroupDialog(null, 0)"
        >
          <Icon icon="ep:plus" /> 一级分组
        </el-button>
      </div>

      <el-input
        v-model="filterText"
        placeholder="搜索分组"
        clearable
        size="small"
        class="mb-10px"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>

      <el-empty v-if="treeData.length === 0" description="还没有分组" :image-size="66" />
      <el-tree
        v-else
        ref="treeRef"
        :data="treeData"
        node-key="id"
        :props="{ label: 'name', children: 'children' }"
        default-expand-all
        highlight-current
        :expand-on-click-node="false"
        :filter-node-method="filterNode"
        @node-click="handleNodeClick"
      >
        <template #default="{ data }">
          <div class="tree-node">
            <span class="tree-node__name">{{ data.name }}</span>
            <span v-if="data.totalImageCount" class="tree-node__count">
              {{ data.totalImageCount }}
            </span>
            <span class="tree-node__ops" @click.stop>
              <el-tooltip v-if="!data.parentId" content="新增子分组" placement="top">
                <el-button
                  v-hasPermi="['saas:product:image:group:create']"
                  link
                  size="small"
                  @click="openGroupDialog(null, data.id)"
                >
                  <Icon icon="ep:plus" />
                </el-button>
              </el-tooltip>
              <el-tooltip content="编辑" placement="top">
                <el-button
                  v-hasPermi="['saas:product:image:group:update']"
                  link
                  size="small"
                  @click="openGroupDialog(data)"
                >
                  <Icon icon="ep:edit" />
                </el-button>
              </el-tooltip>
              <el-tooltip content="删除" placement="top">
                <el-button
                  v-hasPermi="['saas:product:image:group:delete']"
                  link
                  size="small"
                  type="danger"
                  @click="handleDeleteGroup(data)"
                >
                  <Icon icon="ep:delete" />
                </el-button>
              </el-tooltip>
            </span>
          </div>
        </template>
      </el-tree>
    </ContentWrap>

    <!-- 右：该分组的图片 -->
    <ContentWrap class="image-pane" :body-style="{ padding: '16px', minHeight: '520px' }">
      <div class="pane-head">
        <span class="pane-title">
          {{ currentGroup ? currentGroup.name : '选择左侧分组' }}
        </span>
        <span class="pane-hint">{{ images.length }} 张图片</span>
        <el-button link type="primary" @click="loadImages">
          <Icon icon="ep:refresh" /> 刷新
        </el-button>
      </div>

      <el-empty
        v-if="!currentGroup"
        description="左边选一个分组，这里显示它的图片"
        :image-size="80"
      />
      <el-empty
        v-else-if="images.length === 0"
        description="这个分组还没有图片，去产品编辑里挂图时选上这个分组"
        :image-size="80"
      />

      <div v-else class="image-grid">
        <div v-for="item in images" :key="item.id" class="image-card">
          <span v-if="item.main" class="main-badge">主图</span>
          <div class="thumb" @click="preview(item.url)">
            <img :src="item.url" alt="" />
          </div>
          <div class="card-body">
            <div class="card-name" :title="item.productName">{{ item.productName || '—' }}</div>
            <div class="card-meta">
              <el-tag size="small" effect="plain">{{ item.imageTypeName }}</el-tag>
              <el-button
                v-hasPermi="['saas:product:image:delete']"
                link
                type="danger"
                size="small"
                @click="handleDeleteImage(item)"
              >
                删除
              </el-button>
            </div>
          </div>
        </div>
      </div>
    </ContentWrap>

    <GroupDialog ref="groupDialogRef" :tree="treeData" @success="loadTree" />
  </div>
</template>

<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { createImageViewer } from '@/components/ImageViewer'
import GroupDialog from './GroupDialog.vue'
import {
  deleteImage,
  deleteImageGroup,
  getImageGroupList,
  getImageList,
  type ProductImageGroupVO,
  type ProductImageVO
} from '@/api/saas/product/image'

defineOptions({ name: 'SaasProductImage' })

const message = useMessage()

const treeRef = ref()
const groupDialogRef = ref()
const treeData = ref<ProductImageGroupVO[]>([])
const filterText = ref('')
const currentGroup = ref<ProductImageGroupVO>()
const images = ref<ProductImageVO[]>([])

const loadTree = async () => {
  treeData.value = (await getImageGroupList()) || []
  // 分组被改名/移动后，左树重绘会让高亮丢失，这里按 id 找回当前节点
  if (currentGroup.value) {
    const found = flatten(treeData.value).find((g) => g.id === currentGroup.value?.id)
    currentGroup.value = found
    if (!found) images.value = []
  }
  await nextTick()
  if (currentGroup.value) treeRef.value?.setCurrentKey(currentGroup.value.id)
}

const flatten = (nodes: ProductImageGroupVO[]): ProductImageGroupVO[] => {
  const result: ProductImageGroupVO[] = []
  const walk = (list: ProductImageGroupVO[]) => {
    for (const n of list) {
      result.push(n)
      if (n.children?.length) walk(n.children)
    }
  }
  walk(nodes)
  return result
}

const loadImages = async () => {
  if (!currentGroup.value?.id) {
    images.value = []
    return
  }
  images.value = (await getImageList({ groupId: currentGroup.value.id })) || []
}

const handleNodeClick = (data: ProductImageGroupVO) => {
  currentGroup.value = data
  loadImages()
}

watch(filterText, (val) => {
  treeRef.value?.filter(val)
})

const filterNode = (value: string, data: ProductImageGroupVO) => {
  if (!value) return true
  return (data.name || '').includes(value)
}

const openGroupDialog = (row: ProductImageGroupVO | null, parentId?: string) => {
  groupDialogRef.value?.open(row || undefined, parentId)
}

const handleDeleteGroup = async (row: ProductImageGroupVO) => {
  // 后端的拒绝理由（还有子分组 / 还有图片）会由请求拦截器直接弹出来，这里只负责确认
  await message.delConfirm(`确定删除分组「${row.name}」吗？`)
  await deleteImageGroup(row.id!)
  message.success('分组已删除')
  if (currentGroup.value?.id === row.id) {
    currentGroup.value = undefined
    images.value = []
  }
  await loadTree()
}

const handleDeleteImage = async (item: ProductImageVO) => {
  await message.delConfirm('删除后不可恢复，确定删除这张图片吗？')
  await deleteImage(item.id!)
  message.success('已删除')
  await loadImages()
  await loadTree()
}

const preview = (url: string) => {
  createImageViewer({ zIndex: 9999999, urlList: [url] })
}

loadTree()
</script>

<style lang="scss" scoped>
.image-page {
  display: grid;
  grid-template-columns: 280px 1fr;
  gap: 12px;
  align-items: start;
}

.pane-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;

  .pane-title {
    font-size: 14px;
    font-weight: 600;
    color: var(--text-primary, var(--color-palette-17407f));
  }

  .pane-hint {
    flex: 1;
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.tree-node {
  display: flex;
  align-items: center;
  width: 100%;
  padding-right: 4px;

  &__name {
    flex: 1;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__count {
    margin-right: 8px;
    padding: 0 8px;
    font-size: 11px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
    background: var(--color-palette-f2f2f8);
    border-radius: 8px;
  }

  &__ops {
    display: none;
    align-items: center;
  }

  &:hover &__ops {
    display: inline-flex;
  }
}

.image-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(148px, 1fr));
  gap: 16px;
}

.image-card {
  position: relative;
  border: 1px solid var(--border-light, var(--color-palette-f0f0f6));
  border-radius: 8px;
  overflow: hidden;
  background: var(--color-palette-ffffff);

  &:hover {
    box-shadow: 0 4px 14px rgb(33 87 172 / 12%);
  }
}

.main-badge {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 2;
  padding: 4px 8px;
  font-size: 11px;
  color: var(--color-palette-ffffff);
  background: linear-gradient(90deg, var(--color-palette-f59e0b), var(--color-palette-f97316));
  border-bottom-right-radius: 8px;
}

.thumb {
  height: 130px;
  cursor: zoom-in;
  background: var(--color-palette-f7f7fb);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
  }
}

.card-body {
  padding: 8px 8px;
  border-top: 1px solid var(--border-light, var(--color-palette-f0f0f6));
}

.card-name {
  margin-bottom: 4px;
  overflow: hidden;
  font-size: 12px;
  color: var(--text-primary, var(--color-palette-17407f));
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
</style>
