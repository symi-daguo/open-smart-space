<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import * as MenuApi from '@/api/system/menu'

defineOptions({ name: 'SaasModule' })

/**
 * 板块管理：把「菜单可见性」做成可视化开关。
 *
 * 为什么不做成写死的 if 分支：
 *   主站的业务链和工程公司的业务链不完全重合（客户/方案/施工/库存/采购是工程侧，
 *   课程/学员/讲师是教育侧）。哪些板块要露出来，应该由使用者在界面上决定，
 *   而不是由开发在代码里写死。底层复用 yudao 既有的 system_menu.visible，
 *   不新增表、不改后端（后端 jar 当前无法重建，见 CHANGELOG 0.0.6 待办）。
 */

interface MenuRow {
  id: number
  name: string
  path: string
  icon?: string
  visible: boolean
  status: number
  sort: number
  parentId: number
}

/** 自研板块（本项目 yudao-module-saas，已打包进 jar；页面是否随前端打包以实际菜单为准） */
const OWN_PATHS = [
  '/customer',
  '/product',
  '/plan',
  '/contract',
  '/project',
  '/stock',
  '/purchase',
  '/stats',
  '/finance',
  '/iot',
  '/aftersale',
  '/agent',
  '/org',
  '/kb',
  '/system',
  '/infra'
]

const loading = ref(false)
const rows = ref<MenuRow[]>([])
const saving = ref<number | null>(null)

const ownCount = computed(() => rows.value.filter((r) => OWN_PATHS.includes(r.path)).length)
const upstreamCount = computed(() => rows.value.length - ownCount.value)
const visibleCount = computed(() => rows.value.filter((r) => r.visible).length)

const sourceOf = (r: MenuRow) => (OWN_PATHS.includes(r.path) ? '自研' : '上游')

async function load() {
  loading.value = true
  try {
    const data = (await MenuApi.getMenuList({})) as unknown as MenuRow[]
    rows.value = (data || [])
      .filter((m) => !m.parentId)
      .sort((a, b) => (a.sort ?? 0) - (b.sort ?? 0))
  } finally {
    loading.value = false
  }
}

/**
 * 先取完整 VO 再改 visible。
 * yudao 的 update 接口是整对象校验（name/permission/type/component 等都必填），
 * 只传 {id, visible} 会被参数校验挡掉。
 */
async function toggleVisible(row: MenuRow) {
  saving.value = row.id
  try {
    const full = (await MenuApi.getMenu(row.id)) as Record<string, unknown>
    const next = !row.visible
    await MenuApi.updateMenu({ ...full, visible: next } as never)
    row.visible = next
    ElMessage.success(`「${row.name}」已${next ? '启用' : '隐藏'}`)
  } catch (e) {
    ElMessage.error(`操作失败：${(e as Error).message || '请查看控制台'}`)
  } finally {
    saving.value = null
  }
}

/**
 * 调整板块顺序（上移 -1 / 下移 +1）
 *
 * 只在「已启用」的板块之间换位：隐藏项 sort 统一是 900，跟它们换没有意义。
 * 交换两边的 sort 值即可，不用整体重排 —— 别的板块顺序不受影响，出错也好回滚。
 * yudao 的 update 是整对象校验，同样必须先 getMenu 拿完整 VO。
 */
