<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<script lang="ts" setup>
import { PALETTE } from '@/styles/palette'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { InfoFilled } from '@element-plus/icons-vue'
import { useTitle } from '@/hooks/web/useTitle'
import { formatDate } from '@/utils/formatTime'
import { useBrandStore } from '@/store/modules/brand'
import BrandImageField from './components/BrandImageField.vue'
import {
  getBrandConfig,
  updateBrandConfig,
  resetBrandConfig,
  BRAND_THEMES,
  type BrandConfigVO
} from '@/api/saas/brand'

defineOptions({ name: 'SaasBrand' })

useTitle('品牌设置')

const brandStore = useBrandStore()

const loading = ref(false)
const saving = ref(false)

/** 表单。品牌名是唯一必填，其余都可空（后端会补默认值）。 */
const form = reactive<BrandConfigVO>({
  brandName: '',
  brandShort: '',
  slogan: '',
  companyName: '',
  logoLight: '',
  logoDark: '',
  logoMark: '',
  favicon: '',
  loginBg: '',
  colorConfig: '',
  themeCode: 'default',
  copyright: '',
  icpNo: '',
  contactPhone: '',
  status: 0
})

/** 从 colorConfig JSON 里解出三色，供取色器编辑 */
const colors = reactive({
  primary: PALETTE['2157ac'],
  primaryEnd: PALETTE['2e6bd6'],
  accent: PALETTE['0fa99a']
})

const syncColorsFromConfig = () => {
  const preset = BRAND_THEMES.find((t) => t.code === form.themeCode) || BRAND_THEMES[0]
  let parsed: any = {}
  try {
    parsed = form.colorConfig ? JSON.parse(form.colorConfig) : {}
  } catch {
    parsed = {}
  }
  colors.primary = parsed.primary || preset.primary
  colors.primaryEnd = parsed.primaryEnd || preset.primaryEnd
  colors.accent = parsed.accent || preset.accent
}

/** 选预设主题时，三色跟着预设走 */
const onThemeChange = (code: string) => {
  const preset = BRAND_THEMES.find((t) => t.code === code)
  if (preset) {
    colors.primary = preset.primary
    colors.primaryEnd = preset.primaryEnd
    colors.accent = preset.accent
  }
}

const load = async () => {
  loading.value = true
  try {
    const data = (await getBrandConfig()) as unknown as BrandConfigVO
    Object.assign(form, data)
    syncColorsFromConfig()
  } finally {
    loading.value = false
  }
}

const buildPayload = (): BrandConfigVO => ({
  ...form,
  colorConfig: JSON.stringify({
    primary: colors.primary,
    primaryEnd: colors.primaryEnd,
    accent: colors.accent
  })
})

const handleSave = async () => {
  if (!form.brandName || !form.brandName.trim()) {
    ElMessage.warning('品牌名称不能为空')
    return
  }
  if (form.brandName.length > 16) {
    ElMessage.warning('品牌名称不能超过 16 字，否则侧栏会破版')
    return
  }
  saving.value = true
  try {
    await updateBrandConfig(buildPayload())
    // 保存后立刻生效：不刷新页面也能看到标题、配色变化
    const data = (await getBrandConfig()) as unknown as BrandConfigVO
    Object.assign(form, data)
    brandStore.applyConfig(data)
    ElMessage.success('已保存，标题、配色与所有 Logo 已立即生效')
  } finally {
    saving.value = false
  }
}

const handleReset = async () => {
  await ElMessageBox.confirm(
    '将把品牌名称、标语、配色与版权文案恢复为出厂默认值，已上传的 Logo 与背景图会保留。确定继续？',
    '恢复默认品牌',
    { type: 'warning', confirmButtonText: '确定恢复', cancelButtonText: '再想想' }
  )
  await resetBrandConfig()
  await load()
  const data = (await getBrandConfig()) as unknown as BrandConfigVO
  brandStore.applyConfig(data)
  ElMessage.success('已恢复默认品牌')
}

