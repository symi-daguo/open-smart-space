<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="llm-config-page">
    <!--
      这一页解决的真实问题：原来模型配置只存在数据库里（agent_llm_config 一行），
      界面上没有任何入口 —— 用户登进来看到「助手不可用」，却不知道去哪填 Key。
      现在支持云端（DeepSeek/通义/月之暗面/智谱/OpenAI）与本地（Ollama/vLLM/LM Studio）混用。
    -->
    <el-alert
      class="tip"
      type="info"
      :closable="false"
      show-icon
      title="可以配多个模型，选一个作默认"
      description="站内 AI 助手用「默认模型」对话。云端模型填厂商给的 Key；本地模型（Ollama / vLLM / LM Studio）不用 Key，填内网地址即可，数据不出内网。"
    />

    <AiStatusBar :status="aiStatus" />

    <ContentWrap>
      <div class="toolbar">
        <el-button type="primary" @click="openCreate" v-hasPermi="['saas:agent:llm:create']">
          <Icon icon="ep:plus" class="mr-5px" /> 新增模型
        </el-button>
        <el-button @click="loadAll">
          <Icon icon="ep:refresh" class="mr-5px" /> 刷新
        </el-button>
        <span class="hint">
          共 {{ list.length }} 个配置 · 启用
          {{ list.filter((i) => i.enabled).length }} 个 · 默认
          {{ list.find((i) => i.isDefault)?.name || '未设置' }}
        </span>
      </div>

      <el-table v-loading="loading" :data="list" row-key="id" :show-overflow-tooltip="false">
        <el-table-column label="配置名称" min-width="200">
          <template #default="{ row }">
            <div class="name-cell">
              <span class="name">{{ row.name }}</span>
              <el-tag v-if="row.isDefault" size="small" type="success" effect="plain">默认</el-tag>
            </div>
            <div v-if="row.remark" class="remark">{{ row.remark }}</div>
          </template>
        </el-table-column>

        <el-table-column label="厂商" min-width="170">
          <template #default="{ row }">
            <div class="provider-cell">
              <span>{{ row.providerLabel || row.provider }}</span>
              <el-tag
                size="small"
                :type="row.deployType === 'local' ? 'warning' : 'info'"
                effect="plain"
              >
                {{ row.deployType === 'local' ? '本地' : '云端' }}
              </el-tag>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="模型名" prop="model" min-width="140" show-overflow-tooltip />

        <el-table-column label="接口地址" min-width="230" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono">{{ row.baseUrl }}</span>
          </template>
        </el-table-column>

        <el-table-column label="API Key" min-width="100">
          <template #default="{ row }">
            <span v-if="row.apiKeyConfigured" class="mono">{{ row.apiKeyMask }}</span>
            <el-tag v-else size="small" type="warning" effect="plain">未配置</el-tag>
          </template>
        </el-table-column>

        <el-table-column label="可操作板块" min-width="180">
          <template #default="{ row }">
            <div v-if="row.allowedToolLabels?.length" class="scope-tags">
              <el-tag
                v-for="label in row.allowedToolLabels"
                :key="label"
                size="small"
                effect="plain"
              >
                {{ label }}
              </el-tag>
            </div>
            <span v-else class="muted">不限（全部板块）</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <!-- 开关直接改数据库状态：模型停用后助手会跳过它 -->
            <el-switch
              :model-value="row.enabled"
              :disabled="!hasPermi(['saas:agent:llm:update'])"
              @change="(val) => handleToggleEnabled(row, val as boolean)"
            />
          </template>
        </el-table-column>

        <!-- 4 个按钮平铺会撑宽操作列并把「状态」开关盖住（fixed 列会压在数据列上），
             所以低频的「设为默认 / 删除」收进「更多」，操作列压到 200px。 -->
        <el-table-column label="操作" width="200" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              :loading="testingId === row.id"
              @click="handleTest(row)"
              v-hasPermi="['saas:agent:llm:test']"
            >
              测试
            </el-button>
            <el-button
              link
              type="primary"
              @click="openEdit(row)"
              v-hasPermi="['saas:agent:llm:update']"
            >
              编辑
            </el-button>
            <el-dropdown trigger="click" @command="(cmd: string) => handleMore(cmd, row)">
              <el-button link type="primary">
                更多<Icon icon="ep:arrow-down" class="ml-2px" />
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item
                    command="default"
                    :disabled="row.isDefault || !row.enabled"
                    v-if="hasPermi(['saas:agent:llm:update'])"
                  >
                    设为默认
                  </el-dropdown-item>
                  <el-dropdown-item
                    command="delete"
                    divided
                    v-if="hasPermi(['saas:agent:llm:delete'])"
                  >
                    删除
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </ContentWrap>

    <!-- AI 能力配置：大模型 / 语音转写 / 票据识别（可选能力） -->
    <ContentWrap>
      <div class="ai-cap-title">AI 能力配置（可选）</div>
      <div v-for="cap in aiCapCards" :key="cap.key" class="ai-cap-card">
        <div class="ai-cap-head">
          <div>
            <div class="ai-cap-name">{{ cap.label }}</div>
            <div class="ai-cap-desc">{{ cap.desc }}</div>
          </div>
          <div class="ai-cap-head-right">
            <span class="ai-cap-status" :class="`is-${cap.status}`">{{ cap.statusText }}</span>
            <el-switch v-model="aiForms[cap.key].enabled" size="small" />
            <el-button link type="primary" @click="saveAiCap(cap.key)">保存</el-button>
            <el-button link type="danger" :disabled="!cap.configured" @click="clearAiCap(cap.key)">
              清除密钥
            </el-button>
          </div>
        </div>
        <div class="ai-cap-hint" :class="`is-${cap.status}`">{{ cap.hint }}</div>
        <el-form label-width="92px" class="ai-cap-form">
          <el-form-item label="服务商">
            <el-select v-model="aiForms[cap.key].provider" class="ai-cap-w">
              <el-option
                v-for="p in AI_PROVIDERS[cap.key]"
                :key="p.value"
                :label="p.label"
                :value="p.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="接口地址">
            <el-input v-model="aiForms[cap.key].baseUrl" class="ai-cap-w" placeholder="https://..." />
          </el-form-item>
          <el-form-item label="API Key">
            <el-input
              v-model="aiForms[cap.key].apiKey"
              type="password"
              show-password
              class="ai-cap-w"
              :placeholder="cap.mask ? `已保存：${cap.mask}，留空不修改` : '留空表示不修改'"
            />
          </el-form-item>
          <el-form-item label="模型">
            <el-input v-model="aiForms[cap.key].model" class="ai-cap-w" />
          </el-form-item>
          <el-form-item label="超时(ms)">
            <el-input-number
              v-model="aiForms[cap.key].timeoutMs"
              :min="1000"
              :max="120000"
              :step="1000"
            />
          </el-form-item>
          <el-form-item label="附加配置">
            <el-input
              v-model="aiForms[cap.key].extra"
              type="textarea"
              :rows="2"
              class="ai-cap-w"
              placeholder='JSON 文本；llm 可填 {"inputPricePer1k":0,"outputPricePer1k":0}'
            />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="aiForms[cap.key].remark" class="ai-cap-w" />
          </el-form-item>
        </el-form>
      </div>
      <div class="ai-cap-tip">
        大模型为可选：与上方大模型配置二选一，状态会合并判定；语音转写（ASR）与票据识别（OCR）不配置不影响主流程。
        ASR 走 OpenAI 兼容协议（POST {接口地址}/audio/transcriptions）：选「数字人语料服务（本地）」时接口地址填 http://&lt;主机&gt;:8766/v1、API Key 填语料服务 Token、模型可留空或填 sensevoice / funasr；详见 docs/deployment.md。
      </div>
    </ContentWrap>

    <!-- 新增 / 编辑 -->
    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑模型配置' : '新增模型配置'"
      width="760px"
      top="5vh"
      class="llm-dialog"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="厂商" prop="provider">
          <el-select v-model="form.provider" class="w-full" @change="onProviderChange">
            <el-option-group label="国内云端">
              <el-option
                v-for="p in domesticProviders"
                :key="p.provider"
                :label="p.label"
                :value="p.provider"
              />
            </el-option-group>
            <el-option-group label="境外云端">
              <el-option
                v-for="p in overseasProviders"
                :key="p.provider"
                :label="p.label"
                :value="p.provider"
              />
            </el-option-group>
            <el-option-group label="本地部署（数据不出内网）">
              <el-option
                v-for="p in localProviders"
                :key="p.provider"
                :label="p.label"
                :value="p.provider"
              />
            </el-option-group>
          </el-select>
          <div v-if="currentProvider?.tip" class="form-tip">{{ currentProvider.tip }}</div>
        </el-form-item>

        <el-form-item label="配置名称" prop="name">
          <el-input v-model="form.name" maxlength="64" placeholder="如：DeepSeek 主力、本地 Qwen" />
        </el-form-item>

        <el-form-item label="接口地址" prop="baseUrl">
          <el-input v-model="form.baseUrl" placeholder="https://api.deepseek.com/v1" />
          <div class="form-tip">
            必须是 OpenAI 兼容地址（以 /v1 结尾的最常见）。本地模型填内网 IP，如
            http://127.0.0.1:11434/v1
          </div>
        </el-form-item>

        <el-form-item label="API Key" :required="currentProvider?.needApiKey">
          <el-input
            v-model="form.apiKey"
            type="password"
            show-password
            :placeholder="form.id ? (form.apiKeyConfigured ? '留空表示不修改' : '请填写 Key') : 'sk-...'"
          />
          <div class="form-tip">
            保存后只显示尾号 4 位，任何接口都取不回明文。本地模型一般不用填。
          </div>
        </el-form-item>

        <el-form-item label="模型名" prop="model">
          <el-select
            v-model="form.model"
            class="w-full"
            filterable
            allow-create
            default-first-option
            placeholder="选择或直接输入模型名"
          >
            <el-option v-for="m in currentProvider?.models || []" :key="m" :label="m" :value="m" />
          </el-select>
          <div v-if="currentProvider?.provider === 'ollama'" class="form-tip">
            Ollama 的模型名用本机 `ollama list` 里的名字，如 qwen2.5:7b
          </div>
        </el-form-item>

        <el-form-item label="温度">
          <div class="slider-row">
            <el-slider v-model="form.temperature" :min="0" :max="2" :step="0.1" class="slider" />
            <span class="slider-val">{{ form.temperature }}</span>
          </div>
          <div class="form-tip">越低越稳定（0.2-0.5 适合业务问答），越高越发散</div>
        </el-form-item>

        <el-form-item label="最大回复长度">
          <el-input-number v-model="form.maxTokens" :min="64" :max="32768" :step="128" />
          <div class="form-tip">超出会被模型截断，1024 大约 700-1000 汉字</div>
        </el-form-item>

        <el-form-item label="可操作板块">
          <div class="scope-box">
            <div class="scope-head">
              <span>不勾选 = 不限制（可用全部板块）；勾选后该模型只能在这些板块内操作</span>
              <el-button link type="primary" @click="clearScope">清空（不限）</el-button>
            </div>
            <!--
              原来是一行一个板块、板块名后面横着排 checkbox：
              7 个板块里 5 个只有 1 项工具，右边全空着，整块左挤右空很难看。
              改成三列板块卡：每个板块一张卡，卡内竖排，宽度吃满且扫读更快。
            -->
            <el-checkbox-group v-model="form.allowedTools" class="scope-groups">
              <div v-for="group in toolGroups" :key="group.label" class="scope-card">
                <div class="scope-card-head">
                  <span class="scope-card-title">{{ group.label }}</span>
                  <el-button link type="primary" size="small" @click="toggleGroup(group)">
                    {{ isGroupAllChecked(group) ? '清空' : '全选' }}
                  </el-button>
                </div>
                <el-checkbox
                  v-for="tool in group.tools"
                  :key="tool.toolName"
                  :value="tool.toolName"
                  :label="tool.toolName"
                  class="scope-item"
                >
                  <span class="scope-item-label">{{ tool.label }}</span>
                  <el-tag
                    v-if="tool.riskLevel === 'high'"
                    size="small"
                    type="danger"
                    effect="plain"
                    class="ml-4px"
                  >
                    高风险
                  </el-tag>
                </el-checkbox>
              </div>
            </el-checkbox-group>
          </div>
        </el-form-item>

        <el-form-item label="系统提示词">
          <el-input
            v-model="form.systemPrompt"
            type="textarea"
            :rows="3"
            maxlength="2000"
            show-word-limit
            placeholder="留空使用内置提示词（装饰公司经营助手，只依据数据回答）"
          />
        </el-form-item>

        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="120" placeholder="如：测试环境用的本地模型" />
        </el-form-item>

        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
          <span class="form-tip inline">停用后助手会跳过这个模型</span>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <!-- 连接测试结果 -->
    <el-dialog v-model="testVisible" title="连接测试结果" width="520px">
      <div class="test-result">
        <el-result
          :icon="testResult?.success ? 'success' : 'error'"
          :title="testResult?.success ? '连接成功' : '连接失败'"
          :sub-title="testResult?.message"
        />
        <div v-if="testResult" class="test-meta">
          <div v-if="testResult.latencyMs != null">耗时：{{ testResult.latencyMs }} ms</div>
          <div v-if="testResult.via">探测方式：{{ testResult.via }}</div>
          <div v-if="testResult.modelCount != null">可用模型：{{ testResult.modelCount }} 个</div>
        </div>
      </div>
      <template #footer>
        <el-button type="primary" @click="testVisible = false">知道了</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import type { FormInstance, FormRules } from 'element-plus'
