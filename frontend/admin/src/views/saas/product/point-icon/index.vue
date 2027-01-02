<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="point-icon-page">
    <!-- ============ 筛选 ============ -->
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="72px">
        <el-form-item label="名称">
          <el-input
            v-model="queryParams.name"
            placeholder="图标名关键字"
            clearable
            class="!w-160px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="标识">
          <el-input
            v-model="queryParams.iconKey"
            placeholder="如 light"
            clearable
            class="!w-150px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="queryParams.pointType" placeholder="全部" clearable class="!w-120px">
            <el-option v-for="t in POINT_TYPE_OPTIONS" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            v-hasPermi="['saas:product:point-icon:create']"
            @click="openForm()"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增图标
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <!-- ============ 图标库 ============ -->
    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 个图标
          <span class="sub-hint">
            按点位类型分组。<b>标识</b>是方案设计器认图标的依据，产品表单里选的就是这里的一项
          </span>
        </div>
      </div>

      <!-- 错误态：不允许静默显示空网格 —— 那会被当成「图标都被删了」 -->
      <el-alert
        v-if="loadError"
        type="error"
        :closable="false"
        show-icon
        class="mb-12px"
        title="图标加载失败"
      >
        <div>{{ loadError }}</div>
        <el-button link type="primary" @click="getList">重试</el-button>
      </el-alert>

      <div v-loading="loading" class="icon-body">
        <el-empty
          v-if="!loading && !loadError && groups.length === 0"
          :image-size="90"
          description="还没有图标，点右上角「新增图标」建第一个"
        />

        <section v-for="group in groups" :key="group.type" class="type-group">
          <div class="type-title">
            {{ group.label }}
            <span class="type-count">{{ group.items.length }}</span>
          </div>
          <div class="icon-grid">
            <div v-for="icon in group.items" :key="icon.id" class="icon-card">
              <div class="icon-thumb">
                <!--
                  图标库 135 条数据只有 icon_key（mdi:ceiling-light 这种），没有 image_url，
                  原来只认 imageUrl/svgContent → 全部都渲染成占位方块（页面上看起来"没图标"）。
                  这里改成 iconKey 优先走 Iconify（离线子集已在 iconifyOffline.ts 注册），
                  图片/SVG 作为后备。
                -->
                <Icon v-if="icon.iconKey" :icon="icon.iconKey" :size="30" />
                <img v-else-if="previewUrl(icon)" :src="previewUrl(icon)" alt="" />
                <el-icon v-else :size="24" color="var(--color-palette-b1b3c0)"><Picture /></el-icon>
                <span v-if="icon.enabled === false" class="disabled-flag">停用</span>
              </div>
              <div class="icon-name" :title="icon.name">{{ icon.name }}</div>
              <div class="icon-key" :title="icon.iconKey">{{ icon.iconKey }}</div>
              <div class="icon-actions">
                <el-button
                  link
                  type="primary"
                  v-hasPermi="['saas:product:point-icon:update']"
                  @click="openForm(icon)"
                >
                  编辑
                </el-button>
                <el-button
                  link
                  type="danger"
                  v-hasPermi="['saas:product:point-icon:delete']"
                  @click="handleDelete(icon)"
                >
                  删除
                </el-button>
              </div>
            </div>
          </div>
        </section>

        <div v-if="total > PAGE_SIZE" class="page-more">
          只显示前 {{ PAGE_SIZE }} 个图标，共 {{ total }} 个 —— 请用筛选缩小范围
        </div>
      </div>
    </ContentWrap>

    <PointIconForm ref="formRef" @success="getList" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Picture } from '@element-plus/icons-vue'
import { useTitle } from '@/hooks/web/useTitle'
import {
  POINT_TYPE_OPTIONS,
  deletePointIcon,
  getPointIconPage,
  pointTypeLabel,
  type PointIconVO
} from '@/api/saas/product/pointIcon'
import PointIconForm from './PointIconForm.vue'

defineOptions({ name: 'SaasPointIcon' })

useTitle('点位图标库')

const message = useMessage()

/** 图标是「几十条」量级的主数据，一次拉完客户端分组；超过这个数就该用筛选了 */
const PAGE_SIZE = 200

const loading = ref(true)
const loadError = ref('')
const list = ref<PointIconVO[]>([])
const total = ref(0)
const formRef = ref()

const queryParams = reactive({
  name: undefined as string | undefined,
  iconKey: undefined as string | undefined,
  pointType: undefined as number | undefined
})