/** 后端返回的时间可能是时间戳（Long）也可能是字符串，统一格式化 */
const fmtTime = (v?: string | number) => {
  if (!v) return '—'
  const val = typeof v === 'number' ? v : Number(v)
  if (!Number.isNaN(val) && String(val).length >= 12) {
    return formatDate(new Date(val), 'YYYY-MM-DD HH:mm')
  }
  return formatDate(v as string, 'YYYY-MM-DD HH:mm')
}

/** 预览区：把当前表单值实时渲染出来，不用先保存 */
const previewTitle = computed(() => form.brandName || '未命名品牌')
const previewSlogan = computed(() => form.slogan || '这里显示品牌标语')
const previewStyle = computed(() => ({
  '--pv-primary': colors.primary,
  '--pv-primary-end': colors.primaryEnd,
  '--pv-accent': colors.accent,
  '--pv-gradient': `linear-gradient(135deg, ${colors.primary} 0%, ${colors.primaryEnd} 100%)`
}))

onMounted(load)
</script>

<template>
  <div class="brand-page" v-loading="loading">
    <!-- 顶部说明条：讲清「改这里会发生什么」 -->
    <div class="page-tip">
      <el-icon><InfoFilled /></el-icon>
      <span>
        这里的每一项都会写入数据库并按租户隔离。<strong>保存后立即生效</strong>，换一家公司使用只需改这一页，代码不用动。
      </span>
    </div>

    <el-row :gutter="16">
      <!-- 左：表单 -->
      <el-col :xs="24" :lg="15">
        <el-card shadow="never" class="panel">
          <template #header>
            <div class="panel-head">
              <span class="panel-title">品牌资料</span>
              <span class="panel-sub">只有品牌名称必填，其余都有默认值</span>
            </div>
          </template>

          <el-form :model="form" label-width="104px" label-position="right">
            <el-form-item label="品牌名称" required>
              <el-input
                v-model="form.brandName"
                maxlength="16"
                show-word-limit
                placeholder="显示在浏览器标签与侧栏顶部"
              />
            </el-form-item>

            <el-form-item label="品牌简称">
              <el-input v-model="form.brandShort" maxlength="8" show-word-limit placeholder="侧栏折叠时用" />
            </el-form-item>

            <el-form-item label="品牌标语">
              <el-input v-model="form.slogan" maxlength="64" show-word-limit placeholder="登录页与关于页展示" />
            </el-form-item>

            <el-form-item label="公司主体">
              <el-input v-model="form.companyName" maxlength="128" placeholder="版权行使用，如 XX 科技有限公司" />
            </el-form-item>

            <el-divider content-position="left">配色</el-divider>

            <el-form-item label="预设主题">
              <div class="theme-list">
                <div
                  v-for="t in BRAND_THEMES"
                  :key="t.code"
                  class="theme-chip"
                  :class="{ active: form.themeCode === t.code }"
                  @click="form.themeCode = t.code; onThemeChange(t.code)"
                >
                  <span
                    class="dot"
                    :style="{ background: `linear-gradient(135deg, ${t.primary}, ${t.primaryEnd})` }"
                  />
                  <span class="name">{{ t.name }}</span>
                </div>
              </div>
            </el-form-item>

            <el-form-item label="主色">
              <div class="color-row">
                <el-color-picker v-model="colors.primary" />
                <el-input v-model="colors.primary" class="color-input" maxlength="9" />
                <span class="color-hint">主按钮、链接、激活态</span>
              </div>
            </el-form-item>

            <el-form-item label="渐变终点">
              <div class="color-row">
                <el-color-picker v-model="colors.primaryEnd" />
                <el-input v-model="colors.primaryEnd" class="color-input" maxlength="9" />
                <span class="color-hint">仅主按钮与 AI 元素用渐变</span>
              </div>
            </el-form-item>

            <el-form-item label="强调色">
              <div class="color-row">
                <el-color-picker v-model="colors.accent" />
                <el-input v-model="colors.accent" class="color-input" maxlength="9" />
                <span class="color-hint">在线状态、设备已连接、已完工</span>
              </div>
            </el-form-item>

            <el-divider content-position="left">图形素材</el-divider>

            <el-form-item label="浅色底 Logo">
              <BrandImageField
                v-model="form.logoLight"
                recommend="240x240"
                hint="显示在侧栏顶部，实际渲染 40×40。浅色背景（白/浅灰）上使用，图形本身要深色。"
              />
            </el-form-item>

            <el-form-item label="深色底 Logo">
              <BrandImageField
                v-model="form.logoDark"
                recommend="240x240"
                hint="深色主题下自动切到这张。深色背景上使用，图形本身要浅色。不传则深色主题继续用浅色底 Logo。"
              />
            </el-form-item>

            <el-form-item label="方形标记">
              <BrandImageField
                v-model="form.logoMark"
                recommend="128x128"
                hint="侧栏折叠成图标条时使用，会被裁成圆角方形。也作为标签图标的兜底。"
              />
            </el-form-item>

            <el-form-item label="标签图标">
              <BrandImageField
                v-model="form.favicon"
                recommend="64x64"
                hint="浏览器标签页图标，浏览器会自动缩放到 16/32 显示，给 64 足够清晰。"
              />
            </el-form-item>

            <el-form-item label="登录背景">
              <BrandImageField
                v-model="form.loginBg"
                recommend="1920x1080"
                hint="登录页整屏背景，会被按屏宽裁切，主体内容请放中间安全区。"
                box-width="120px"
                box-height="68px"
              />
            </el-form-item>

            <el-divider content-position="left">文案</el-divider>

            <el-form-item label="版权文案">
              <el-input v-model="form.copyright" maxlength="128" placeholder="如 © 2026 XX 科技有限公司" />
            </el-form-item>

            <el-form-item label="备案号">
              <el-input v-model="form.icpNo" maxlength="64" placeholder="如 豫ICP备00000000号" />
            </el-form-item>

            <el-form-item label="客服电话">
              <el-input v-model="form.contactPhone" maxlength="32" placeholder="展示在页脚与帮助中心" />
            </el-form-item>

            <el-form-item>
              <el-button type="primary" :loading="saving" @click="handleSave">保存并生效</el-button>
              <el-button @click="load">重新读取</el-button>
              <el-button plain @click="handleReset">恢复默认</el-button>
            </el-form-item>
          </el-form>
        </el-card>
      </el-col>

      <!-- 右：实时预览 -->
      <el-col :xs="24" :lg="9">
        <el-card shadow="never" class="panel preview-panel">
          <template #header>
            <div class="panel-head">
              <span class="panel-title">实时预览</span>
              <span class="panel-sub">改左边，这里立刻变</span>
            </div>
          </template>

          <div class="preview" :style="previewStyle">
            <!-- 浏览器标签预览 -->
            <div class="browser">
              <div class="browser-bar">
                <span class="traffic red" />
                <span class="traffic yellow" />
                <span class="traffic green" />
                <div class="tab">
                  <span class="tab-favicon" :style="{ background: colors.accent }" />
                  <span class="tab-text">{{ previewTitle }}</span>
                </div>
              </div>
              <div class="browser-body">
                <!-- 侧栏 Logo 预览 -->
                <div class="mock-sider">
                  <div class="mock-logo">
                    <span class="mock-logo-mark" />
                    <span class="mock-logo-text">{{ previewTitle }}</span>
                  </div>
                  <div class="mock-menu">
                    <div class="mock-item active">客户管理</div>
                    <div class="mock-item">产品库</div>
                    <div class="mock-item">方案报价</div>
                  </div>
                </div>
                <!-- 内容区预览 -->
                <div class="mock-content">
                  <div class="mock-title">{{ previewTitle }}</div>
                  <div class="mock-slogan">{{ previewSlogan }}</div>
                  <div class="mock-actions">
                    <span class="mock-btn primary">主按钮</span>
                    <span class="mock-btn plain">次按钮</span>
                  </div>
                  <div class="mock-card">
                    <div class="mock-row">
                      <span class="mock-label">设备在线</span>
                      <span class="mock-tag">128 台</span>
                    </div>
                    <div class="mock-row">
                      <span class="mock-label">本页合计</span>
                      <span class="mock-num">1844.25</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            <div class="preview-note">
              预览用的是当前表单值，未保存也生效。<br />
              保存后真实界面会跟着变，包括浏览器标签标题。
            </div>

            <!-- 当前生效值（来自数据库） -->
            <div class="effective">
              <div class="effective-title">当前已保存</div>
              <div class="effective-row">
                <span>品牌名称</span><b>{{ brandStore.config?.brandName || '—' }}</b>
              </div>
              <div class="effective-row">
                <span>主题</span>
                <b>{{ BRAND_THEMES.find((t) => t.code === brandStore.config?.themeCode)?.name || '—' }}</b>
              </div>
              <div class="effective-row">
                <span>更新时间</span><b>{{ fmtTime(brandStore.config?.updateTime) }}</b>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style lang="scss" scoped>