import { checkPermi } from '@/utils/permission'
import { useTitle } from '@/hooks/web/useTitle'
import { getToolCatalog, type AgentToolCatalogVO } from '@/api/saas/agent'
import {
  createLlmConfig,
  deleteLlmConfig,
  getLlmConfigList,
  getLlmProviders,
  setLlmDefault,
  testLlmConnection,
  updateLlmConfig,
  updateLlmEnabled,
  type AgentLlmConfigVO,
  type AgentLlmProviderVO,
  type AgentLlmTestResult
} from '@/api/saas/agent/llm'
import AiStatusBar from './AiStatusBar.vue'
import {
  AI_CLEAR_KEY,
  getAiCapabilityStatus,
  listAiCapabilities,
  saveAiCapability,
  type AiCapabilitySaveVO,
  type AiCapabilityStatusVO,
  type AiCapabilityVO
} from '@/api/saas/ai'

defineOptions({ name: 'SaasAgentLlm' })

const message = useMessage()
useTitle('大模型配置')

const hasPermi = (perms: string[]) => checkPermi(perms)

const loading = ref(false)
const list = ref<AgentLlmConfigVO[]>([])

// ==================== AI 能力配置（大模型 / 语音转写 / 票据识别） ====================

type AiCapKey = 'llm' | 'asr' | 'ocr'

