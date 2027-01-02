<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="org-page">
    <!-- 顶部四个指标：部门数 / 员工数 / 未分配部门人数 / 我的数据范围 -->
      <!-- 4 个指标各自成卡片，不再套一层 ContentWrap：全站 25 处统计卡都是 .stat-card 规格 -->
    <div class="stat-row">
      <div class="stat-cell">
        <div class="stat-label">部门数</div>
        <div class="stat-value">{{ overview.deptCount ?? '-' }}</div>
      </div>
      <div class="stat-cell">
        <div class="stat-label">员工数</div>
        <div class="stat-value">{{ overview.userCount ?? '-' }}</div>
      </div>
      <div class="stat-cell" :class="{ 'stat-warn': (overview.unassignedUserCount ?? 0) > 0 }">
        <div class="stat-label">未分配部门</div>
        <div class="stat-value">{{ overview.unassignedUserCount ?? '-' }}</div>
        <div class="stat-hint">这些账号当前不受部门范围约束</div>
      </div>
      <div class="stat-cell">
        <div class="stat-label">我的数据范围</div>
        <div class="stat-value small">{{ overview.dataScopeLabel || '-' }}</div>
        <div class="stat-hint" v-if="!canWrite">组织树仅超管可改</div>
      </div>
    </div>

    <div class="org-body">
      <!-- 左：组织树 -->
      <ContentWrap class="tree-panel">
        <div class="panel-head">
          <span class="panel-title">组织架构</span>
          <div class="panel-ops">
            <el-button link @click="loadAll"><Icon icon="ep:refresh" /></el-button>
            <el-button
              v-if="canWrite"
              type="primary"
              size="small"
              plain
              v-hasPermi="['saas:system:dept:create']"
              @click="openCreate()"
            >
              <Icon icon="ep:plus" class="mr-4px" /> 新增
            </el-button>
          </div>
        </div>
        <el-tree
          v-loading="treeLoading"
          :data="treeData"
          node-key="id"
          :props="{ label: 'name', children: 'children' }"
          :expand-on-click-node="false"
          default-expand-all
          highlight-current
          @node-click="handleNodeClick"
        >
          <template #default="{ data }">
            <span class="tree-node">
              <span class="tree-name">{{ data.name }}</span>
              <span v-if="data.userCount" class="tree-count">{{ data.userCount }} 人</span>
            </span>
          </template>
        </el-tree>
        <el-empty v-if="!treeLoading && treeData.length === 0" description="还没有部门，先新增一个" />
      </ContentWrap>

      <!-- 右：详情 + 下属员工 -->
      <DeptDetail
        :detail="detail"
        :users="users"
        :loading="detailLoading"
        :can-write="canWrite"
        @edit="openEdit"
        @move="openMove"
        @delete="handleDelete"
      />
    </div>

    <!-- 新增 / 编辑 -->
    <DeptForm
      v-model="formVisible"
      :form-type="formType"
      :dept-id="formDeptId"
      :parent-id="formParentId"
      :tree-data="treeData"
      @success="loadAll"
    />

    <!-- 调整上级：树里选新父级，自己和自己的下级不可选（后端也会再校验一次） -->
    <el-dialog v-model="moveVisible" title="调整上级部门" width="480px" append-to-body>
      <div class="move-tip">
        选择「{{ moveDeptName }}」的新上级。它自己和它的所有下级已置灰 ——
        挂到自己下面会让组织树成环，数据权限会直接失效。
      </div>
      <el-tree
        :data="moveTreeData"
        node-key="id"
        :props="{ label: 'name', children: 'children' }"
        default-expand-all
        highlight-current
        :expand-on-click-node="false"
        @node-click="handleMoveNodeClick"
      />
      <template #footer>
        <el-button @click="moveVisible = false">取消</el-button>
        <el-button type="primary" :loading="moveLoading" @click="submitMove">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import {
  getDeptTree,
  getDeptOverview,
  getDeptDetail,
  getDeptDescendantIds,
  getDeptUsers,
  deleteDept,
  moveDept,
  type DeptTreeVO,
  type DeptDetailVO,
  type DeptUserVO,
  type DeptOverviewVO
} from '@/api/saas/system/dept'
import DeptForm from './DeptForm.vue'
import DeptDetail from './DeptDetail.vue'

defineOptions({ name: 'SaasSystemDept' })

useTitle('组织架构')

const message = useMessage()

const treeLoading = ref(false)
const treeData = ref<DeptTreeVO[]>([])
const overview = ref<Partial<DeptOverviewVO>>({})

/** 只有「全部数据」范围（超管）才允许改组织树：树是全租户共享的，店长改上级等于改所有人的可见范围 */
const canWrite = computed(() => overview.value.dataScope === 1)

const detailLoading = ref(false)
const detail = ref<DeptDetailVO | null>(null)
const users = ref<DeptUserVO[]>([])

const loadDetail = async (id: number) => {
  detailLoading.value = true
  try {
    const [d, u] = await Promise.all([getDeptDetail(id), getDeptUsers(id)])
    detail.value = d
    users.value = u || []
  } finally {
    detailLoading.value = false
  }
}

