<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="kb-embedding">
    <ContentWrap>
      <el-alert type="info" :closable="false" class="mb-12px">
        <template #title>
          内置知识库靠这里配置的 embedding 服务把文档切块转成向量，没配好文档会一直停在「待解析 /
          失败」。 测试连接用的是<b>已保存</b>的配置，改完请先保存再测。
        </template>
      </el-alert>

      <el-alert
        v-if="!embeddingReady"
        type="warning"
        :closable="false"
        show-icon
        class="mb-12px"
      >
        <template #title>
          未配置/未启用 embedding：当前为关键词检索模式（语义检索未启用），可先配置。
        </template>
      </el-alert>

      <el-form
        ref="formRef"
        v-loading="loading"
        :model="form"
        :rules="rules"
        label-width="130px"
        class="kb-form"
      >
        <el-form-item label="厂商" prop="provider">
          <el-select v-model="form.provider" class="!w-260px" @change="onProviderChange">
            <el-option
              v-for="p in PROVIDER_PRESETS"
              :key="p.value"
              :label="p.label"
              :value="p.value"
            />
          </el-select>
          <div class="kb-tip">选厂商会自动填好服务地址与模型，自建服务选「自定义」自己填</div>
        </el-form-item>

        <el-form-item label="服务地址" prop="baseUrl">
          <el-input
            v-model="form.baseUrl"
            placeholder="https://dashscope.aliyuncs.com/compatible-mode/v1"
          />
          <div class="kb-tip">OpenAI 兼容的 /v1 地址，不要带 /embeddings 后缀</div>
        </el-form-item>

        <el-form-item label="API Key" prop="apiKey">
          <el-input
            v-model="form.apiKey"
            type="password"
            show-password
            :placeholder="form.hasApiKey ? '留空表示不修改现有 Key' : '填厂商控制台创建的 API Key'"
          />
          <div class="kb-tip">
            留空表示不修改现有 Key。
            <span v-if="form.hasApiKey">当前已配置：{{ form.apiKeyMasked || '已设置' }}</span>
            <span v-else>当前还没有配置 Key</span>
          </div>
        </el-form-item>

        <el-form-item label="模型" prop="model">
          <el-input v-model="form.model" placeholder="text-embedding-v4" class="!w-320px" />
        </el-form-item>

        <el-form-item label="向量维度">
          <el-input :model-value="String(form.dimensions)" disabled class="!w-160px" />
          <div class="kb-tip">
            维度由模型决定，页面不允许直接改。若要换维度需重建全部文档索引（改了旧向量查不出来）。
          </div>
        </el-form-item>

        <el-form-item label="批大小">
          <el-input-number v-model="form.batchSize" :min="1" :max="10" :step="1" />
          <div class="kb-tip">
            一次请求提交多少块文本，上限
            10（厂商硬限制，填大也会被后端压回来）。报「请求过大」时调小。
          </div>
        </el-form-item>

        <el-form-item label="启用">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
          <span class="kb-tip-inline">停用后新文档不会向量化，已有向量仍可检索</span>
        </el-form-item>

        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            maxlength="255"
            class="!w-480px"
          />
        </el-form-item>

        <el-form-item>
          <el-button
            type="primary"
            :loading="saving"
            @click="onSubmit"
            v-hasPermi="['saas:kb:embedding:update']"
          >
            保存
          </el-button>
          <el-button :loading="testing" @click="onTest" v-hasPermi="['saas:kb:embedding:query']">
            <Icon icon="ep:connection" class="mr-4px" /> 测试连接
          </el-button>
          <el-button :loading="loading" @click="load">重新加载</el-button>
        </el-form-item>

        <!-- 常驻提示：配过/换过模型后，旧文档必须重建才会进向量索引 -->
        <el-alert type="info" :closable="false" class="mb-12px">
          <template #title>
            配置或更换向量模型后，请到『知识库文档』对已有文档点击『重建』，否则旧文档仍为关键词索引。
          </template>
        </el-alert>

        <!-- 测试结论：后端返回一句中文，原样展示，不二次加工 -->
        <el-form-item v-if="testMsg" label="测试结果">
          <div class="kb-test-result" :class="testFailed ? 'is-fail' : 'is-ok'">
            {{ testMsg }}
          </div>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap v-if="form.hasApiKey" class="mt-12px">
      <div class="kb-note">
        <Icon icon="ep:info-filled" class="kb-note-icon" />
        <div>
          <div>换厂商或换模型后，旧文档的向量与新的向量不在同一空间，检索会失效。</div>
          <div>要切换时：先改配置保存，再到「知识库文档」页逐个点「重建索引」。</div>
        </div>
      </div>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
defineOptions({ name: 'SaasKbEmbedding' })

import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { ContentWrap } from '@/components/ContentWrap'
import {
  getKbEmbedding,
  saveKbEmbedding,
  testKbEmbedding,
  type KbEmbeddingConfigVO
} from '@/api/saas/kb'

/**
 * 厂商预设
 *
 * 只填「地址 + 模型」两项，Key 让人自己去厂商控制台取 ——
 * 预设里放 Key 就是把别人的额度写进代码，绝对不能做。
 */