interface AiCapForm {
  capability: AiCapKey
  provider: string
  baseUrl: string
  apiKey: string
  model: string
  timeoutMs: number
  enabled: boolean
  extra: string
  remark: string
}

const AI_PROVIDERS: Record<AiCapKey, { value: string; label: string }[]> = {
  llm: [
    { value: 'openai', label: 'OpenAI 兼容' },
    { value: 'deepseek', label: 'DeepSeek' },
    { value: 'qwen', label: '通义千问' },
    { value: 'moonshot', label: 'Moonshot' },
    { value: 'zhipu', label: '智谱' },
    { value: 'ollama', label: 'Ollama（本地）' },
    { value: 'custom', label: '自定义' }
  ],
  asr: [
    { value: 'sherpa_onnx', label: 'Sherpa-Onnx（本地）' },
    { value: 'dh_corpus', label: '数字人语料服务（本地）' },
    { value: 'openai', label: 'OpenAI 兼容' }
  ],
  ocr: [
    { value: 'rapidocr', label: 'RapidOCR（本地）' },
    { value: 'vision_llm', label: '视觉大模型' },
    { value: 'openai', label: 'OpenAI 兼容' }
  ]
}

const emptyAiForm = (capability: AiCapKey): AiCapForm => ({
  capability,
  provider: '',
  baseUrl: '',
  apiKey: '',
  model: '',
  timeoutMs: 10000,
  enabled: true,
  extra: '',
  remark: ''
})