.brand-page {
  padding: 16px;
}

.page-tip {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
  padding: 12px 16px;
  background: var(--state-info-bg);
  border: 1px solid var(--state-info-border);
  border-radius: 8px;
  font-size: 13px;
  color: var(--text-regular);

  .el-icon {
    color: var(--accent-text);
    font-size: 16px;
    flex-shrink: 0;
  }

  strong {
    color: var(--text-primary, var(--color-palette-17407f));
  }
}

.panel {
  border-radius: 8px;
  border: 1px solid var(--color-palette-ececf3);
  margin-bottom: 16px;
}

.panel-head {
  display: flex;
  align-items: baseline;
  gap: 12px;

  .panel-title {
    font-size: 15px;
    font-weight: 600;
    color: var(--text-primary, var(--color-palette-17407f));
  }

  .panel-sub {
    font-size: 12px;
    color: var(--text-secondary);
  }
}

.theme-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.theme-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px 8px 8px;
  border: 1px solid var(--border-base);
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.15s;
  background: var(--surface-card);

  .dot {
    width: 12px;
    height: 12px;
    border-radius: 50%;
  }

  .name {
    font-size: 13px;
    color: var(--text-regular, var(--color-palette-4a4a5c));
  }

  &:hover {
    border-color: var(--color-palette-c7c3f5);
  }

  &.active {
    border-color: var(--accent-text);
    background: var(--state-info-bg);

    .name {
      color: var(--accent-text);
      font-weight: 500;
    }
  }
}

