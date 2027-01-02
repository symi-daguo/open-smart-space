<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <PlanRequiredGuide v-if="!planId" subject="方案交付册" entry-name="交付册" />

  <div v-else class="doc-page">
    <!-- 顶栏：方案、版本、校对状态、主题、动作 -->
    <ContentWrap>
      <div class="doc-bar">
        <div class="doc-bar__left">
          <span class="doc-bar__title">{{ planName || '方案交付册' }}</span>
          <el-tag size="small" effect="plain">V{{ doc?.versionNo || 1 }}</el-tag>
          <!-- 校对状态常驻：改一个字就自动失效，不该让人点导出才知道白点了 -->
          <el-tag v-if="doc?.reviewed" type="success" size="small" effect="light">
            <Icon icon="ep:circle-check" class="mr-3px" />本版已校对
          </el-tag>
          <el-tag v-else type="warning" size="small" effect="light">
            <Icon icon="ep:warning" class="mr-3px" />尚未校对
          </el-tag>
        </div>
        <div class="doc-bar__right">
          <el-select v-model="themeKey" class="!w-140px" size="small" @change="dirty = true">
            <el-option v-for="t in themes" :key="t.key" :label="t.name" :value="t.key">
              <div class="doc-theme-opt">
                <span class="doc-theme-name">{{ t.name }}</span>
                <span class="doc-theme-desc">{{ t.desc }}</span>
              </div>
            </el-option>
          </el-select>
          <el-button size="small" :disabled="doc?.reviewed" @click="onReview">标记已校对</el-button>
          <el-button size="small" :loading="loading" @click="onRegenerate">重新生成</el-button>
          <el-button size="small" type="primary" :loading="saving" @click="onSave">保存</el-button>
          <!--
            主动作是「发给客户」而不是「导出 PDF」：
            客户拿到一条 HTML 链接就能看完整方案、能点场景看动画，
            PDF 是给要存档或打印的那一方用的备份。
          -->
          <el-button size="small" type="primary" @click="shareVisible = true">
            <Icon icon="mdi:share-variant-outline" class="mr-3px" />
            发给客户
          </el-button>
          <el-button size="small" plain @click="pageImageVisible = true">
            <Icon icon="mdi:image-multiple-outline" class="mr-3px" />
            配图
          </el-button>
          <el-button size="small" plain @click="onPrint">
            <Icon icon="mdi:file-pdf-box" class="mr-3px" />
            导出 PDF
          </el-button>
        </div>
      </div>
    </ContentWrap>

    <!--
      交付前预检：只报不拦。逐页点名还有哪些内部语句（待确认 / 暂无 / TBD），
      改不改由门店定，保存 / 导出 / 分享一个都不挡；
      没有问题时整条不渲染，绝不留一条空的绿条占位。
    -->
    <el-alert
      v-if="preflightIssues.length"
      type="warning"
      show-icon
      :closable="false"
      class="doc-preflight"
      :title="`交付前预检：还有 ${preflightIssues.length} 处内部语句（待确认 / 暂无 / TBD），建议改完再发客户`"
    >
      <el-button
        link
        type="primary"
        size="small"
        class="doc-preflight__toggle"
        @click="preflightOpen = !preflightOpen"
      >
        {{ preflightOpen ? '收起明细' : '展开逐页明细' }}
      </el-button>
      <ul v-show="preflightOpen" class="doc-preflight__list">
        <li v-for="(it, i) in preflightIssues" :key="`${it.pageIndex}-${it.field}-${i}`">
          第 {{ it.pageIndex + 1 }} 页 · {{ pageLabel(it) }} · {{ fieldLabel(it.field) }}：{{ it.text }}
        </li>
      </ul>
    </el-alert>

    <el-row :gutter="16">
      <!-- 页列表 -->
      <el-col :xs="24" :md="6">
        <ContentWrap>
          <h4 class="doc-side__title">册子目录（{{ enabledCount }} / {{ pages.length }} 页）</h4>
          <div class="doc-list">
            <div
              v-for="(page, index) in pages"
              :key="page.type"
              class="doc-item"
              :class="{ 'is-active': index === activeIndex, 'is-off': page.enabled === false }"
              @click="activeIndex = index"
            >
              <span class="doc-item__no">{{ index + 1 }}</span>
              <span class="doc-item__name">{{ page.label }}</span>
              <span v-if="page.editable === false" class="doc-item__auto">自动</span>
              <el-switch
                v-model="page.enabled"
                size="small"
                class="doc-item__switch"
                @click.stop
                @change="dirty = true"
              />
            </div>
          </div>
          <p class="doc-side__hint">
            标「自动」的页面内容由点位与设备实时生成，只能改标题；其余页面可以改正文与要点。
          </p>
        </ContentWrap>
      </el-col>

      <!-- 预览 -->
      <el-col :xs="24" :md="18">
        <ContentWrap>
          <div v-loading="loading" class="doc-view">
            <div v-if="currentPage" class="doc-view__stage">
              <DocPagePreview
                :page="currentPage"
                :theme="theme"
                :index="previewIndex"
                :total="numbering.total"
                show-narration
                :canvas="!isNarrow"
              />
            </div>
            <!--
              三种情况必须分开说，否则一律显示「正在生成册子…」会骗人：
              从方案列表点进来时带了 ?id=，没带说明是直接输 URL 或从收藏夹进 ——
              那时候根本没有方案，转圈转到天荒地老，看着像卡死。
            -->
            <el-empty
              v-else
              :description="
                !planId
                  ? '缺少方案编号，请从方案列表点「交付册」进入'
                  : loading
                    ? '正在生成册子…'
                    : '册子还没有内容，点右上角「重新生成」'
              "
            />

            <div v-if="currentPage" class="doc-view__foot">
              <el-button size="small" :disabled="activeIndex === 0" @click="activeIndex--">
                <Icon icon="ep:arrow-left" /> 上一页
              </el-button>
              <span class="doc-view__pos">{{ activeIndex + 1 }} / {{ pages.length }}</span>
              <el-button
                size="small"
                :disabled="activeIndex >= pages.length - 1"
                @click="activeIndex++"
              >
                下一页 <Icon icon="ep:arrow-right" />
              </el-button>
              <el-button size="small" type="primary" plain class="ml-10px" @click="openEditor">
                <Icon icon="ep:edit-pen" class="mr-3px" />
                {{ currentPage.editable === false ? '改标题' : '编辑文案' }}
              </el-button>
            </div>
          </div>
        </ContentWrap>
      </el-col>
    </el-row>

    <DocPageEditor v-model="editorVisible" :page="currentPage" @confirm="onPageEdited" />

    <!-- 分享复用方案演示那边的对话框：生成 / 复制 / 撤销 / 有效期都在里面 -->
    <ShareDialog v-model="shareVisible" :plan-id="planId" />
  </div>
  <DocPageImageDialog
    v-model="pageImageVisible"
    @changed="onPageImageChanged"
  />
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useMessage } from '@/hooks/web/useMessage'
import {
  getPlanDoc,
  regeneratePlanDoc,
  reviewPlanDoc,
  savePlanDoc,
  getPlanDocThemes,
  type DocPageVO,
  type DocThemeVO,
  type PlanDocVO
} from '@/api/saas/plan/doc'
import DocPagePreview from './DocPagePreview.vue'
import DocPageEditor from './DocPageEditor.vue'
import DocPageImageDialog from './DocPageImageDialog.vue'
import ShareDialog from '../viewer/ShareDialog.vue'
import PlanRequiredGuide from '../PlanRequiredGuide.vue'
import { scanDocPages, type PreflightIssue } from './preflight'
import { pageNumbering } from './pageNumbering'