const aiStatus = ref<AiCapabilityStatusVO | null>(null)
const aiList = ref<AiCapabilityVO[]>([])
const aiSaving = ref(false)
const aiForms = reactive<Record<AiCapKey, AiCapForm>>({
  llm: emptyAiForm('llm'),
  asr: emptyAiForm('asr'),
  ocr: emptyAiForm('ocr')
})

const aiCapCards = computed(() => {
  const status = aiStatus.value
  const list = aiList.value
  const meta: { key: AiCapKey; label: string; desc: string }[] = [
    { key: 'llm', label: '大模型', desc: '可选：与上方大模型配置二选一，状态会合并判定' },
    { key: 'asr', label: '语音转写', desc: '语音转文字（ASR）；本地语料服务接口地址填 http://<主机>:8766/v1' },
    { key: 'ocr', label: '票据识别', desc: '小票 / 单据识别（OCR）' }
  ]
  return meta.map((m) => {
    const s = status?.[m.key]
    const item = list.find((i) => i.capability === m.key)
    const statusValue = s?.status || 'not_configured'
    const statusText =
      s?.statusText ||
      (statusValue === 'available' ? '已连接' : statusValue === 'unavailable' ? '不可用' : '未配置')
    const hint =
      statusValue === 'available'
        ? s?.model
          ? `已连接 · ${s.model}`
          : '已连接'
        : statusValue === 'unavailable'
          ? `不可用：无法连接 ${item?.baseUrl || m.label}`
          : '未配置：不影响主流程，相关 AI 功能会提示不可用'
    return {
      key: m.key,
      label: m.label,
      desc: m.desc,
      status: statusValue,
      statusText,
      hint,
      configured: Boolean(item?.configured),
      mask: item?.apiKeyMasked || ''
    }
  })
})