async function move(row: MenuRow, dir: -1 | 1) {
  const list = rows.value.filter((r) => r.visible)
  const idx = list.findIndex((r) => r.id === row.id)
  const target = list[idx + dir]
  if (idx < 0 || !target) {
    ElMessage.warning(dir < 0 ? '已经是第一个了' : '已经是最后一个了')
    return
  }
  saving.value = row.id
  try {
    const a = (await MenuApi.getMenu(row.id)) as Record<string, unknown>
    const b = (await MenuApi.getMenu(target.id)) as Record<string, unknown>
    let sa = Number(a.sort ?? 0)
    let sb = Number(b.sort ?? 0)
    // 两条 sort 相同时（历史数据常见），先拉开间距再交换，否则交换等于没动
    if (sa === sb) {
      sb = sa + 10
      await MenuApi.updateMenu({ ...b, sort: sb } as never)
    }
    await MenuApi.updateMenu({ ...a, sort: sb } as never)
    await MenuApi.updateMenu({ ...b, sort: sa } as never)
    ElMessage.success(`「${row.name}」已${dir < 0 ? '上移' : '下移'}`)
    await load()
  } catch (e) {
    ElMessage.error(`调整失败：${(e as Error).message || '请查看控制台'}`)
  } finally {
    saving.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="module-page">
    <el-card shadow="never">
      <template #header>
        <div class="hd">
          <div>
            <span class="title">板块管理</span>
            <span class="sub">决定侧边栏露出哪些业务板块，隐藏后不影响已有数据</span>
          </div>
          <div class="stat">
            <el-tag type="success" effect="plain">启用 {{ visibleCount }}</el-tag>
            <el-tag type="info" effect="plain">隐藏 {{ rows.length - visibleCount }}</el-tag>
            <el-tag type="primary" effect="plain">自研 {{ ownCount }}</el-tag>
            <el-tag type="warning" effect="plain">上游 {{ upstreamCount }}</el-tag>
          </div>
        </div>
      </template>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="说明"
        class="tip"
      >
        <p>
          「自研」是本项目 <code>yudao-module-saas</code> 的板块，后端接口已打包进 jar；
          但页面需随前端一起打包，未随包提供的（如自研财务 <code>/finance</code>）默认隐藏，避免点进去空白。
          「上游」是 yudao 原生模块（商城 / 支付 / 工作流 等），当前 jar 未包含，隐藏它们可避免点进去空白。
        </p>
        <p>
          隐藏只影响菜单显示，不会删除任何业务数据；重新启用后数据原样回来。
        </p>
        <p>
          用「顺序」列的 ↑ ↓ 调整侧边栏排列，改的是菜单排序值，只影响显示顺序，
          不动任何业务数据；调整后刷新页面即可看到新顺序。
        </p>
      </el-alert>

      <el-table v-loading="loading" :data="rows" border stripe size="small" class="tbl">
        <el-table-column prop="name" label="板块" min-width="150" />
        <el-table-column prop="path" label="路径" min-width="140" />
        <el-table-column label="来源" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="sourceOf(row) === '自研' ? 'primary' : 'warning'" size="small" effect="plain">
              {{ sourceOf(row) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="80" align="center" />
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.visible ? 'success' : 'info'" size="small">
              {{ row.visible ? '已启用' : '已隐藏' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="顺序" width="110" align="center">
          <template #default="{ row }">
            <el-button
              size="small"
              text
              :disabled="!row.visible || saving === row.id"
              title="上移"
              @click="move(row, -1)"
            >
              ↑
            </el-button>
            <el-button
              size="small"
              text
              :disabled="!row.visible || saving === row.id"
              title="下移"
              @click="move(row, 1)"
            >
              ↓
            </el-button>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="center" fixed="right">
          <template #default="{ row }">
            <el-switch
              :model-value="row.visible"
              :loading="saving === row.id"
              inline-prompt
              active-text="显"
              inactive-text="隐"
              @change="toggleVisible(row)"
            />
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style lang="scss" scoped>
.module-page {
  padding: 16px;
}

.hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.title {
  font-size: 16px;
  font-weight: 600;
  margin-right: 10px;
}

.sub {
  font-size: 12px;
  /* 原用 --text-secondary(#8a8a9e)，在 #ebedf4 底上对比只有 2.89，改用 element 语义灰（≈3.4） */
  color: var(--el-text-color-secondary);
}

.stat {
  display: flex;
  gap: 8px;
}

.tip {
  margin-bottom: 12px;
}

.tip p {
  margin: 0 0 4px;
  line-height: 1.6;
}

.tip p:last-child {
  margin-bottom: 0;
}

.tbl {
  width: 100%;
}
</style>
