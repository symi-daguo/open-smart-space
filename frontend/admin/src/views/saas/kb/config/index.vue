<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="kb-config">
    <ContentWrap>
      <el-alert type="info" :closable="false" class="mb-12px">
        <template #title>
          知识库有两种接入方式：<b>内置引擎</b>把文档和向量存在本系统的 PostgreSQL 里，开箱即用；
          <b>外部 WeKnora</b> 把检索转发给品牌方自建的引擎（主系统不承担引擎 4~8GB 内存开销）。
          一条配置只管一种方式，按需选。
        </template>
      </el-alert>

      <div class="mb-12px">
        <el-button type="primary" @click="openForm()" v-hasPermi="['saas:kb:config:create']"
          >新增配置</el-button
        >
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>

      <el-table v-loading="loading" :data="list" border>
        <el-table-column label="配置名" prop="name" min-width="140" />
        <el-table-column label="接入方式" width="110">
          <template #default="{ row }">
            <el-tag :type="row.provider === 'builtin' ? 'primary' : 'info'" size="small">
              {{ kbProviderLabel(row.provider) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="品牌" min-width="120">
          <template #default="{ row }">
            <span :class="{ 'kb-muted': !brandLabel(row) }">{{ brandLabel(row) || '公共' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="服务地址" prop="baseUrl" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.provider === 'builtin'" class="kb-muted">本机（pgvector）</span>
            <span v-else>{{ row.baseUrl || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="空间 ID" prop="weknoraTenantId" width="130" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="row.provider === 'builtin'" class="kb-muted">-</span>
            <span v-else>{{ row.weknoraTenantId || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="API Key" width="140">
          <template #default="{ row }">
            <span v-if="row.provider === 'builtin'" class="kb-muted">见「向量化配置」</span>
            <span v-else-if="row.hasApiKey" class="kb-key">{{ row.apiKeyMasked }}</span>
            <span v-else class="kb-key is-empty">未配置</span>
          </template>
        </el-table-column>
        <el-table-column label="限定知识库" width="110">
          <template #default="{ row }">
            <span v-if="row.provider === 'builtin'" class="kb-muted">全部本地文档</span>
            <span v-else>{{
              row.knowledgeBaseIds?.length ? row.knowledgeBaseIds.length + ' 个' : '全部'
            }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'" size="small">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              :loading="testingId === row.id"
              @click="onTest(row)"
              v-hasPermi="['saas:kb:config:test']"
            >
              测试
            </el-button>
            <el-button
              link
              type="primary"
              @click="openForm(row)"
              v-hasPermi="['saas:kb:config:update']"
              >编辑</el-button
            >
            <el-button
              link
              type="danger"
              @click="onDelete(row)"
              v-hasPermi="['saas:kb:config:delete']"
              >删除</el-button
            >
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </ContentWrap>

    <Dialog
      v-model="formVisible"
      :title="form.id ? '编辑知识库配置' : '新增知识库配置'"
      width="620px"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="配置名" prop="name">
          <el-input v-model="form.name" placeholder="如：产品手册 / 故障库" maxlength="64" />
        </el-form-item>

        <el-form-item label="接入方式" prop="provider">
          <el-radio-group v-model="form.provider">
            <el-radio value="builtin" class="kb-radio">
              内置引擎（推荐）
              <div class="kb-tip">文档存在自己的 PostgreSQL 里，不依赖外部服务</div>
            </el-radio>
            <el-radio value="weknora" class="kb-radio">
              外部 WeKnora
              <div class="kb-tip">对接已有的 WeKnora 服务</div>
            </el-radio>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="归属品牌">
          <el-select
            v-model="form.brandId"
            placeholder="公共（全租户可见）"
            clearable
            filterable
            class="!w-full"
          >
            <el-option v-for="b in brandOptions" :key="b.id" :label="b.name" :value="b.id" />
          </el-select>
          <div class="kb-tip">
            留空 = 公共知识库，全租户都能检索；选了品牌则该品牌专属。
            <span v-if="!brandOptions.length"
              >（当前没有可选品牌或没有品牌列表权限，留空即可）</span
            >
          </div>
        </el-form-item>

        <!-- 内置引擎：不需要连接信息，Key 在「向量化配置」页 -->
        <template v-if="form.provider === 'builtin'">
          <el-form-item label="引擎配置">
            <div class="kb-builtin-card">
              <div class="kb-builtin-title">内置引擎使用「向量化配置」里的 embedding 服务</div>
              <div class="kb-builtin-desc">
                去『向量化配置』页填写 API Key 与模型，文档才能被解析成向量并参与检索。
              </div>
              <el-button type="primary" plain size="small" @click="gotoEmbedding">
                去『向量化配置』
                <Icon icon="ep:right" class="ml-4px" />
              </el-button>
            </div>
          </el-form-item>
        </template>

        <!-- 外部 WeKnora：连接信息 + 空间隔离 -->
        <template v-else>
          <el-form-item label="服务地址" prop="baseUrl">
            <el-input v-model="form.baseUrl" placeholder="https://kb.example.com:8080" />
            <div class="kb-tip">填 WeKnora 后端地址（默认 8080 端口），不是前端页面地址</div>
          </el-form-item>
          <el-form-item label="API Key" prop="apiKey">
            <el-input
              v-model="form.apiKey"
              type="password"
              show-password
              :placeholder="form.id ? '留空表示不修改' : '在 WeKnora 空间设置里创建'"
            />
          </el-form-item>
          <el-form-item label="空间 ID">
            <el-input
              v-model="form.weknoraTenantId"
              placeholder="可选，多品牌共用一套服务时用于隔离"
            />
          </el-form-item>
          <el-form-item label="限定知识库">
            <el-input
              v-model="kbIdsText"
              placeholder="可选，填知识库 ID，多个用逗号分隔；留空表示该空间下全部"
            />
          </el-form-item>
        </template>

        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSubmit">保存</el-button>
      </template>
    </Dialog>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'SaasKbConfig' })

import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { ContentWrap } from '@/components/ContentWrap'
import { Dialog } from '@/components/Dialog'
import {
  createKbConfig,
  deleteKbConfig,
  getKbConfigPage,
  testKbConfig,
  updateKbConfig,
  KB_PROVIDERS,
  type BrandKbConfigVO
} from '@/api/saas/kb'
import { getBrandList } from '@/api/saas/product'

const router = useRouter()

const loading = ref(false)
const saving = ref(false)
const list = ref<BrandKbConfigVO[]>([])
const formVisible = ref(false)
const formRef = ref<FormInstance>()
const testingId = ref<number | null>(null)
const kbIdsText = ref('')
const brandOptions = ref<{ id: string | number; name: string }[]>([])
/** 打开表单时该配置原本挂的品牌：用来判断「能不能清空」 */
const originalBrandId = ref<string | number | null>(null)

const form = reactive<BrandKbConfigVO>({
  provider: 'builtin',
  brandId: null,
  name: '',
  baseUrl: '',
  apiKey: '',
  enabled: true
})

/**
 * baseUrl 只在「外部 WeKnora」时必填
 *
 * 内置引擎没有外部地址，用同一套 rules 会卡住保存，所以按 provider 动态给规则。
 */
const rules = computed<FormRules>(() => ({
  name: [{ required: true, message: '配置名不能为空', trigger: 'blur' }],
  provider: [{ required: true, message: '请选择接入方式', trigger: 'change' }],
  baseUrl:
    form.provider === 'weknora'
      ? [{ required: true, message: '服务地址不能为空', trigger: 'blur' }]
      : []
}))

const kbProviderLabel = (provider?: string) =>
  KB_PROVIDERS[(provider || 'weknora') as keyof typeof KB_PROVIDERS]?.label || '外部 WeKnora'

/** 品牌展示：优先后端回的品牌名，其次本地品牌表，最后按「公共」处理 */
const brandNameMap = computed(() => {
  const map: Record<string, string> = {}
  brandOptions.value.forEach((b) => (map[String(b.id)] = b.name))
  return map
})

const brandLabel = (row: BrandKbConfigVO) => {
  if (!row.brandId) return ''
  return row.brandName || brandNameMap.value[String(row.brandId)] || ''
}

/**
 * 改回公共库（清空品牌）
 *
 * 后端 `Long brandId` 收到 JSON null 和「字段没传」是同一个值，只看 brandId 无法区分
 * 「要清空」和「不修改」。所以 SaveReqVO 加了 `clearBrandId` 标记：
 * 前端在「原本有品牌 + 现在留空」时传 true，后端用 UpdateWrapper 写 null
 * （updateById 会跳过 null，必须单独走 wrapper 才写得进去）。
 */
const shouldClearBrand = computed(
  () => form.brandId == null && originalBrandId.value != null
)

async function load() {
  loading.value = true
  try {
    const data = await getKbConfigPage({ pageNo: 1, pageSize: 100 })
    list.value = data?.list || []
  } finally {
    loading.value = false
  }
}

/**
 * 品牌下拉
 *
 * 品牌主数据在产品域（prd_brand），saas/brand 只有「当前租户这一条品牌配置」，
 * 给不出列表，所以复用产品域的下拉接口。
 * 该接口要 saas:product:query 权限：没有权限的账号只影响「能不能按品牌分类」，
 * 留空 = 公共库仍然可用，所以这里失败只静默降级，不打断页面。
 */
async function loadBrands() {
  try {
    const data: any = await getBrandList()
    brandOptions.value = (data || []).map((b: any) => ({ id: b.id, name: b.name }))
  } catch {
    brandOptions.value = []
  }
}

function openForm(row?: BrandKbConfigVO) {
  Object.keys(form).forEach((k) => delete (form as any)[k])
  if (row) {
    Object.assign(form, {
      id: row.id,
      name: row.name,
      provider: row.provider || 'weknora',
      // brandId 可能是数字或字符串（雪花 ID 后端会转成字符串），原样回填
      brandId: row.brandId ?? null,
      baseUrl: row.baseUrl,
      weknoraTenantId: row.weknoraTenantId,
      enabled: row.enabled,
      remark: row.remark,
      apiKey: ''
    })
    kbIdsText.value = (row.knowledgeBaseIds || []).join(',')
    originalBrandId.value = row.brandId ?? null
  } else {
    Object.assign(form, {
      provider: 'builtin',
      brandId: null,
      name: '',
      baseUrl: '',
      apiKey: '',
      enabled: true,
      remark: ''
    })
    kbIdsText.value = ''
    originalBrandId.value = null
  }
  formVisible.value = true
}

async function onSubmit() {
  await formRef.value?.validate()
  saving.value = true
  try {
      const payload: BrandKbConfigVO = {
        ...form,
        // 显式带上 brandId：切品牌（A→B）必须传值才生效。
        brandId: form.brandId ?? null,
        // 「原本有品牌、现在留空」= 要改回公共库，必须带这个标记，
        // 否则后端只看到 brandId=null（与「没传」同义），会保持原品牌不动。
        clearBrandId: shouldClearBrand.value,
      knowledgeBaseIds: kbIdsText.value
        ? kbIdsText.value
            .split(',')
            .map((s) => s.trim())
            .filter(Boolean)
        : []
    }
    if (form.id) {
      await updateKbConfig(payload)
      ElMessage.success('已保存')
    } else {
      await createKbConfig(payload)
      ElMessage.success('已创建')
    }
    formVisible.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function onTest(row: BrandKbConfigVO) {
  testingId.value = row.id!
  try {
    const msg = await testKbConfig(row.id!)
    ElMessageBox.alert(String(msg || '无返回'), '连通性测试', { confirmButtonText: '知道了' })
  } finally {
    testingId.value = null
  }
}

async function onDelete(row: BrandKbConfigVO) {
  await ElMessageBox.confirm(`确认删除配置「${row.name}」？`, '提示', { type: 'warning' })
  await deleteKbConfig(row.id!)
  ElMessage.success('已删除')
  load()
}

const gotoEmbedding = () => {
  formVisible.value = false
  router.push('/kb/embedding')
}

onMounted(() => {
  load()
  loadBrands()
})
</script>

<style lang="scss" scoped>
.kb-config {
  padding: 8px;
}

.kb-key {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  color: var(--text-primary, var(--color-palette-1f2937));
}

.kb-key.is-empty {
  color: var(--text-secondary, var(--color-palette-9ca3af));
}

.kb-muted {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.kb-tip {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

/* 限制类提示（比如「暂不支持改回公共库」）要能和普通说明区分开 */
.kb-tip.is-warn {
  color: var(--warning-text, var(--color-palette-b45309));
}

/* 单选两个选项各占一行，副标题才排得开 */
.kb-radio {
  display: flex;
  height: auto;
  padding: 6px 0;
  margin-right: 0;
  align-items: flex-start;

  :deep(.el-radio__label) {
    line-height: 1.4;
  }
}

/* 内置引擎提示卡：用主题变量，深色下不会出现白底块 */
.kb-builtin-card {
  width: 100%;
  padding: 12px 16px;
  background: var(--surface-subtle, var(--color-palette-f7f7fa));
  border: 1px solid var(--border-base, var(--color-palette-e7e7ef));
  border-radius: 8px;
}

.kb-builtin-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.kb-builtin-desc {
  margin: 4px 0 10px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