const refreshAi = async () => {
  try {
    const [st, ls] = await Promise.all([getAiCapabilityStatus(), listAiCapabilities()])
    aiStatus.value = st
    aiList.value = ls || []
    for (const item of aiList.value) {
      const f = aiForms[item.capability]
      f.provider = item.provider || ''
      f.baseUrl = item.baseUrl || ''
      f.model = item.model || ''
      f.timeoutMs = item.timeoutMs || 10000
      f.enabled = Boolean(item.enabled)
      f.extra = item.extra || ''
      f.remark = item.remark || ''
      f.apiKey = ''
    }
  } catch {
    aiStatus.value = null
    aiList.value = []
  }
}

const buildSaveVo = (key: AiCapKey, apiKey: string): AiCapabilitySaveVO => {
  const f = aiForms[key]
  return {
    capability: key,
    provider: f.provider,
    baseUrl: f.baseUrl,
    apiKey,
    model: f.model,
    timeoutMs: Math.min(120000, Math.max(1000, Number(f.timeoutMs) || 10000)),
    enabled: f.enabled,
    extra: f.extra,
    remark: f.remark
  }
}

const saveAiCap = async (key: AiCapKey) => {
  aiSaving.value = true
  try {
    await saveAiCapability(buildSaveVo(key, aiForms[key].apiKey || ''))
    aiForms[key].apiKey = ''
    await refreshAi()
    message.success('AI 能力配置已保存')
  } catch (err: any) {
    message.error(err?.message || '保存失败')
  } finally {
    aiSaving.value = false
  }
}

const clearAiCap = async (key: AiCapKey) => {
  aiSaving.value = true
  try {
    await saveAiCapability(buildSaveVo(key, AI_CLEAR_KEY))
    await refreshAi()
    message.success('已清除该能力密钥')
  } catch (err: any) {
    message.error(err?.message || '清除失败')
  } finally {
    aiSaving.value = false
  }
}
const providers = ref<AgentLlmProviderVO[]>([])
const toolCatalog = ref<AgentToolCatalogVO[]>([])

const domesticProviders = computed(() => providers.value.filter((p) => p.domestic && p.deployType === 'cloud' && p.provider !== 'openai' && p.provider !== 'custom'))
const overseasProviders = computed(() => providers.value.filter((p) => !p.domestic && p.deployType === 'cloud'))
const localProviders = computed(() => providers.value.filter((p) => p.deployType === 'local'))