const PROVIDER_PRESETS = [
  {
    // 首选：emo-01 固定 1536 维，与 kb_chunk.embedding 的 vector(1536) 正好对上。
    // 注意它不是 OpenAI 协议（请求用 texts + type），后端按 provider=minimax 走单独分支，
    // 这里只要把地址和模型填对即可。
    value: 'minimax',
    label: 'MiniMax 稀宇（推荐）',
    baseUrl: 'https://api.minimaxi.com/v1',
    model: 'embo-01'
  },
  {
    value: 'qwen',
    label: '通义千问（阿里百炼）',
    baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1',
    model: 'text-embedding-v4'
  },
  {
    // bge-m3 固定 1024 维，而列是 vector(1536)，选了会在保存/建库时被维度校验拦下。
    // 保留这一项是为了私有化客户将来把列改成 1024 时还能用，label 里写明限制免得踩坑。
    value: 'siliconflow',
    label: '硅基流动（bge-m3，1024 维，与当前列不兼容）',
    baseUrl: 'https://api.siliconflow.cn/v1',
    model: 'BAAI/bge-m3'
  },
  {
    value: 'openai',
    label: 'OpenAI',
    baseUrl: 'https://api.openai.com/v1',
    model: 'text-embedding-3-small'
  },
  { value: 'custom', label: '自定义（OpenAI 兼容）', baseUrl: '', model: '' }
]

// 与 kb_chunk.embedding 的 vector(1536) 强绑定：MiniMax embo-01 固定 1536，
// 通义 text-embedding-v4 也可指定 1536。改这里必须同时 ALTER 列并重建 HNSW 索引。
const DEFAULT_DIMENSIONS = 1536

const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const formRef = ref<FormInstance>()
const testMsg = ref('')
/** embedding 是否就绪：已配置且启用且维度正确才为 true；未配置/停用/失败按 false 兜底 */
const embeddingReady = ref(false)
/** 后端返回的结论里带「失败」就算失败 —— 接口返回的是人话，不是布尔值 */
const testFailed = computed(() => /失败|错误|异常|无法/.test(testMsg.value))

const form = reactive<KbEmbeddingConfigVO>({
  provider: 'qwen',
  baseUrl: '',
  apiKey: '',
  model: '',
  dimensions: DEFAULT_DIMENSIONS,
  batchSize: 10,
  enabled: 1,
  remark: '',
  hasApiKey: false,
  apiKeyMasked: ''
})

const rules: FormRules = {
  provider: [{ required: true, message: '请选择厂商', trigger: 'change' }],
  baseUrl: [{ required: true, message: '服务地址不能为空', trigger: 'blur' }],
  model: [{ required: true, message: '模型不能为空', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    const data: any = await getKbEmbedding()
    if (data) {
      Object.assign(form, {
        provider: data.provider || 'qwen',
        baseUrl: data.baseUrl || '',
        model: data.model || '',
        dimensions: data.dimensions || DEFAULT_DIMENSIONS,
        batchSize: data.batchSize || 10,
        enabled: data.enabled ?? 1,
        remark: data.remark || '',
        hasApiKey: !!data.hasApiKey,
        apiKeyMasked: data.apiKeyMasked || '',
        // 每次加载都清空，避免把上次输入的 Key 留在内存里又被提交
        apiKey: ''
      })
    } else {
      // 从未配置过：给一份预设，用户只补 Key 就能用
      onProviderChange('qwen')
    }
    embeddingReady.value = data?.ready === true
  } finally {
    loading.value = false
  }
}

/** 切厂商自动带出预设地址与模型；自定义则清空让人填 */
function onProviderChange(value: string) {
  const preset = PROVIDER_PRESETS.find((p) => p.value === value)
  form.provider = value
  form.baseUrl = preset?.baseUrl || ''
  form.model = preset?.model || ''
  // 换厂商后旧的测试结论不再成立
  testMsg.value = ''
}

async function onSubmit() {
  await formRef.value?.validate()
  saving.value = true
  try {
    const payload: KbEmbeddingConfigVO = {
      provider: form.provider,
      baseUrl: form.baseUrl,
      model: form.model,
      dimensions: form.dimensions,
      batchSize: form.batchSize,
      enabled: form.enabled,
      remark: form.remark,
      // 留空表示不改：传空串让后端跳过 key 更新
      apiKey: form.apiKey || ''
    }
    await saveKbEmbedding(payload)
    ElMessage.success('已保存')
    form.apiKey = ''
    load()
  } finally {
    saving.value = false
  }
}

async function onTest() {
  testing.value = true
  testMsg.value = ''
  try {
    const msg = await testKbEmbedding()
    testMsg.value = String(msg || '无返回')
  } catch (e: any) {
    testMsg.value = typeof e === 'string' && e !== 'error' ? e : '测试失败：请求异常'
  } finally {
    testing.value = false
  }
}

onMounted(load)
</script>

<style lang="scss" scoped>
.kb-embedding {
  padding: 8px;
}

.kb-form {
  max-width: 760px;
}

.kb-tip {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.kb-tip-inline {
  margin-left: 10px;
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

/* 测试结论：成功/失败两套配色都走主题的状态色，深色下不会出现白底块 */
.kb-test-result {
  width: 100%;
  padding: 8px 12px;
  font-size: 13px;
  line-height: 1.6;
  word-break: break-all;
  border-radius: 6px;

  &.is-ok {
    color: var(--success-text, var(--color-palette-047857));
    background: var(--state-success-bg, var(--color-palette-ecfdf5));
    border: 1px solid var(--state-success-border, var(--color-palette-a7f3d0));
  }

  &.is-fail {
    color: var(--danger-text, var(--color-palette-b91c1c));
    background: var(--state-danger-bg, var(--color-palette-fef2f2));
    border: 1px solid var(--state-danger-border, var(--color-palette-fecaca));
  }
}

.kb-note {
  display: flex;
  gap: 8px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.kb-note-icon {
  margin-top: 2px;
  color: var(--warning-text, var(--color-palette-b45309));
}
</style>
