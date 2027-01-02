<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="scene-page">
    <!-- ============ 统计 ============ -->
    <div class="stat-row">
      <div class="stat-card">
        <div class="stat-label">场景总数</div>
        <div class="stat-value">{{ stat.totalScenes ?? 0 }}</div>
        <div class="stat-sub">
          已发布 {{ stat.publishedScenes ?? 0 }} · 草稿 {{ stat.draftScenes ?? 0 }}
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-label">近 7 天下发</div>
        <div class="stat-value">{{ stat.dispatchTotal7d ?? 0 }}</div>
        <div class="stat-sub">
          成功 <span class="ok">{{ stat.dispatchSuccess7d ?? 0 }}</span>
          · 失败 <span class="bad">{{ stat.dispatchFailed7d ?? 0 }}</span>
        </div>
      </div>
      <div class="stat-card grow">
        <div class="stat-label">分类分布</div>
        <div class="cat-tags">
          <el-tag
            v-for="item in stat.categoryCounts || []"
            :key="item.category"
            effect="plain"
            size="small"
            class="cat-tag"
          >
            {{ item.category }} · {{ item.count }}
          </el-tag>
          <span v-if="!(stat.categoryCounts || []).length" class="stat-sub">还没有场景</span>
        </div>
      </div>
    </div>

    <!-- ============ 筛选 ============ -->
    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" :inline="true" label-width="76px">
        <el-form-item label="场景名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="场景名称"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <el-select v-model="queryParams.category" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="c in SCENE_CATEGORIES" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-130px">
            <el-option v-for="(v, k) in SCENE_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm()" v-hasPermi="['saas:iot:scene:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新建场景
          </el-button>
          <!-- 行业标配场景一键生成，比让人从零填动作快得多 -->
          <el-button plain @click="templateVisible = true" v-hasPermi="['saas:iot:scene:create']">
            <Icon icon="ep:files" class="mr-5px" /> 场景模板库
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <!-- ============ 列表 ============ -->
    <ContentWrap>
      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="场景名称" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div v-if="row.description" class="cell-sub">{{ row.description }}</div>
          </template>
        </el-table-column>
        <el-table-column label="分类" width="100" align="center">
          <template #default="{ row }">
            <el-tag effect="plain" size="small">{{ row.category || '自定义' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="动作数" width="90" align="center" class-name="tabular-nums">
          <template #default="{ row }">{{ row.actionCount ?? 0 }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tooltip :content="SCENE_STATUS[row.status]?.desc || ''" placement="top">
              <el-tag :type="SCENE_STATUS[row.status]?.type || 'info'" effect="light" round>
                {{ SCENE_STATUS[row.status]?.label || '未知' }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="150" class-name="tabular-nums">
          <template #default="{ row }">
            {{ formatDate(row.createTime, 'YYYY-MM-DD HH:mm') }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="300" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openForm(row.id)" v-hasPermi="['saas:iot:scene:update']">
              编辑
            </el-button>
            <el-button link type="primary" @click="openPreview(row)" v-hasPermi="['saas:iot:scene:preview']">
              预览
            </el-button>
            <el-button
              v-if="row.status !== 1"
              link
              type="success"
              @click="handlePublish(row)"
              v-hasPermi="['saas:iot:scene:publish']"
            >
              {{ row.status === 2 ? '重新发布' : '发布' }}
            </el-button>
            <el-button
              v-if="row.status === 1"
              link
              type="warning"
              @click="handleDisable(row)"
              v-hasPermi="['saas:iot:scene:disable']"
            >
              停用
            </el-button>
            <el-button
              link
              type="success"
              :disabled="row.status !== 1"
              @click="openDispatch(row)"
              v-hasPermi="['saas:iot:scene:dispatch']"
            >
              下发
            </el-button>
            <el-button
              v-if="row.status === 0"
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:iot:scene:delete']"
            >
              删除
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- ============ 新建 / 编辑 ============ -->
    <SceneForm ref="formRef" @success="afterSave" />

    <!-- 场景模板库 -->
    <SceneTemplateDialog v-model="templateVisible" @applied="onTemplateApplied" />

    <!-- ============ 预览 ============ -->
    <el-dialog v-model="previewVisible" title="场景预览（不会真的下发）" width="760px" append-to-body>
      <div v-loading="previewLoading" class="preview-body">
        <div class="preview-head">
          <span class="pv-name">{{ previewSceneData.name }}</span>
          <span class="pv-sub">共 {{ (previewSceneData.actions || []).length }} 条动作</span>
        </div>
        <div v-if="previewErrorMessage" class="pv-error">{{ previewErrorMessage }}</div>
        <template v-else>
          <el-table :data="previewSceneData.actions || []" size="small" class="pv-table">
            <el-table-column label="#" type="index" width="44" align="center" />
            <el-table-column label="实体" prop="entityId" min-width="200" />
            <el-table-column label="调用" width="190">
              <template #default="{ row }">{{ row.domain }}.{{ row.service }}</template>
            </el-table-column>
            <el-table-column label="参数" min-width="180">
              <template #default="{ row }">
                <span class="mono">{{ row.data ? JSON.stringify(row.data) : '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="延迟" width="80" align="center">
              <template #default="{ row }">{{ row.delayMs || 0 }}ms</template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
          <div class="pv-json-title">实际发送的请求体</div>
          <pre class="json-view">{{ prettyPayload }}</pre>
        </template>
      </div>
      <template #footer>
        <el-button @click="previewVisible = false">关闭</el-button>
        <el-button
          v-if="previewSceneData.status === 1"
          type="primary"
          @click="previewVisible = false; openDispatch(previewSceneData)"
        >
          去下发
        </el-button>
      </template>
    </el-dialog>

    <!-- ============ 下发 ============ -->
    <el-dialog v-model="dispatchVisible" title="下发场景" width="700px" append-to-body>
      <div class="dispatch-body">
        <el-form label-width="92px">
          <el-form-item label="场景">
            <span class="pv-name">{{ dispatchSceneData.name }}</span>
            <span class="pv-sub ml-8px">共 {{ dispatchSceneData.actionCount || 0 }} 条动作</span>
          </el-form-item>
          <el-form-item label="下发到" required>
            <el-select
              v-model="dispatchForm.instanceId"
              placeholder="选择 HA 实例"
              filterable
              class="w-full"
              :loading="instanceLoading"
            >
              <el-option
                v-for="ins in instanceOptions"
                :key="ins.id"
                :label="ins.name + (ins.status === 1 ? '' : '（未在线）')"
                :value="ins.id"
              />
            </el-select>
          </el-form-item>

          <template v-if="variableRows.length">
            <el-divider content-position="left">本次参数</el-divider>
            <el-form-item v-for="v in variableRows" :key="v.name" :label="v.label || v.name">
              <el-input-number
                v-if="v.type === 'number'"
                v-model="dispatchForm.variables[v.name]"
                :controls="false"
                class="w-200px"
              />
              <el-switch
                v-else-if="v.type === 'boolean'"
                v-model="dispatchForm.variables[v.name]"
              />
              <el-input v-else v-model="dispatchForm.variables[v.name]" class="w-320px" />
            </el-form-item>
          </template>
        </el-form>

        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="动作会按顺序一条条执行，整体最长 60 秒；单条失败不会中断，最后汇总结果"
        />

        <!-- 下发结果 -->
        <div v-if="dispatchResult" class="result-box">
          <div class="result-head">
            <el-tag :type="DISPATCH_STATUS[dispatchResult.status]?.type || 'info'" effect="dark">
              {{ DISPATCH_STATUS[dispatchResult.status]?.label || '未知' }}
            </el-tag>
            <span class="ml-8px">
              成功 {{ dispatchResult.successActions ?? 0 }} / 失败
              {{ dispatchResult.failedActions ?? 0 }} / 共 {{ dispatchResult.totalActions ?? 0 }}
            </span>
          </div>
          <div v-if="dispatchResult.errorMsg" class="result-error">{{ dispatchResult.errorMsg }}</div>
          <el-table :data="dispatchResultItems" size="small" max-height="240" class="mt-8px">
            <el-table-column label="实体" prop="entityId" min-width="190" show-overflow-tooltip />
            <el-table-column label="结果" width="80" align="center">
              <template #default="{ row }">
                <el-tag :type="row.success ? 'success' : 'danger'" size="small" effect="light">
                  {{ row.success ? '成功' : '失败' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="耗时" width="80" align="center">
              <template #default="{ row }">{{ row.costMs ?? 0 }}ms</template>
            </el-table-column>
            <el-table-column label="错误" min-width="220" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="err-text">{{ row.error || '—' }}</span>
              </template>
            </el-table-column>

            <template #empty>
              <TableEmptyState />
            </template>
          </el-table>
        </div>
      </div>
      <template #footer>
        <el-button @click="dispatchVisible = false">{{ dispatchResult ? '关闭' : '取消' }}</el-button>
        <el-button
          v-if="!dispatchResult"
          type="primary"
          :loading="dispatching"
          :disabled="!dispatchForm.instanceId"
          @click="handleDispatch"
        >
          立即下发
        </el-button>
        <el-button v-else @click="goDispatchList">查看下发记录</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import {
  SCENE_STATUS,
  DISPATCH_STATUS,
  SCENE_CATEGORIES,
  getScenePage,
  deleteScene,
  publishScene,
  disableScene,
  previewScene,
  getScene,
  getSceneStatistics,
  dispatchScene,
  getDispatch
} from '@/api/saas/iot/scene'
import { getInstanceSimpleList } from '@/api/saas/iot/instance'
import SceneForm from './SceneForm.vue'
import SceneTemplateDialog from './SceneTemplateDialog.vue'

defineOptions({ name: 'SaasIotScene' })

const message = useMessage()
const router = useRouter()

const loading = ref(true)
const list = ref<any[]>([])
const total = ref(0)
const formRef = ref()
const stat = ref<any>({})

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined,
  category: undefined,
  status: undefined as number | undefined
})

const getList = async () => {
  loading.value = true
  try {
    const d = await getScenePage(queryParams)
    list.value = d.list
    total.value = d.total
  } finally {
    loading.value = false
  }
}

const loadStat = async () => {
  stat.value = (await getSceneStatistics()) || {}
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.name = undefined
  queryParams.category = undefined
  queryParams.status = undefined
  handleQuery()
}

const afterSave = async () => {
  await getList()
  await loadStat()
}

const openForm = (id?: number) => {
  formRef.value.open(id)
}

const handleDelete = async (row: any) => {
  await message.delConfirm(`确定删除场景「${row.name}」吗？只有草稿能删，删除后不可恢复。`)
  await deleteScene(row.id)
  message.success('删除成功')
  await afterSave()
}

const handlePublish = async (row: any) => {
  await message.confirm(`发布「${row.name}」后即可下发到 HA 实例，确定发布吗？`)
  await publishScene(row.id)
  message.success('已发布')
  await afterSave()
}

const handleDisable = async (row: any) => {
  await message.confirm(`停用「${row.name}」后将不能再下发，历史下发记录仍会保留。确定停用吗？`)
  await disableScene(row.id)
  message.success('已停用')
  await afterSave()
}

// ============ 预览 ============

/** 场景模板库抽屉 */
const templateVisible = ref(false)
const previewVisible = ref(false)
const previewLoading = ref(false)
const previewSceneData = ref<any>({})
const previewErrorMessage = ref('')

const prettyPayload = computed(() => {
  if (!previewSceneData.value.payload) return ''
  try {
    return JSON.stringify(JSON.parse(previewSceneData.value.payload), null, 2)
  } catch (e) {
    return previewSceneData.value.payload
  }
})

const openPreview = async (row: any) => {
  previewVisible.value = true
  previewLoading.value = true
  previewErrorMessage.value = ''
  previewSceneData.value = { name: row.name, status: row.status }
  try {
    // 不传 vars：预览用变量定义里的默认值，看的是「不动参数时会发生什么」
    previewSceneData.value = { ...(await previewScene(row.id)), status: row.status }
  } catch (e: any) {
    // 变量缺默认值时后端会拒绝，这里把原话显示出来，而不是弹一个空表格
    previewErrorMessage.value = e?.msg || '预览失败'
  } finally {
    previewLoading.value = false
  }
}

// ============ 下发 ============

const dispatchVisible = ref(false)
const dispatching = ref(false)
const dispatchSceneData = ref<any>({})
const dispatchResult = ref<any>(null)
const dispatchResultItems = ref<any[]>([])
const instanceOptions = ref<any[]>([])
const instanceLoading = ref(false)
const variableRows = ref<any[]>([])

const dispatchForm = reactive({
  instanceId: undefined as number | undefined,
  variables: {} as Record<string, any>
})

const parseVariableRows = (variablesJson?: string) => {
  if (!variablesJson) return []
  try {
    const parsed = JSON.parse(variablesJson)
    if (!parsed || typeof parsed !== 'object') return []
    return Object.keys(parsed).map((name) => {
      const def = parsed[name] || {}
      const type = def.type === 'string' || def.type === 'boolean' ? def.type : 'number'
      return { name, label: def.label, type, default: def.default }
    })
  } catch (e) {
    return []
  }
}

const loadInstances = async () => {
  if (instanceOptions.value.length) return
  instanceLoading.value = true
  try {
    instanceOptions.value = (await getInstanceSimpleList()) || []
  } catch (e) {
    message.warning('HA 实例列表加载失败，请到「HA 实例」页面确认是否已配置')
  } finally {
    instanceLoading.value = false
  }
}

const openDispatch = async (row: any) => {
  dispatchVisible.value = true
  dispatchResult.value = null
  dispatchResultItems.value = []
  dispatchForm.instanceId = undefined
  dispatchForm.variables = {}
  await loadInstances()
  // 变量定义以详情为准：列表接口虽然也带，但详情才是权威的一份
  const detail: any = await getScene(row.id)
  dispatchSceneData.value = detail
  variableRows.value = parseVariableRows(detail.variables)
  variableRows.value.forEach((v: any) => {
    if (v.type === 'boolean') {
      dispatchForm.variables[v.name] = v.default === true || v.default === 'true'
    } else if (v.type === 'number') {
      dispatchForm.variables[v.name] = v.default === undefined ? undefined : Number(v.default)
    } else {
      dispatchForm.variables[v.name] = v.default === undefined ? '' : String(v.default)
    }
  })
}

const handleDispatch = async () => {
  if (!dispatchForm.instanceId) {
    message.warning('请选择要下发到哪个 HA 实例')
    return
  }
  dispatching.value = true
  try {
    const variables = variableRows.value.length
      ? JSON.stringify(dispatchForm.variables)
      : undefined
    const dispatchId = await dispatchScene({
      sceneId: dispatchSceneData.value.id,
      instanceId: dispatchForm.instanceId,
      variables
    })
    // 后端是同步执行，返回时已经有结果了，再查一次明细给用户看
    const detail: any = await getDispatch(dispatchId)
    dispatchResult.value = detail
    dispatchResultItems.value = parseResultItems(detail.result)
    await afterSave()
  } finally {
    dispatching.value = false
  }
}

const parseResultItems = (resultJson?: string) => {
  if (!resultJson) return []
  try {
    const parsed = JSON.parse(resultJson)
    return Array.isArray(parsed) ? parsed : []
  } catch (e) {
    return []
  }
}

const goDispatchList = () => {
  dispatchVisible.value = false
  router.push({ name: 'SaasIotDispatch' })
}

/** 模板生成场景后刷新列表，新场景会出现在最上面（草稿态） */
const onTemplateApplied = async () => {
  await getList()
}

onMounted(async () => {
  await getList()
  await loadStat()
})
</script>

<style lang="scss" scoped>
.scene-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stat-row {
  display: grid;
  grid-template-columns: 220px 240px minmax(0, 1fr);
  gap: 12px;

  @media (max-width: 900px) {
    grid-template-columns: 1fr;
  }
}

.stat-card {
  background: var(--surface-card);
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  padding: 16px 16px;
}

.stat-label {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.stat-value {
  font-size: 26px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--text-primary, var(--color-palette-17407f));
  font-variant-numeric: tabular-nums;
}

.stat-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  .ok {
    color: var(--color-palette-16a34a);
  }

  .bad {
    color: var(--danger-text);
  }
}

.cat-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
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

.preview-body,
.dispatch-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.preview-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
}

.pv-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.pv-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.pv-error {
  font-size: 13px;
  color: var(--color-palette-b45309);
  background: var(--state-warning-bg);
  border: 1px solid var(--color-palette-fde68a);
  border-radius: 8px;
  padding: 12px 12px;
}

.pv-json-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  margin-top: 4px;
}

.json-view {
  max-height: 260px;
  overflow: auto;
  background: var(--color-palette-0f172a);
  color: var(--color-palette-e2e8f0);
  border-radius: 8px;
  padding: 12px 16px;
  font-size: 12px;
  line-height: 1.6;
  margin: 0;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
}

.result-box {
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  padding: 12px 16px;
}

.result-head {
  display: flex;
  align-items: center;
  font-size: 13px;
}

.result-error {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--danger-text);
  background: var(--state-danger-bg);
  border: 1px solid var(--color-palette-fecaca);
  border-radius: 8px;
  padding: 8px 12px;
}

.err-text {
  font-size: 12px;
  color: var(--danger-text);
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}
</style>
