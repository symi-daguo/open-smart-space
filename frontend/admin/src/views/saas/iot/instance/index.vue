<template>
  <div class="iot-page">
    <ContentWrap>
      <el-form
        class="-mb-15px"
        :model="queryParams"
        ref="queryFormRef"
        :inline="true"
        label-width="76px"
      >
        <el-form-item label="实例名称" prop="name">
          <el-input
            v-model="queryParams.name"
            placeholder="名称关键字"
            clearable
            class="!w-200px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-140px">
            <el-option v-for="(v, k) in INSTANCE_STATUS" :key="k" :label="v.label" :value="Number(k)" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button
            type="primary"
            plain
            @click="openForm('create')"
            v-hasPermi="['saas:iot:instance:create']"
          >
            <Icon icon="ep:plus" class="mr-5px" /> 新增实例
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <div class="toolbar-row">
        <div class="left-hint">
          共 <b>{{ total }}</b> 个实例
          <span class="sub-hint">健康检查会逐个用 5 秒超时探活，结果直接写回状态</span>
        </div>
        <el-button
          :loading="checking"
          v-hasPermi="['saas:iot:instance:health']"
          @click="handleHealthCheck"
        >
          <Icon icon="ep:first-aid-kit" class="mr-5px" /> 健康检查
        </el-button>
      </div>

      <el-table v-loading="loading" :data="list" class="saas-table" row-key="id">
        <el-table-column label="实例" min-width="260">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div class="cell-sub">
              {{ row.baseUrl }}
              <!-- virtual:// 是内置模拟器通道，不是真的 HA：不标出来，客户会以为系统已经接了他家的设备 -->
              <el-tag v-if="isVirtual(row.baseUrl)" size="small" type="warning" class="ml-4px">
                模拟
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="130" align="center">
          <template #default="{ row }">
            <el-tooltip
              :disabled="!row.lastError"
              :content="row.lastError || ''"
              placement="top"
              :show-after="200"
            >
              <el-tag :type="statusOf(row.status).type" effect="light" round>
                {{ statusOf(row.status).label }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="版本" width="120" align="center">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.version || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="部署位置" min-width="140">
          <template #default="{ row }">
            <span class="cell-sub">{{ row.location || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="最后在线" width="170" align="center">
          <template #default="{ row }">
            <span class="cell-sub">
              {{ row.lastHeartbeat ? formatDate(row.lastHeartbeat, 'YYYY-MM-DD HH:mm') : '从未成功' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="260" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              :loading="testingId === row.id"
              @click="handleTest(row)"
              v-hasPermi="['saas:iot:instance:test']"
            >
              测试连接
            </el-button>
            <el-button
              link
              type="primary"
              @click="openFrp(row)"
              v-hasPermi="['saas:iot:instance:frp']"
            >
              内网穿透
            </el-button>
            <el-button
              link
              type="primary"
              @click="openForm('update', row.id)"
              v-hasPermi="['saas:iot:instance:update']"
            >
              编辑
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleDelete(row)"
              v-hasPermi="['saas:iot:instance:delete']"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <!-- 新增 / 编辑 -->
    <InstanceForm ref="formRef" @success="getList" />

    <!-- frp 配置 -->
    <el-dialog
      v-model="frpVisible"
      title="生成内网穿透配置"
      width="680px"
      :close-on-click-modal="false"
      append-to-body
    >
      <el-alert
        type="info"
        :closable="false"
        show-icon
        class="mb-12px"
        title="家宽没有公网 IP 时，用 frp 把 HA 映射到公网服务器"
        description="下面的配置里 local_ip / local_port 取自实例地址本身，不需要手填；token 是占位符，复制后替换成 frp 服务端的真实密钥。"
      />
      <el-form ref="frpFormRef" :model="frpForm" :rules="frpRules" label-width="120px">
        <el-form-item label="配置格式" prop="format">
          <el-radio-group v-model="frpForm.format" size="small">
            <el-radio-button value="toml">TOML（frp 0.52+）</el-radio-button>
            <el-radio-button value="ini">INI（0.51 及以前）</el-radio-button>
          </el-radio-group>
          <span class="form-hint">两种格式互不兼容，拿错格式 frpc 只会报语法错误</span>
        </el-form-item>
        <el-form-item label="服务端地址" prop="serverAddr">
          <el-input v-model="frpForm.serverAddr" placeholder="frp 服务端公网 IP 或域名" maxlength="128" />
        </el-form-item>
        <el-form-item label="服务端端口" prop="serverPort">
          <el-input-number v-model="frpForm.serverPort" :min="1" :max="65535" controls-position="right" />
          <span class="form-hint">frps 的 bind_port，默认 7000</span>
        </el-form-item>
        <el-form-item label="公网映射端口" prop="remotePort">
          <el-input-number v-model="frpForm.remotePort" :min="1" :max="65535" controls-position="right" />
          <span class="form-hint">映射后通过 服务端地址:该端口 访问 HA</span>
        </el-form-item>
      </el-form>

      <div v-if="frpText" class="frp-result">
        <div class="frp-result__head">
          <span>{{ frpFileName }}</span>
          <el-button link type="primary" @click="copyFrp">
            <Icon icon="ep:copy-document" class="mr-4px" /> 复制
          </el-button>
        </div>
        <pre class="frp-result__body">{{ frpText }}</pre>
      </div>

      <template #footer>
        <el-button @click="frpVisible = false">关闭</el-button>
        <el-button type="primary" :loading="frpLoading" @click="submitFrp">生成配置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useClipboard } from '@vueuse/core'
import { formatDate } from '@/utils/formatTime'
import { useTitle } from '@/hooks/web/useTitle'
import InstanceForm from './InstanceForm.vue'
import {
  INSTANCE_STATUS,
  getInstancePage,
  deleteInstance,
  testInstance,
  healthCheck,
  generateFrpConfig,
  type HaInstanceVO,
  type FrpConfigReq
} from '@/api/saas/iot/instance'

defineOptions({ name: 'SaasIotInstance' })

useTitle('HA 实例')

const message = useMessage()
const { copy } = useClipboard({ legacy: true })

const loading = ref(true)
const checking = ref(false)
const testingId = ref<number | undefined>(undefined)
const list = ref<HaInstanceVO[]>([])
const total = ref(0)
const queryFormRef = ref()

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  name: undefined as string | undefined,
  status: undefined as number | undefined
})

const statusOf = (status?: number) =>
  INSTANCE_STATUS[(status ?? 0) as keyof typeof INSTANCE_STATUS] || INSTANCE_STATUS[0]

/** 内置模拟器通道：baseUrl 以 virtual:// 开头，数据全部来自 VirtualHaClient 的脚本化返回 */
const isVirtual = (baseUrl?: string) => String(baseUrl || '').startsWith('virtual://')

const getList = async () => {
  loading.value = true
  try {
    const data = await getInstancePage(queryParams)
    list.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}

const resetQuery = () => {
  queryParams.name = undefined
  queryParams.status = undefined
  handleQuery()
}

// ============ 表单 ============

const formRef = ref<InstanceType<typeof InstanceForm>>()

const openForm = (type: string, id?: number) => {
  formRef.value?.open(type === 'create' ? undefined : id)
}

// ============ 行操作 ============

/**
 * 测试连接：接口永远返回 200，成功与否看 success
 * 失败原因是业务结果（连不上 / 令牌错），所以用 error 提示而不是当成接口异常
 */
const handleTest = async (row: HaInstanceVO) => {
  testingId.value = row.id
  try {
    const result = await testInstance(row.id!)
    if (result.success) {
      message.success(result.message)
    } else {
      message.error(result.message)
    }
    await getList()
  } finally {
    testingId.value = undefined
  }
}

const handleHealthCheck = async () => {
  checking.value = true
  try {
    const results = await healthCheck()
    const ok = results.filter((item: any) => item.success).length
    const failedItems = results.filter((item: any) => !item.success)
    if (failedItems.length === 0) {
      message.success(`健康检查完成：${ok} 个实例全部在线`)
    } else {
      // 带上首个失败原因：表没建、令牌错这类问题，只提示「N 个异常」用户还得逐个点进去猜
      message.warning(
        `健康检查完成：${ok} 个在线，${failedItems.length} 个异常。首个原因：${
          failedItems[0].message || '未知'
        }`
      )
    }
    await getList()
  } finally {
    checking.value = false
  }
}

const handleDelete = async (row: HaInstanceVO) => {
  await message.delConfirm(`确定删除实例「${row.name}」吗？下面还挂着设备时不允许删除`)
  await deleteInstance(row.id!)
  message.success('删除成功')
  await getList()
}

// ============ frp ============

const frpVisible = ref(false)
const frpLoading = ref(false)
const frpText = ref('')
const frpInstanceId = ref<number>()
const frpFormRef = ref()
const frpForm = reactive<FrpConfigReq>({
  serverAddr: '',
  serverPort: 7000,
  remotePort: 18123,
  // 默认 TOML：现场新装的 frpc（0.6x/0.7x）只认 TOML，INI 是给 0.51 老机器的
  format: 'toml'
})

/** 结果区标题跟著实际格式走，避免「标题写 .ini、内容是 TOML」这种误导 */
const frpFileName = computed(() => (frpForm.format === 'ini' ? 'frpc.ini' : 'frpc.toml'))

const frpRules = reactive({
  serverAddr: [{ required: true, message: '请填写 frp 服务端地址', trigger: 'blur' }],
  remotePort: [{ required: true, message: '请填写公网映射端口', trigger: 'blur' }]
})

const openFrp = (row: HaInstanceVO) => {
  frpInstanceId.value = row.id
  frpText.value = ''
  frpFormRef.value?.clearValidate()
  frpVisible.value = true
}

const submitFrp = async () => {
  const valid = await frpFormRef.value?.validate()
  if (!valid) return
  frpLoading.value = true
  try {
    const data = await generateFrpConfig(frpInstanceId.value!, { ...frpForm })
    frpText.value = data.frpConfigText
    message.success('配置已生成并保存')
    await getList()
  } finally {
    frpLoading.value = false
  }
}

const copyFrp = async () => {
  await copy(frpText.value)
  message.success('已复制到剪贴板')
}

onMounted(getList)
</script>

<style lang="scss" scoped>
.iot-page {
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
  color: var(--text-secondary, #8a8a9e);

  b {
    color: var(--text-primary, #17407f);
    font-variant-numeric: tabular-nums;
  }
}

.sub-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary);
}

.cell-main {
  font-weight: 500;
  color: var(--text-primary, #17407f);
}

.cell-sub {
  font-size: 12px;
  color: var(--text-secondary, #8a8a9e);
  margin-top: 4px;
}

.form-hint {
  margin-left: 12px;
  font-size: 12px;
  color: var(--text-secondary, #8a8a9e);
}

.frp-result {
  margin-top: 8px;
  border: 1px solid var(--el-border-color-lighter, #ebeef5);
  border-radius: 8px;
  overflow: hidden;
}

.frp-result__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 12px;
  background: var(--el-fill-color-light, #f5f7fa);
  font-size: 12px;
  color: var(--text-secondary, #8a8a9e);
}

.frp-result__body {
  margin: 0;
  padding: 12px;
  max-height: 320px;
  overflow: auto;
  font-family: Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
  white-space: pre;
  color: var(--text-primary, #17407f);
}
</style>