defineOptions({ name: 'SaasPlanDoc' })

const route = useRoute()
const message = useMessage()

const planId = computed(() => String(route.query.id || ''))
const planName = ref('')
const loading = ref(false)
const saving = ref(false)
const pageImageVisible = ref(false)
const dirty = ref(false)
const doc = ref<PlanDocVO | null>(null)
const themes = ref<DocThemeVO[]>([])
const themeKey = ref('A')
const activeIndex = ref(0)
const editorVisible = ref(false)
const shareVisible = ref(false)

const pages = computed<DocPageVO[]>(() => doc.value?.pages || [])
const currentPage = computed<DocPageVO | null>(() => pages.value[activeIndex.value] || null)

/**
 * 预览页脚与被印出来的 PDF 用同一套页码：封面不编号、只算启用页。
 * 封面拿不到序号（undefined），页脚按 DocPagePreview 的规则退回页名。
 */
const numbering = computed(() => pageNumbering(pages.value))
const previewIndex = computed(() =>
  currentPage.value ? numbering.value.index[currentPage.value.type] : undefined
)

/**
 * 交付前预检：随 pages 变化实时重算（编辑 / 保存 / 重新生成后自动刷新）。
 * 只读、不挡任何动作 —— 门店看到的是「还有几处、在哪一页、哪个字段」，
 * 改不改、发不发由他自己决定。
 */
