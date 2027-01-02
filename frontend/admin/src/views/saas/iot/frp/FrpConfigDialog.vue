<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="`frpc 客户端配置${instanceName ? ' · ' + instanceName : ''}`"
    width="760px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-12px"
      title="token 是占位符，需要现场替换"
      description="配置里 auth.token 写的是 {{FRP_TOKEN}}，请把它换成 frps 的真实密钥后再启动客户端；替换后的文件按密钥对待，别贴到群聊、工单或代码仓库。"
    />

    <div class="meta-row">
      <el-radio-group v-model="format" size="small" @change="loadConfig">
        <el-radio-button value="toml">TOML（frp 0.52+）</el-radio-button>
        <el-radio-button value="ini">INI（frp 0.51 及以前）</el-radio-button>
      </el-radio-group>
      <span class="meta-hint">
        版本对不上客户端会直接报语法错误，按现场装的版本选
      </span>
    </div>

    <div v-if="accessUrl" class="access-row">
      <span class="access-label">服务端访问地址</span>
      <el-link type="primary" :href="accessUrl" target="_blank" :underline="false">{{ accessUrl }}</el-link>
      <span class="meta-hint">（远程端口 {{ remotePort }}，隧道通了这个地址就能打开 HA）</span>
    </div>

    <div class="config-box" v-loading="loading">
      <div class="config-box__head">
        <span>{{ filename || 'frpc 配置' }}</span>
        <div class="config-box__actions">
          <el-button link type="primary" @click="copyConfig">
            <Icon icon="ep:copy-document" class="mr-4px" /> 复制
          </el-button>
          <el-button link type="primary" @click="downloadConfig">
            <Icon icon="ep:download" class="mr-4px" /> 下载
          </el-button>
        </div>
      </div>
      <pre class="config-box__body">{{ content }}</pre>
    </div>

    <div class="foot-hint">
      配置放到 HA 所在机器的 frpc 目录，执行
      <code>frpc -c {{ filename || 'frpc.toml' }}</code>
      ；进程起来后回本页点「刷新状态」确认隧道在线。
    </div>

    <template #footer>
      <el-button type="primary" @click="dialogVisible = false">知道了</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useClipboard } from '@vueuse/core'
import { getFrpConfig, type FrpConfigVO } from '@/api/saas/iot/frp'

defineOptions({ name: 'SaasIotFrpConfigDialog' })

const message = useMessage()
const { copy } = useClipboard({ legacy: true })

const dialogVisible = ref(false)
const loading = ref(false)
const format = ref<'toml' | 'ini'>('toml')
const instanceId = ref<number>()
const instanceName = ref('')
const content = ref('')
const filename = ref('')
const accessUrl = ref('')
const remotePort = ref<number>()

/**
 * 打开配置弹窗
 *
 * @param id     HA 实例编号
 * @param name   实例名，仅用于标题
 * @param preset 「启用隧道」接口已经返回了一份 TOML，可以直接铺上，省一次请求
 */
const open = async (id: number, name?: string, preset?: FrpConfigVO) => {
  dialogVisible.value = true
  instanceId.value = id
  instanceName.value = name || ''
  format.value = 'toml'
  content.value = ''
  filename.value = ''
  accessUrl.value = ''
  remotePort.value = undefined

  if (preset?.content) {
    applyConfig(preset)
    return
  }
  await loadConfig()
}
defineExpose({ open })

const applyConfig = (data: FrpConfigVO) => {
  content.value = data.content
  filename.value = data.filename
  accessUrl.value = data.accessUrl || ''
  remotePort.value = data.remotePort
}

const loadConfig = async () => {
  if (!instanceId.value) return
  loading.value = true
  try {
    const data = await getFrpConfig(instanceId.value, format.value)
    applyConfig(data)
  } finally {
    loading.value = false
  }
}

const copyConfig = async () => {
  if (!content.value) return
  await copy(content.value)
  message.success('已复制，记得把 {{FRP_TOKEN}} 替换成真实密钥')
}

/** 用 Blob 下载，不额外开后端导出接口：内容本来就是现成的文本 */
const downloadConfig = () => {
  if (!content.value) return
  const blob = new Blob([content.value], { type: 'text/plain;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename.value || 'frpc.toml'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
</script>

<style lang="scss" scoped>
.meta-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.meta-hint {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.access-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--el-fill-color-light, var(--color-palette-f5f7fa));
  font-size: 13px;
}

.access-label {
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.config-box {
  border: 1px solid var(--el-border-color-lighter, var(--color-palette-ebeef5));
  border-radius: 8px;
  overflow: hidden;
}

.config-box__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  background: var(--el-fill-color-light, var(--color-palette-f5f7fa));
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.config-box__actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.config-box__body {
  margin: 0;
  padding: 12px;
  max-height: 360px;
  overflow: auto;
  font-family: Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
  white-space: pre;
  color: var(--text-primary, var(--color-palette-17407f));
}

.foot-hint {
  margin-top: 12px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));

  code {
    padding: 4px 4px;
    border-radius: 4px;
    background: var(--el-fill-color-light, var(--color-palette-f5f7fa));
    font-family: Menlo, Consolas, monospace;
  }
}
</style>