const loadAll = async () => {
  treeLoading.value = true
  try {
    const [o, tree] = await Promise.all([getDeptOverview(), getDeptTree()])
    overview.value = o || {}
    treeData.value = tree || []
  } finally {
    treeLoading.value = false
  }
  if (detail.value?.id) {
    await loadDetail(detail.value.id)
  }
}

const handleNodeClick = (node: DeptTreeVO) => {
  loadDetail(node.id)
}

// ============ 新增 / 编辑 ============

const formVisible = ref(false)
const formType = ref<'create' | 'update'>('create')
const formDeptId = ref<number | undefined>(undefined)
const formParentId = ref<number | undefined>(undefined)

const openCreate = (parentId?: number) => {
  formType.value = 'create'
  formDeptId.value = undefined
  formParentId.value = parentId
  formVisible.value = true
}

const openEdit = (id: number) => {
  formType.value = 'update'
  formDeptId.value = id
  formParentId.value = undefined
  formVisible.value = true
}

// ============ 删除 ============

const handleDelete = async (row: DeptDetailVO) => {
  // 前端先拦一道，把后端的三种拒绝原因（有下级 / 有员工 / 有业务数据）提前讲清楚
  if ((row.childCount ?? 0) > 0) {
    message.warning(`「${row.name}」下还有 ${row.childCount} 个下级部门，请先处理下级`)
    return
  }
  if ((row.userCount ?? 0) > 0) {
    message.warning(`「${row.name}」下还有 ${row.userCount} 名员工，请先把员工调到其他部门`)
    return
  }
  await message.delConfirm(`确定删除部门「${row.name}」吗？删除后不可恢复`)
  await deleteDept(row.id)
  message.success('部门已删除')
  detail.value = null
  users.value = []
  await loadAll()
}

// ============ 调整上级 ============

type MoveNode = { id: number; name: string; disabled?: boolean; children?: MoveNode[] }

const moveVisible = ref(false)
const moveLoading = ref(false)
const moveDeptId = ref<number>(0)
const moveDeptName = ref('')
const moveParentId = ref<number>(0)
/** 禁选集合：自己 + 自己所有下级，由后端递归算，避免前后端口径不一致 */
const moveForbidden = ref<Set<number>>(new Set())

const moveTreeData = computed<MoveNode[]>(() => {
  const mark = (nodes: DeptTreeVO[]): MoveNode[] =>
    nodes.map((node) => ({
      id: node.id,
      name: node.name,
      disabled: moveForbidden.value.has(node.id),
      children: node.children ? mark(node.children) : undefined
    }))
  // 虚拟根：选它等于移到顶层（parentId = 0）
  return [{ id: 0, name: '（顶层，无上级）', children: mark(treeData.value) }]
})

const openMove = async (id: number) => {
  moveDeptId.value = id
  moveDeptName.value = detail.value?.name || ''
  moveParentId.value = detail.value?.parentId ?? 0
  const ids: number[] = (await getDeptDescendantIds(id)) || []
  moveForbidden.value = new Set<number>(ids)
  moveVisible.value = true
}

const handleMoveNodeClick = (node: MoveNode) => {
  if (node.disabled) {
    message.warning('不能移到自己或自己的下级下面')
    return
  }
  moveParentId.value = node.id
}

const submitMove = async () => {
  moveLoading.value = true
  try {
    await moveDept(moveDeptId.value, moveParentId.value)
    message.success('上级已调整')
    moveVisible.value = false
    await loadAll()
  } finally {
    moveLoading.value = false
  }
}

onMounted(loadAll)
</script>

<style lang="scss" scoped>
.org-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

/* 与全局 .stat-card（styles/brand.css:539）同一套规格：
   圆角 8、1px 边框、卡片背景、双层阴影。左侧 3px 色条保留作为指标分色。 */
.stat-cell {
  padding: 16px 18px;
  background: var(--surface-card, var(--color-palette-ffffff));
  border: 1px solid var(--border-base, var(--color-palette-e5e7eb));
  border-left: 3px solid var(--el-color-primary-light-7, var(--color-palette-c6e2ff));
  border-radius: 8px;
  box-shadow:
    0 1px 2px rgba(28, 27, 46, 0.05),
    0 4px 12px rgba(28, 27, 46, 0.05);

  &.stat-warn {
    border-color: var(--el-color-warning-light-5, var(--color-palette-f3d19e));
    border-left-color: var(--el-color-warning, var(--color-palette-e6a23c));
  }
}

.stat-label {
  font-size: 13px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.stat-value {
  margin-top: 4px;
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;

  &.small {
    font-size: 16px;
  }
}

.stat-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
}

/* 两栏等高：原来 align-items: flex-start 会让右侧详情卡比左侧组织树矮一截，
   两块卡片底边不齐，看起来像没加载完。stretch 后取较高者，底边对齐。 */
.org-body {
  display: flex;
  align-items: stretch;
  gap: 16px;
}

.tree-panel {
  flex: 0 0 320px;
  width: 320px;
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

.panel-ops {
  display: flex;
  align-items: center;
  gap: 4px;
}

.tree-node {
  display: flex;
  align-items: center;
  gap: 8px;
}

.tree-name {
  font-size: 14px;
}

.tree-count {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.move-tip {
  margin-bottom: 12px;
  font-size: 13px;
  line-height: 20px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