/**
 * 按点位类型分组
 *
 * 顺序固定按 1 灯 → 8 其他，不按数据里出现的顺序：
 * 每次打开页面顺序都不一样的话，找图标只能靠肉眼扫全屏。
 */
const groups = computed(() => {
  const buckets = new Map<number, PointIconVO[]>()
  for (const icon of list.value) {
    const type = icon.pointType ?? 8
    if (!buckets.has(type)) buckets.set(type, [])
    buckets.get(type)!.push(icon)
  }
  return POINT_TYPE_OPTIONS.filter((t) => buckets.has(t.value)).map((t) => ({
    type: t.value,
    label: t.label || pointTypeLabel(t.value),
    items: buckets.get(t.value)!
  }))
})

/** 图片优先；没有图片时把 SVG 源码内联成 data URI（后端允许只填 svg_content） */
const previewUrl = (icon: PointIconVO): string => {
  if (icon.imageUrl) return icon.imageUrl
  if (icon.svgContent && icon.svgContent.trim().startsWith('<svg')) {
    return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(icon.svgContent)
  }
  return ''
}

const getList = async () => {
  loading.value = true
  loadError.value = ''
  try {
    const data = await getPointIconPage({ pageNo: 1, pageSize: PAGE_SIZE, ...queryParams })
    list.value = data?.list || []
    total.value = data?.total || 0
  } catch (e: any) {
    // 明确区分「加载失败」和「一个图标都没有」：两者都显示空网格的话，
    // 用户会以为图标被删光了，然后去重建一遍。
    list.value = []
    total.value = 0
    loadError.value = e?.message || '请检查网络或稍后重试'
  } finally {
    loading.value = false
  }
}

const handleQuery = () => getList()

const resetQuery = () => {
  queryParams.name = undefined
  queryParams.iconKey = undefined
  queryParams.pointType = undefined
  getList()
}

const openForm = (row?: PointIconVO) => {
  formRef.value?.open(row)
}

const handleDelete = async (row: PointIconVO) => {
  await message.delConfirm(
    `确定删除图标「${row.name}」吗？已经选了它作为点位图标的产品会回到「未选」，不报错。`
  )
  await deletePointIcon(row.id as string)
  message.success('已删除')
  await getList()
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.point-icon-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.left-hint {
  font-size: 13px;
  color: var(--el-text-color-regular, var(--color-palette-606266));

  b {
    color: var(--el-text-color-primary, var(--color-palette-303133));
  }
}

.sub-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
}

.icon-body {
  min-height: 160px;
}

.type-group {
  margin-bottom: 24px;

  &:last-child {
    margin-bottom: 0;
  }
}

.type-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary, var(--color-palette-303133));
}

.type-count {
  padding: 0 8px;
  font-size: 11px;
  font-weight: 400;
  color: var(--accent-text);
  background: var(--state-info-bg);
  border-radius: 8px;
}

.icon-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(132px, 1fr));
  gap: 12px;
}

.icon-card {
  padding: 12px 12px 8px;
  text-align: center;
  background: var(--el-bg-color, var(--color-palette-ffffff));
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  transition: border-color 0.12s ease;

  &:hover {
    border-color: var(--color-palette-c7d2fe);
  }
}

.icon-thumb {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 56px;
  margin-bottom: 8px;

  img {
    max-width: 52px;
    max-height: 52px;
    object-fit: contain;
  }
}

.disabled-flag {
  position: absolute;
  top: 0;
  right: 0;
  padding: 0 8px;
  font-size: 10px;
  line-height: 16px;
  color: var(--color-palette-ffffff);
  background: var(--color-palette-c0c4cc);
  border-radius: 4px;
}

.icon-name {
  overflow: hidden;
  font-size: 13px;
  color: var(--el-text-color-primary, var(--color-palette-303133));
  white-space: nowrap;
  text-overflow: ellipsis;
}

.icon-key {
  margin-top: 4px;
  overflow: hidden;
  font-family: var(--el-font-family-mono, ui-monospace, monospace);
  font-size: 11px;
  color: var(--el-text-color-placeholder, var(--color-palette-a8abb2));
  white-space: nowrap;
  text-overflow: ellipsis;
}

.icon-actions {
  margin-top: 8px;
  border-top: 1px dashed var(--el-border-color-lighter, var(--color-palette-ebeef5));
  padding-top: 4px;
}

.page-more {
  padding: 8px 0;
  font-size: 12px;
  color: var(--el-text-color-secondary, var(--color-palette-909399));
  text-align: center;
}
</style>