const preflightIssues = computed<PreflightIssue[]>(() => scanDocPages(pages.value))
const preflightOpen = ref(false)

const PREFLIGHT_FIELD_LABEL: Record<string, string> = {
  heading: '标题',
  subtitle: '副标题',
  body: '正文',
  quote: '引言',
  bullets: '要点'
}
const fieldLabel = (f: string) => PREFLIGHT_FIELD_LABEL[f] || f
const pageLabel = (it: PreflightIssue) => pages.value[it.pageIndex]?.label || it.pageType
/**
 * 当前预览用的主题
 *
 * 必须**先按 themeKey 从主题列表取**，取不到才退回服务端下发的 themeDetail。
 * 反过来写（以 themeDetail 优先）会导致：下拉切了主题，预览纹丝不动 ——
 * 因为 themeDetail 是上次加载时的快照，只有保存后才更新。
 */
const theme = computed<DocThemeVO>(
  () =>
    themes.value.find((t) => t.key === themeKey.value) ||
    doc.value?.themeDetail || {
      key: 'A',
      name: '素白',
      desc: '',
      bg: PALETTE['ffffff'],
      surface: PALETTE['f7f8fa'],
      text: PALETTE['1f2328'],
      sub: PALETTE['6b7280'],
      accent: PALETTE['2f6f4e'],
      dark: false
    }
)
const enabledCount = computed(() => pages.value.filter((p) => p.enabled !== false).length)

const load = async () => {
  if (!planId.value) {
    message.warning('缺少方案编号，请从方案列表进入')
    return
  }
  loading.value = true
  try {
    const data = await getPlanDoc(planId.value)
    doc.value = data
    themeKey.value = data?.theme || 'A'
    // 切换方案时回到第一页，否则会停在上一个方案的页码上
    activeIndex.value = 0
    dirty.value = false
  } catch (e: any) {
    message.error(e?.message || '加载交付册失败')
  } finally {
    loading.value = false
  }
}

const loadThemes = async () => {
  try {
    themes.value = (await getPlanDocThemes()) || []
  } catch {
    themes.value = []
  }
}

const onPageEdited = (page: DocPageVO) => {
  const index = pages.value.findIndex((p) => p.type === page.type)
  if (index >= 0) {
    pages.value[index] = page
    dirty.value = true
  }
}

const openEditor = () => {
  if (currentPage.value) {
    editorVisible.value = true
  }
}

/**
 * 配图改了：重新拉一次册子
 *
 * 不重拉的话右侧预览还是旧图 —— 门店换了图却看不到变化，
 * 会以为没生效，然后反复上传。
 */
const onPageImageChanged = async () => {
  await load()
}