/**
 * 工具按「板块」分组：勾选粒度是板块，比让用户逐条勾几十个工具好理解。
 * 板块名与启用状态来自后端注册表；已关闭板块的工具直接不展示 ——
 * 授权了也不会被调用，展示出来只会让人以为「勾了就能用」。
 */
const toolGroups = computed(() => {
  const groups: Record<string, { label: string; tools: AgentToolCatalogVO[] }> = {}
  for (const tool of toolCatalog.value) {
    if (tool.moduleEnabled === false) {
      continue
    }
    const board = tool.moduleName || boardOf(tool.toolName)
    if (!groups[board]) {
      groups[board] = { label: board, tools: [] }
    }
    groups[board].tools.push(tool)
  }
  return Object.values(groups)
})

/** 工具名前缀 → 中文板块名。新工具按前缀自动归类，不用改这里 */
const BOARD_LABELS: Record<string, string> = {
  device: '设备控制',
  scene: '场景',
  project: '项目',
  customer: '客户',
  stock: '库存',
  finance: '财务',
  plan: '方案'
}
const boardOf = (toolName: string) => BOARD_LABELS[toolName.split('.')[0]] || '其他'

// ==================== 列表 ====================

const loadAll = async () => {
  loading.value = true
  try {
    const [configs, providerList] = await Promise.all([
      getLlmConfigList(),
      providers.value.length ? Promise.resolve(providers.value) : getLlmProviders()
    ])
    list.value = configs || []
    providers.value = providerList || []
  } finally {
    loading.value = false
  }
}

const handleToggleEnabled = async (row: AgentLlmConfigVO, val: boolean) => {
  try {
    await updateLlmEnabled(row.id!, val)
    row.enabled = val
    message.success(val ? '已启用' : '已停用')
  } catch {
    // 错误原因已由 axios 拦截器统一提示（业务错误 → ElNotification 带 msg，
    // 网络错误 → ElMessage），这里再弹一句固定文案会把具体原因盖住
  }
}

const handleSetDefault = async (row: AgentLlmConfigVO) => {
  try {
    await setLlmDefault(row.id!)
    message.success(`已把「${row.name}」设为默认模型`)
    await loadAll()
  } catch {
    // 错误原因已由 axios 拦截器统一提示（业务错误 → ElNotification 带 msg，
    // 网络错误 → ElMessage），这里再弹一句固定文案会把具体原因盖住
  }
}

/** 「更多」下拉的动作分发：低频操作不占表格宽度 */
const handleMore = (cmd: string, row: AgentLlmConfigVO) => {
  if (cmd === 'default') {
    handleSetDefault(row)
  } else if (cmd === 'delete') {
    handleDelete(row)
  }
}

const handleDelete = async (row: AgentLlmConfigVO) => {
  try {
    await message.delConfirm(`确定删除模型配置「${row.name}」吗？`)
    await deleteLlmConfig(row.id!)
    message.success('已删除')
    await loadAll()
  } catch {}
}

// ==================== 测试连接 ====================

const testingId = ref<number | null>(null)
const testVisible = ref(false)
const testResult = ref<AgentLlmTestResult | null>(null)

const handleTest = async (row: AgentLlmConfigVO) => {
  testingId.value = row.id!
  try {
    testResult.value = await testLlmConnection(row.id!)
    testVisible.value = true
  } catch {
    // 错误原因已由 axios 拦截器统一提示（业务错误 → ElNotification 带 msg，
    // 网络错误 → ElMessage），这里再弹一句固定文案会把具体原因盖住
  } finally {
    testingId.value = null
  }
}

// ==================== 表单 ====================

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()

const emptyForm = () => ({
  id: undefined as number | undefined,
  name: '',
  provider: 'deepseek',
  deployType: 'cloud',
  baseUrl: '',
  apiKey: '',
  apiKeyConfigured: false,
  model: '',
  temperature: 0.3,
  maxTokens: 1024,
  systemPrompt: '',
  allowedTools: [] as string[],
  enabled: true,
  remark: ''
})

const form = reactive(emptyForm())

const currentProvider = computed(() =>
  providers.value.find((p) => p.provider === form.provider)
)