.color-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;

  .color-input {
    width: 120px;
  }

  .color-hint {
    font-size: 12px;
    color: var(--color-palette-a0a0b2);
  }
}

/* ---------------- 预览区 ---------------- */
.preview {
  --pv-primary: var(--color-palette-2157ac);
  --pv-primary-end: var(--color-palette-2e6bd6);
  --pv-accent: var(--color-palette-0fa99a);
  --pv-gradient: linear-gradient(135deg, var(--color-palette-2157ac), var(--color-palette-2e6bd6));
}

.browser {
  /* 品牌预览窗口：刻意固定浅色。
     客户在这里看的是「品牌配色套到浅色门店后台是什么样」——
     跟着深色主题变会让预览失去意义。所以这三处（.browser / .mock-*）
     不接 --el-* 变量，是唯一允许写死浅色的地方。 */
  border: 1px solid var(--color-palette-e6e6ef);
  border-radius: 8px;
  overflow: hidden;
  background: var(--color-palette-f5f6fa);
}

.browser-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 32px;
  padding: 0 12px;
  background: var(--color-palette-eceef3);
  border-bottom: 1px solid var(--color-palette-e0e2ea);

  .traffic {
    width: 8px;
    height: 8px;
    border-radius: 50%;
  }
  .red {
    background: var(--color-palette-ff5f57);
  }
  .yellow {
    background: var(--color-palette-febc2e);
  }
  .green {
    background: var(--color-palette-28c840);
  }

  .tab {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-left: 8px;
    padding: 4px 12px;
    background: var(--color-palette-ffffff);
    border-radius: 4px 5px 0 0;
    max-width: 180px;
  }

  .tab-favicon {
    width: 9px;
    height: 9px;
    border-radius: 4px;
    flex-shrink: 0;
  }

  .tab-text {
    font-size: 11px;
    color: var(--color-palette-17407f);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.browser-body {
  display: flex;
  min-height: 250px;
}

.mock-sider {
  width: 116px;
  background: var(--color-palette-ffffff);
  border-right: 1px solid var(--color-palette-ececf3);
  flex-shrink: 0;
}

.mock-logo {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 36px;
  padding: 0 8px;
  background: var(--color-palette-17407f);

  .mock-logo-mark {
    width: 12px;
    height: 12px;
    border-radius: 4px;
    background: var(--pv-gradient);
    flex-shrink: 0;
  }

  .mock-logo-text {
    font-size: 10px;
    color: var(--color-palette-ffffff);
    font-weight: 600;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.mock-menu {
  padding: 8px;
}

.mock-item {
  padding: 8px 8px;
  font-size: 10px;
  color: var(--color-palette-4a4a5c);
  border-radius: 4px;
  margin-bottom: 4px;

  &.active {
    background: var(--color-palette-e8f0fe);
    color: var(--pv-primary);
    font-weight: 500;
  }
}

.mock-content {
  flex: 1;
  padding: 12px;
  min-width: 0;
}

.mock-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--color-palette-17407f);
}

.mock-slogan {
  margin-top: 4px;
  font-size: 10px;
  color: var(--text-secondary);
}

.mock-actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}