const onSave = async () => {
  if (!doc.value) {
    return
  }
  saving.value = true
  try {
    await savePlanDoc({ planId: planId.value, theme: themeKey.value, pages: pages.value })
    message.success('已保存')
    dirty.value = false
    // 重新拉一次：版本号与校对状态由服务端算，前端不猜
    await load()
  } catch (e: any) {
    message.error(e?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

const onRegenerate = async () => {
  await message.confirm('重新生成会覆盖手改的文案，并把校对状态清零。确定继续吗？')
  loading.value = true
  try {
    const data = await regeneratePlanDoc(planId.value)
    doc.value = data
    themeKey.value = data?.theme || 'A'
    message.success('已重新生成初稿')
  } catch (e: any) {
    message.error(e?.message || '重新生成失败')
  } finally {
    loading.value = false
  }
}

const onReview = async () => {
  try {
    await reviewPlanDoc(planId.value)
    message.success('已标记本版校对完成')
    await load()
  } catch (e: any) {
    message.error(e?.message || '标记失败')
  }
}

/**
 * 导出 PDF
 *
 * 开独立路由去打印，不在本页 window.print()：本页在管理端 Layout 里，
 * 打印会连顶栏、页签一起印，而且外壳 height:100% + overflow:hidden
 * 会把第二页以后整段裁掉且不报错 —— 这两件事在客户版 PDF 上踩过。
 */
const onPrint = async () => {
  // 先把未保存的改动落库，否则纸上还是上一次保存的版本
  if (dirty.value) {
    await onSave()
  }
  window.open(`/plan/doc-print?id=${planId.value}`, '_blank')
}

/**
 * 预览舞台在桌面端按 1280×720 设计画布缩放（v1.0.9）：
 * 舞台宽度（约 994px）比设计稿窄，流式排版会把「方案概览」最后一行卡片顶到页脚上。
 * 窄屏（≤860px）继续走 DocPagePreview 自带的流式版式。
 */
const isNarrow = ref(false)
let narrowMq: MediaQueryList | null = null
const onNarrowChange = (e: MediaQueryListEvent) => {
  isNarrow.value = e.matches
}
onMounted(async () => {
  if (typeof window !== 'undefined' && window.matchMedia) {
    narrowMq = window.matchMedia('(max-width: 860px)')
    isNarrow.value = narrowMq.matches
    narrowMq.addEventListener('change', onNarrowChange)
  }
  await loadThemes()
  await load()
})
onBeforeUnmount(() => {
  narrowMq?.removeEventListener('change', onNarrowChange)
  narrowMq = null
})
</script>

<style scoped>
.doc-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  justify-content: space-between;
}

.doc-bar__left {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
}

.doc-bar__title {
  overflow: hidden;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.doc-bar__right {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.doc-theme-opt {
  display: flex;
  gap: 8px;
  align-items: baseline;
  min-width: 0;
}

.doc-theme-name {
  flex: none;
  font-weight: 500;
}

.doc-theme-desc {
  overflow: hidden;
  font-size: 11px;
  color: var(--text-placeholder);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.doc-side__title {
  margin: 0 0 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.doc-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.doc-item {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 7px 8px;
  cursor: pointer;
  border-radius: 6px;

  &:hover {
    background: var(--surface-hover);
  }

  &.is-active {
    background: var(--state-info-bg);
  }

  /* 停用的页压淡但仍可点：要看内容再决定要不要开 */
  &.is-off {
    opacity: 0.5;
  }
}

.doc-item__no {
  flex: none;
  width: 16px;
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  color: var(--text-placeholder);
}

.doc-item__name {
  flex: 1;
  font-size: 13px;
  color: var(--text-primary);
}

.doc-item__auto {
  flex: none;
  padding: 0 4px;
  font-size: 10px;
  line-height: 15px;
  color: var(--accent-text);
  background: var(--state-info-bg);
  border-radius: 3px;
}

.doc-item__switch {
  flex: none;
}

.doc-side__hint {
  margin: 10px 0 0;
  font-size: 11.5px;
  line-height: 1.7;
  color: var(--text-secondary);
}

.doc-view {
  display: flex;
  flex-direction: column;
  /* 撑到视口高：内容短时卡片塌成一坨，下面留出 400px 灰底，看着像页面没加载完 */
  min-height: calc(100vh - 250px);
}

/*
 * 预览舞台：16:9（幻灯片比例），宽度吃满可用区
 *
 * 之前是 297/210（A4 横向，1.414）—— 页面按 16:9 排版，装进 1.414 的框里
 * 左右各空一条，看着就是「内容没铺满」。比例对齐之后这圈白边自然消失。
 */
.doc-view__stage {
  width: 100%;
  aspect-ratio: 16 / 9;
  overflow: hidden;
  background: var(--color-palette-ffffff);
  border: 1px solid var(--border-light);
  border-radius: 10px;
  box-shadow: 0 6px 22px rgb(28 27 46 / 8%);
}

/* 页码行贴底：预览下方空出来的高度全归它，不再在中间留白 */
.doc-view__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: center;
  margin-top: auto;
  padding-top: 12px;
}

.doc-view__pos {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--text-secondary);
}

/* ============ 交付前预检提示条 ============ */
.doc-preflight {
  margin-bottom: 16px;
}

.doc-preflight__toggle {
  padding: 0;
  vertical-align: baseline;
}

.doc-preflight__list {
  max-height: 200px;
  margin: 8px 0 0;
  padding-left: 18px;
  overflow-y: auto;
  font-size: 12px;
  line-height: 1.9;
}
</style>