const rules: FormRules = {
  provider: [{ required: true, message: '请选择厂商', trigger: 'change' }],
  name: [{ required: true, message: '请填写配置名称', trigger: 'blur' }],
  baseUrl: [
    { required: true, message: '请填写接口地址', trigger: 'blur' },
    {
      pattern: /^https?:\/\//,
      message: '接口地址必须以 http:// 或 https:// 开头',
      trigger: 'blur'
    }
  ],
  model: [{ required: true, message: '请填写或选择模型名', trigger: 'change' }]
}

const onProviderChange = (provider: string) => {
  const preset = providers.value.find((p) => p.provider === provider)
  if (!preset) return
  form.deployType = preset.deployType
  form.baseUrl = preset.baseUrl
  form.model = preset.models?.[0] || ''
  // 配置名没填过就按厂商带一个，省一次输入
  if (!form.name || providers.value.some((p) => p.label === form.name)) {
    form.name = preset.label.replace('（本地）', '')
  }
}

const openCreate = async () => {
  Object.assign(form, emptyForm())
  if (!toolCatalog.value.length) {
    toolCatalog.value = (await getToolCatalog()) || []
  }
  onProviderChange(form.provider)
  dialogVisible.value = true
}

const openEdit = async (row: AgentLlmConfigVO) => {
  if (!toolCatalog.value.length) {
    toolCatalog.value = (await getToolCatalog()) || []
  }
  Object.assign(form, {
    id: row.id,
    name: row.name || '',
    provider: row.provider || 'custom',
    deployType: row.deployType || 'cloud',
    baseUrl: row.baseUrl || '',
    // 编辑时 Key 不动：留空 = 不改，后端会保留原值
    apiKey: '',
    apiKeyConfigured: !!row.apiKeyConfigured,
    model: row.model || '',
    temperature: Number(row.temperature ?? 0.3),
    maxTokens: row.maxTokens ?? 1024,
    systemPrompt: row.systemPrompt || '',
    allowedTools: [...(row.allowedTools || [])],
    enabled: !!row.enabled,
    remark: row.remark || ''
  })
  dialogVisible.value = true
}

const clearScope = () => {
  form.allowedTools = []
}

/** 某板块下的工具是否已全选 —— 用来切换「全选 / 清空」文案 */
const isGroupAllChecked = (group: { tools: AgentToolCatalogVO[] }) =>
  group.tools.length > 0 && group.tools.every((t) => form.allowedTools.includes(t.toolName))

/** 板块级一键勾选/取消：7 个板块逐个点太碎 */
const toggleGroup = (group: { tools: AgentToolCatalogVO[] }) => {
  const names = group.tools.map((t) => t.toolName)
  if (isGroupAllChecked(group)) {
    form.allowedTools = form.allowedTools.filter((t) => !names.includes(t))
  } else {
    form.allowedTools = Array.from(new Set([...form.allowedTools, ...names]))
  }
}

const handleSave = async () => {
  if (!formRef.value) return
  await formRef.value.validate()
  saving.value = true
  try {
    const payload = {
      id: form.id,
      name: form.name,
      provider: form.provider,
      deployType: form.deployType,
      baseUrl: form.baseUrl,
      apiKey: form.apiKey || undefined,
      model: form.model,
      temperature: form.temperature,
      maxTokens: form.maxTokens,
      systemPrompt: form.systemPrompt || undefined,
      allowedTools: form.allowedTools,
      enabled: form.enabled,
      remark: form.remark || undefined
    }
    if (form.id) {
      await updateLlmConfig(payload)
      message.success('已保存')
    } else {
      await createLlmConfig(payload)
      message.success('已新增')
    }
    dialogVisible.value = false
    await loadAll()
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  loadAll()
  refreshAi()
})
</script>

<style lang="scss" scoped>
/* 弹窗内容比一屏长：只让弹窗主体滚动，标题和底部按钮固定住 */
:deep(.llm-dialog) {
  .el-dialog__body {
    max-height: 68vh;
    overflow-y: auto;
    padding-top: 8px;
  }
}

