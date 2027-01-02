<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="space-page">
    <!-- 顶部：项目选择 + 概览 -->
    <ContentWrap>
      <el-form class="-mb-15px" :inline="true" label-width="56px">
        <el-form-item label="项目">
          <el-select
            v-model="projectId"
            filterable
            placeholder="请选择项目"
            class="!w-300px"
            @change="handleProjectChange"
          >
            <el-option
              v-for="p in projects"
              :key="p.id"
              :label="p.name"
              :value="p.id!"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button :loading="loading" @click="loadAll">
            <Icon icon="ep:refresh" class="mr-5px" /> 刷新
          </el-button>
          <el-button
            type="primary"
            plain
            :disabled="!projectId"
            v-hasPermi="['saas:iot:space:create']"
            @click="openForm('create')"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增根空间
          </el-button>
        </el-form-item>
      </el-form>

      <div v-if="overview" class="overview-row">
        <div class="stat">
          <div class="stat__value">{{ overview.spaceCount }}</div>
          <div class="stat__label">
            空间总数
            <span class="stat__sub">
              城市 {{ overview.cityCount }} · 楼栋 {{ overview.buildingCount }} · 楼层
              {{ overview.floorCount }} · 房间 {{ overview.roomCount }}
            </span>
          </div>
        </div>
        <div class="stat">
          <div class="stat__value">
            {{ overview.onlineInstanceCount }}<span class="stat__unit">/{{ overview.instanceCount }}</span>
          </div>
          <div class="stat__label">
            HA 实例在线
            <span class="stat__sub">项目级 {{ overview.projectLevelInstanceCount }} 台</span>
          </div>
        </div>
        <div class="stat">
          <div class="stat__value">
            {{ overview.onlineDeviceCount }}<span class="stat__unit">/{{ overview.deviceCount }}</span>
          </div>
          <div class="stat__label">设备可用 / 总数</div>
        </div>
        <div class="stat" :class="{ 'stat--warn': overview.uncoveredRoomCount > 0 }">
          <div class="stat__value">{{ overview.uncoveredRoomCount }}</div>
          <div class="stat__label">
            未装 HA 的房间
            <span class="stat__sub">这些房间还没有任何实例覆盖</span>
          </div>
        </div>
      </div>
    </ContentWrap>

    <!-- 左树 + 右详情 -->
    <div class="space-body">
      <ContentWrap class="tree-pane" :body-style="{ padding: '12px', minHeight: '420px' }">
        <div class="pane-head">
          <span class="pane-title">空间树</span>
          <span class="pane-hint">{{ flatList.length }} 个节点</span>
        </div>
        <el-empty v-if="!projectId" description="先选一个项目" :image-size="72" />
        <el-empty v-else-if="treeData.length === 0" description="还没有空间，先建一个城市" :image-size="72" />
        <el-tree
          v-else
          ref="treeRef"
          :data="treeData"
          node-key="id"
          :props="{ label: 'name', children: 'children' }"
          default-expand-all
          highlight-current
          :expand-on-click-node="false"
          @node-click="handleNodeClick"
        >
          <template #default="{ data }">
            <div class="tree-node">
              <span class="tree-node__name">{{ data.name }}</span>
              <el-tag size="small" effect="plain" class="tree-node__type">
                {{ data.spaceTypeName || spaceTypeLabel(data.spaceType) }}
              </el-tag>
              <span v-if="data.instanceCount" class="tree-node__count" title="直属 HA 实例数">
                {{ data.instanceCount }} 台
              </span>
              <span v-else class="tree-node__count tree-node__count--empty">未装</span>
            </div>
          </template>
        </el-tree>
      </ContentWrap>

      <ContentWrap class="detail-pane" :body-style="{ padding: '16px', minHeight: '420px' }">
        <!-- 未选中：看项目级实例 -->
        <template v-if="!current">
          <div class="pane-head">
            <span class="pane-title">项目级 HA 实例</span>
            <span class="pane-hint">没挂到具体空间的实例，一般管全场</span>
          </div>
          <el-table :data="projectInstances" size="small" class="mt-10px">
            <el-table-column label="实例" min-width="200">
              <template #default="{ row }">
                <div class="cell-main">{{ row.name }}</div>
                <div class="cell-sub">{{ row.baseUrl || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="instanceStatusOf(row.status).type" effect="light" round size="small">
                  {{ instanceStatusOf(row.status).label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="版本" width="120" align="center">
              <template #default="{ row }">
                <span class="cell-sub">{{ row.version || '—' }}</span>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <el-empty
            v-if="projectInstances.length === 0"
            description="这个项目还没有项目级实例（也可以挂在具体空间上）"
            :image-size="60"
          />
        </template>

        <!-- 选中某个空间 -->
        <template v-else>
          <div class="pane-head">
            <div>
              <span class="pane-title">{{ current.name }}</span>
              <el-tag size="small" effect="plain" class="ml-8px">
                {{ current.spaceTypeName || spaceTypeLabel(current.spaceType) }}
              </el-tag>
              <div class="pane-sub">
                路径 {{ current.path }} · 第 {{ current.level }} 层 · 直属
                {{ current.instanceCount || 0 }} 台实例 / {{ current.deviceCount || 0 }} 台设备
              </div>
            </div>
            <div class="pane-actions">
              <el-button
                size="small"
                v-hasPermi="['saas:iot:space:create']"
                @click="openForm('create', current)"
              >
                新增子空间
              </el-button>
              <el-button
                size="small"
                v-hasPermi="['saas:iot:space:update']"
                @click="openForm('update', null, current)"
              >
                编辑
              </el-button>
              <el-button
                size="small"
                type="danger"
                plain
                v-hasPermi="['saas:iot:space:delete']"
                @click="handleDelete(current)"
              >
                删除
              </el-button>
            </div>
          </div>

          <el-alert
            v-if="!current.instanceCount"
            type="warning"
            :closable="false"
            show-icon
            class="mt-10px"
            title="这个空间还没有装 HA"
            description="如果整店只有一台 HA，可以把它挂在项目级；如果这一间有独立主机，就挂到当前空间。"
          />

          <div class="pane-head mt-16px">
            <span class="pane-title">本空间（含子空间）的实例</span>
            <el-button
              size="small"
              type="primary"
              plain
              v-hasPermi="['saas:iot:space:bind']"
              @click="openBind"
            >
              <Icon icon="ep:link" class="mr-4px" /> 绑定实例
            </el-button>
          </div>
          <el-table v-loading="instanceLoading" :data="instances" size="small" class="mt-10px">
            <el-table-column label="实例" min-width="200">
              <template #default="{ row }">
                <div class="cell-main">{{ row.name }}</div>
                <div class="cell-sub">{{ row.baseUrl || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="挂在哪" width="150">
              <template #default="{ row }">
                <span class="cell-sub">{{ row.spaceName || '项目级' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="instanceStatusOf(row.status).type" effect="light" round size="small">
                  {{ instanceStatusOf(row.status).label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="版本" width="120" align="center">
              <template #default="{ row }">
                <span class="cell-sub">{{ row.version || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="备注" min-width="160">
              <template #default="{ row }">
                <span class="cell-sub">{{ row.lastError || row.location || '—' }}</span>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <el-empty
            v-if="!instanceLoading && instances.length === 0"
            description="这个空间（含子空间）还没有挂 HA 实例"
            :image-size="60"
          />
        </template>
      </ContentWrap>
    </div>

    <SpaceForm ref="formRef" @success="loadAll" />

    <!-- 绑定实例 -->
    <el-dialog v-model="bindVisible" title="绑定 HA 实例" width="520px" :close-on-click-modal="false" append-to-body>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        class="mb-12px"
        title="一个实例只能挂一个位置"
        description="绑定会覆盖实例原来的归属；挂到项目级表示这台 HA 管整个项目。"
      />
      <el-form label-width="96px">
        <el-form-item label="HA 实例">
          <el-select v-model="bindForm.instanceId" filterable placeholder="选择要挂的实例" class="!w-full">
            <el-option v-for="i in allInstances" :key="i.id" :label="i.name" :value="i.id!">
              <span>{{ i.name }}</span>
              <span class="option-sub">{{ i.baseUrl }}</span>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="挂到">
          <el-radio-group v-model="bindForm.target">
            <el-radio value="space" :disabled="!current">当前空间（{{ current?.name || '未选择' }}）</el-radio>
            <el-radio value="project">项目级（管全场）</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="bindLoading" @click="submitBind">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useTitle } from '@/hooks/web/useTitle'
import { getProjectPage } from '@/api/saas/project'
import { getInstanceSimpleList, INSTANCE_STATUS, type HaInstanceVO } from '@/api/saas/iot/instance'
import SpaceForm from './SpaceForm.vue'
import {
  deleteSpace,
  bindSpaceInstance,
  getSpaceInstances,
  getSpaceProjectOverview,
  getSpaceTree,
  spaceTypeLabel,
  type ProjectOverviewVO,
  type SpaceInstanceVO,
  type SpaceVO
} from '@/api/saas/iot/space'

defineOptions({ name: 'SaasIotSpace' })

useTitle('空间管理')

const message = useMessage()

const loading = ref(false)
const instanceLoading = ref(false)

const projects = ref<any[]>([])
const projectId = ref<number>()
const treeData = ref<SpaceVO[]>([])
const flatList = ref<SpaceVO[]>([])
const overview = ref<ProjectOverviewVO>()
const current = ref<SpaceVO>()
const instances = ref<SpaceInstanceVO[]>([])
const projectInstances = ref<SpaceInstanceVO[]>([])
const allInstances = ref<HaInstanceVO[]>([])
const treeRef = ref()

const instanceStatusOf = (status?: number) =>
  INSTANCE_STATUS[(status ?? 0) as keyof typeof INSTANCE_STATUS] || INSTANCE_STATUS[0]

// ============ 数据加载 ============

const loadProjects = async () => {
  const data = await getProjectPage({ pageNo: 1, pageSize: 100 })
  projects.value = data.list || []
  if (!projectId.value && projects.value.length > 0) {
    projectId.value = projects.value[0].id
  }
}

const flatten = (nodes: SpaceVO[], out: SpaceVO[] = []) => {
  nodes.forEach((n) => {
    out.push(n)
    if (n.children?.length) flatten(n.children, out)
  })
  return out
}

const loadTree = async () => {
  if (!projectId.value) {
    treeData.value = []
    flatList.value = []
    return
  }
  treeData.value = await getSpaceTree(projectId.value)
  // 表单要的是扁平列表（拼上级下拉 + 判断子孙），从树上摊平，省一次 /list 请求
  flatList.value = flatten(treeData.value, [])
}

const loadOverview = async () => {
  if (!projectId.value) {
    overview.value = undefined
    return
  }
  overview.value = await getSpaceProjectOverview(projectId.value)
}

const loadInstances = async () => {
  const pid = projectId.value
  if (!pid) return
  instanceLoading.value = true
  try {
    const spaceId = current.value?.id
    if (spaceId) {
      instances.value = await getSpaceInstances({ spaceId })
    } else {
      // 没选节点时只看项目级：后端按 projectId 返回全部，这里自己筛掉挂了空间的
      const all = await getSpaceInstances({ projectId: pid })
      projectInstances.value = all.filter((i: SpaceInstanceVO) => !i.spaceId)
    }
  } finally {
    instanceLoading.value = false
  }
}

const loadAll = async () => {
  loading.value = true
  try {
    await loadTree()
    await Promise.all([loadOverview(), loadInstances()])
    // 树刷新后 current 可能已经被删：按 id 重新取一次
    if (current.value?.id) {
      const fresh = flatList.value.find((s) => s.id === current.value!.id)
      if (fresh) {
        current.value = fresh
        treeRef.value?.setCurrentKey(fresh.id)
      } else {
        current.value = undefined
      }
    }
  } finally {
    loading.value = false
  }
}

const handleProjectChange = async () => {
  current.value = undefined
  instances.value = []
  projectInstances.value = []
  treeRef.value?.setCurrentKey(null)
  await loadAll()
}

const handleNodeClick = async (data: SpaceVO) => {
  current.value = data
  await loadInstances()
}

// ============ 表单 ============

const formRef = ref<InstanceType<typeof SpaceForm>>()

/**
 * @param type create / update
 * @param parent 新增子空间时的父节点
 * @param space 编辑的目标
 */
const openForm = (type: string, parent?: SpaceVO | null, space?: SpaceVO) => {
  const pid = projectId.value
  if (!pid) {
    message.warning('请先选择项目')
    return
  }
  formRef.value?.open({
    projectId: pid,
    spaceList: flatList.value,
    space: type === 'update' ? space : undefined,
    parentId: parent?.id
  })
}

const handleDelete = async (space: SpaceVO) => {
  await message.delConfirm(
    `确定删除「${space.name}」吗？有子空间或还挂着 HA 实例时删不掉`
  )
  await deleteSpace(space.id!)
  message.success('删除成功')
  if (current.value?.id === space.id) {
    current.value = undefined
  }
  await loadAll()
}

// ============ 绑定实例 ============

const bindVisible = ref(false)
const bindLoading = ref(false)
const bindForm = reactive<{ instanceId?: number; target: 'space' | 'project' }>({
  instanceId: undefined,
  target: 'space'
})

const openBind = async () => {
  bindForm.instanceId = undefined
  bindForm.target = current.value ? 'space' : 'project'
  bindVisible.value = true
  if (allInstances.value.length === 0) {
    allInstances.value = (await getInstanceSimpleList()) || []
  }
}

const submitBind = async () => {
  const instanceId = bindForm.instanceId
  if (!instanceId) {
    message.warning('请选择要绑定的 HA 实例')
    return
  }
  bindLoading.value = true
  try {
    await bindSpaceInstance({
      instanceId,
      projectId: projectId.value!,
      spaceId: bindForm.target === 'space' ? current.value?.id : undefined
    })
    message.success('已绑定')
    bindVisible.value = false
    await loadAll()
  } finally {
    bindLoading.value = false
  }
}

onMounted(async () => {
  await loadProjects()
  await loadAll()
})
</script>

<style lang="scss" scoped>
.space-page {
  display: flex;
  flex-direction: column;
}

.overview-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-top: 16px;
}

.stat {
  padding: 12px 16px;
  border-radius: 8px;
  background: var(--el-fill-color-lighter, var(--color-palette-f7f8fa));

  &--warn {
    background: var(--el-color-warning-light-9, var(--color-palette-fdf6ec));
  }
}

.stat__value {
  font-size: 22px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}

.stat__unit {
  font-size: 14px;
  font-weight: 400;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.stat__label {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.stat__sub {
  display: block;
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-secondary);
}

.space-body {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  gap: 16px;
}

@media (max-width: 1100px) {
  .space-body {
    grid-template-columns: minmax(0, 1fr);
  }
  .overview-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.pane-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.pane-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.pane-sub,
.pane-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.pane-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.tree-node {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  overflow: hidden;
}

.tree-node__name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tree-node__type {
  transform: scale(0.9);
}

.tree-node__count {
  font-size: 12px;
  color: var(--accent-text, var(--color-palette-2157ac));
}

.tree-node__count--empty {
  color: var(--color-palette-c8c9cc);
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, var(--color-palette-17407f));
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.option-sub {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