.mock-btn {
  padding: 4px 12px;
  font-size: 10px;
  border-radius: 4px;

  &.primary {
    background: var(--pv-gradient);
    color: var(--color-palette-ffffff);
  }

  &.plain {
    background: var(--color-palette-ffffff);
    border: 1px solid var(--color-palette-e0e2ea);
    color: var(--color-palette-4a4a5c);
  }
}

.mock-card {
  margin-top: 12px;
  padding: 8px 12px;
  background: var(--color-palette-ffffff);
  border: 1px solid var(--color-palette-ececf3);
  border-radius: 8px;
}

.mock-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 10px;
  padding: 4px 0;
}

.mock-label {
  color: var(--text-secondary);
}

.mock-tag {
  color: var(--pv-accent);
  font-weight: 600;
}

.mock-num {
  color: var(--pv-primary);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.preview-note {
  margin-top: 12px;
  font-size: 11px;
  line-height: 1.7;
  color: var(--text-secondary);
}

.effective {
  margin-top: 12px;
  padding: 12px 12px;
  /* 这里是「当前生效值」的信息展示，不是预览，必须跟随主题；
     深色下原来是浅色块，看着像另一个卡片 */
  background: var(--el-fill-color-lighter, var(--color-palette-fafafd));
  border: 1px dashed var(--el-border-color-lighter, var(--color-palette-e0e2ea));
  border-radius: 8px;
}

.effective-title {
  font-size: 11px;
  color: var(--text-secondary);
  margin-bottom: 8px;
}

.effective-row {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  padding: 4px 0;

  span {
    color: var(--text-secondary);
  }

  b {
    color: var(--text-primary);
    font-weight: 500;
    max-width: 60%;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
</style>