.llm-config-page {
  .tip {
    margin-bottom: 12px;
  }

  .toolbar {
    display: flex;
    align-items: center;
    gap: 12px;
    margin-bottom: 12px;
  }

  .hint {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  .name-cell {
    display: flex;
    align-items: center;
    gap: 8px;
    /* flex 子项默认 min-width:auto 不会缩小，必须显式置 0 才能触发省略号 */
    min-width: 0;
  }

  .name {
    /* 名称单行省略：之前没限制，'MiniMax M3（云端）' 被折成两行 */
    overflow: hidden;
    font-weight: 600;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .remark {
    margin-top: 2px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  .provider-cell {
    display: flex;
    align-items: center;
    gap: 6px;
  }

  .mono {
    font-family: var(--el-font-family-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
    font-size: 12px;
  }

  .scope-tags {
    display: flex;
    flex-wrap: wrap;
    gap: 4px;
  }

  .muted {
    color: var(--el-text-color-placeholder);
    font-size: 12px;
  }

  .form-tip {
    margin-top: 2px;
    font-size: 12px;
    line-height: 1.6;
    color: var(--el-text-color-secondary);
  }

  .form-tip.inline {
    margin-top: 0;
    margin-left: 8px;
  }

  .slider-row {
    display: flex;
    align-items: center;
    gap: 12px;
    width: 100%;
  }

  .slider {
    flex: 1;
  }

  .slider-val {
    width: 32px;
    font-family: var(--el-font-family-mono, ui-monospace, monospace);
    font-size: 13px;
  }

  .scope-box {
    width: 100%;
    padding: 8px 12px;
    border: 1px solid var(--el-border-color-lighter);
    border-radius: 6px;
    background: var(--el-fill-color-lighter);
  }

  .scope-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 6px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  /* 三列板块卡：每张卡内竖排，宽度吃满，不再出现大片右侧留白 */
  .scope-groups {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 8px;
    width: 100%;
  }

  .scope-card {
    padding: 6px 10px 8px;
    border: 1px solid var(--el-border-color-lighter);
    border-radius: 6px;
    background: var(--el-bg-color);
  }

  .scope-card-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 2px;
    padding-bottom: 2px;
    border-bottom: 1px dashed var(--el-border-color-lighter);
  }

  .scope-card-title {
    font-size: 12px;
    font-weight: 600;
    color: var(--el-text-color-regular);
  }

  /* 卡内复选框独占一行，避免两项挤在一行折行 */
  .scope-item {
    display: flex;
    height: 26px;
    margin-right: 0;
  }

  .scope-item-label {
    font-size: 13px;
  }

  /* 弹窗较窄时退成两列，再窄成一列 */
  @media (max-width: 900px) {
    .scope-groups {
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }
  }

  .test-meta {
    font-size: 13px;
    line-height: 1.9;
    color: var(--el-text-color-regular);
    text-align: center;
  }

  .ai-cap-title {
    margin-bottom: 12px;
    font-size: 15px;
    font-weight: 600;
    color: var(--el-text-color-regular);
  }

  .ai-cap-card {
    padding: 14px 16px;
    margin-bottom: 12px;
    border: 1px solid var(--el-border-color-lighter);
    border-radius: 8px;
    background: var(--el-bg-color);
  }

  .ai-cap-head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 12px;
    margin-bottom: 6px;
  }

  .ai-cap-head-right {
    display: inline-flex;
    align-items: center;
    gap: 10px;
  }

  .ai-cap-name {
    font-size: 13px;
    font-weight: 600;
    color: var(--el-text-color-regular);
  }

  .ai-cap-desc {
    margin-top: 2px;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  .ai-cap-hint {
    margin: 2px 0 10px;
    font-size: 12px;
    line-height: 1.7;
    color: var(--el-text-color-secondary);

    &.is-unavailable {
      color: var(--el-color-danger);
    }

    &.is-available {
      color: var(--el-color-success);
    }
  }

  .ai-cap-form {
    max-width: 720px;
  }

  .ai-cap-w {
    max-width: 420px;
  }

  .ai-cap-status {
    font-size: 13px;
    color: var(--el-text-color-secondary);

    &.is-available {
      color: var(--el-color-success);
    }

    &.is-unavailable {
      color: var(--el-color-danger);
    }
  }

  .ai-cap-tip {
    font-size: 12px;
    line-height: 1.7;
    color: var(--el-text-color-secondary);
  }
}
</style>
