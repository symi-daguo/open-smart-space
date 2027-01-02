<template>
  <div class="zz-auth" :class="{ 'zz-auth--custom-bg': hasCustomBg }" :style="containerStyle">
    <!-- ============ 生成式背景层（纯 CSS/SVG，零外部图片依赖） ============ -->
    <div class="zz-auth__stage" aria-hidden="true">
      <div class="zz-auth__grid"></div>
      <div class="zz-auth__glow zz-auth__glow--a"></div>
      <div class="zz-auth__glow zz-auth__glow--b"></div>
      <div class="zz-auth__glow zz-auth__glow--c"></div>
      <div class="zz-auth__scan"></div>
      <div class="zz-auth__stars"></div>
      <div class="zz-auth__top-line"></div>
    </div>

    <!-- ============ 顶栏 ============ -->
    <header class="zz-auth__top">
      <div class="zz-brand">
        <img :src="brandLogo" alt="" class="zz-brand__logo" />
        <div class="zz-brand__text">
          <span class="zz-brand__name">{{ appStore.getTitle }}</span>
          <span class="zz-brand__sub">SMART HOME OS</span>
        </div>
      </div>
      <div class="zz-auth__tools">
        <ThemeSwitch />
        <LocaleDropdown />
      </div>
    </header>

    <!-- ============ 主体 ============ -->
    <main class="zz-auth__body">
      <!-- 左：品牌叙事 + 中枢可视化 -->
      <section class="zz-hero">
        <div class="zz-hero__eyebrow">
          <span class="zz-hero__pulse"></span>
          {{ appStore.getTitle }} · 全链路数字化
        </div>

        <h1 class="zz-hero__title">
          智能家居<br />
          <span class="zz-hero__grad">全链路数字化平台</span>
        </h1>

        <p class="zz-hero__desc">
          客户、方案、项目、库存、财务、售后、设备——从线索到交付，一套系统贯穿始终。
        </p>

        <div class="zz-hero__tags">
          <span
            v-for="(tag, i) in capabilityTags"
            :key="tag"
            class="zz-tag"
            :style="{ animationDelay: `${i * 90}ms` }"
          >
            <span class="zz-tag__idx">0{{ i + 1 }}</span>{{ tag }}
          </span>
        </div>

        <!-- 中枢网络：中心 + 轨道 + 节点，隐喻「一套系统连通全域」 -->
        <div class="zz-hub">
          <svg viewBox="0 0 460 260" fill="none" xmlns="http://www.w3.org/2000/svg">
            <defs>
              <linearGradient id="zzStroke" x1="0" y1="0" x2="1" y2="1">
                <stop offset="0" style="stop-color: var(--zz-primary)" />
                <stop offset="1" style="stop-color: var(--zz-accent)" />
              </linearGradient>
            </defs>
            <circle cx="230" cy="130" r="112" stroke="url(#zzStroke)" stroke-opacity=".16" />
            <circle
              cx="230" cy="130" r="86" stroke="url(#zzStroke)" stroke-opacity=".22"
              stroke-dasharray="3 9" class="zz-hub__spin"
            />
            <circle cx="230" cy="130" r="52" stroke="url(#zzStroke)" stroke-opacity=".34" />
            <path d="M230 130 L118 66" stroke="url(#zzStroke)" stroke-opacity=".22" />
            <path d="M230 130 L350 74" stroke="url(#zzStroke)" stroke-opacity=".22" />
            <path d="M230 130 L366 188" stroke="url(#zzStroke)" stroke-opacity=".22" />
            <path d="M230 130 L104 194" stroke="url(#zzStroke)" stroke-opacity=".22" />
            <g class="zz-hub__node">
              <circle cx="118" cy="66" r="7" fill="var(--zz-primary)" fill-opacity=".85" />
              <circle cx="118" cy="66" r="14" stroke="url(#zzStroke)" stroke-opacity=".30" />
            </g>
            <g class="zz-hub__node">
              <circle cx="350" cy="74" r="7" fill="var(--zz-accent)" fill-opacity=".85" />
              <circle cx="350" cy="74" r="14" stroke="url(#zzStroke)" stroke-opacity=".30" />
            </g>
            <g class="zz-hub__node">
              <circle cx="366" cy="188" r="7" fill="var(--zz-purple)" fill-opacity=".85" />
              <circle cx="366" cy="188" r="14" stroke="url(#zzStroke)" stroke-opacity=".30" />
            </g>
            <g class="zz-hub__node">
              <circle cx="104" cy="194" r="7" fill="var(--zz-primary)" fill-opacity=".85" />
              <circle cx="104" cy="194" r="14" stroke="url(#zzStroke)" stroke-opacity=".30" />
            </g>
            <circle cx="230" cy="130" r="30" fill="url(#zzStroke)" fill-opacity=".10" />
            <rect x="218" y="118" width="24" height="24" rx="6"
                  stroke="url(#zzStroke)" stroke-width="1.4" transform="rotate(45 230 130)" />
            <circle cx="230" cy="130" r="5" fill="url(#zzStroke)" />
          </svg>
          <div class="zz-hub__meta">
            <span><i></i> 系统在线</span>
            <span>ALL MODULES CONNECTED</span>
          </div>
        </div>
      </section>

      <!-- 右：登录卡片 -->
      <section class="zz-auth__panel">
        <div class="zz-card">
          <div class="zz-card__cap">
            <span class="zz-card__eyebrow">SECURE ACCESS</span>
            <span class="zz-card__status"><i></i> 安全连接</span>
          </div>

          <div class="zz-card__forms">
            <LoginForm class="zz-form" />
            <MobileForm class="zz-form" />
            <QrCodeForm class="zz-form" />
            <RegisterForm class="zz-form" />
            <SSOLoginVue class="zz-form" />
            <ForgetPasswordForm class="zz-form" />
          </div>

          <div class="zz-card__foot">
            <span>{{ copyright }}</span>
            <span v-if="icpNo">{{ icpNo }}</span>
          </div>
        </div>
      </section>
    </main>

    <footer class="zz-auth__footer">
      <span>{{ welcomeSubtitle }}</span>
      <SourceLicenseLinks class="zz-auth__footer-links" />
      <span class="zz-auth__footer-mark">{{ appStore.getTitle }} · SMART HOME OS</span>
    </footer>
  </div>
</template>

<script lang="ts" setup>
import { useBrandLogo } from '@/utils/brandLogo'
import { SourceLicenseLinks } from '@/components/SourceLicenseLinks'
import { useAppStore } from '@/store/modules/app'
import { useBrandStore } from '@/store/modules/brand'
import { ThemeSwitch } from '@/layout/components/ThemeSwitch'
import { LocaleDropdown } from '@/layout/components/LocaleDropdown'
import {
  LoginForm,
  MobileForm,
  QrCodeForm,
  RegisterForm,
  SSOLoginVue,
  ForgetPasswordForm
} from './components'

defineOptions({ name: 'Login' })

const appStore = useAppStore()
const brandStore = useBrandStore()

/** 登录页 Logo：深色底用深色版图，浅色底用浅色版图（品牌白标可配） */
const brandLogo = useBrandLogo('full')

const welcomeSubtitle = computed(
  () => brandStore.config?.slogan || '从客户到交付，一套系统管完'
)
const copyright = computed(() => brandStore.config?.copyright || '© 2026 智能空间平台')
const icpNo = computed(() => brandStore.config?.icpNo || '')

/** 开源仓库与 LICENSE 链接（白标配置不隐藏该入口） */

/** 品牌自定义背景：客户在「品牌白标」上传了就铺底，同时弱化生成式网格避免打架 */
const hasCustomBg = computed(() => !!brandStore.config?.loginBg)
const containerStyle = computed(() => {
  const url = brandStore.config?.loginBg
  if (!url) return {}
  return {
    backgroundImage: `url('${url}')`,
    backgroundPosition: 'center',
    backgroundSize: 'cover',
    backgroundRepeat: 'no-repeat'
  }
})

/** 能力标签：对应已上线的核心板块（知识库为主站自有板块） */
const capabilityTags = ['客户管理', '方案报价', '项目交付', '知识库', '设备接入']
</script>

<style lang="scss" scoped>
/* 品牌色由 brand store 注入 --brand-primary-base；这里只补渐变端点与主题变量 */
.zz-auth {
  /* 主色取自品牌 logo 实测主色 var(--color-palette-2157ac)（深蓝）；辅助色同色系递进，点缀保留青绿 */
  --zz-primary: var(--brand-primary-base, var(--color-palette-2157ac));
  --zz-purple: var(--color-palette-2e6bd6);
  --zz-accent: var(--color-palette-0fa99a);

  --zz-bg-1: var(--color-palette-f5f8fe);
  --zz-bg-2: var(--color-palette-e6eefb);
  --zz-ink: var(--color-palette-12233f);
  --zz-ink-2: var(--color-palette-56688a);
  --zz-line: rgba(18, 46, 92, 0.09);
  --zz-grid: rgba(18, 46, 92, 0.045);
  --zz-card-bg: rgba(255, 255, 255, 0.76);
  --zz-card-border: rgba(255, 255, 255, 0.95);
  --zz-card-shadow: 0 26px 80px rgba(18, 42, 88, 0.15);
  --zz-glow-op: 0.17;
  --zz-input-bg: rgba(255, 255, 255, 0.7);

  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 100dvh;
  overflow: hidden;
  color: var(--zz-ink);
  background: radial-gradient(ellipse at 18% 12%, var(--zz-bg-1) 0%, var(--zz-bg-2) 100%);
  transition: background-color 0.4s ease, color 0.4s ease;
}

/* ---------- 背景层 ---------- */
.zz-auth__stage {
  position: absolute;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  overflow: hidden;
}

.zz-auth__grid {
  position: absolute;
  inset: -10%;
  background-image:
    linear-gradient(var(--zz-grid) 1px, transparent 1px),
    linear-gradient(90deg, var(--zz-grid) 1px, transparent 1px);
  background-size: 58px 58px;
  mask-image: radial-gradient(ellipse at 62% 48%, var(--color-palette-000000) 12%, transparent 76%);
  -webkit-mask-image: radial-gradient(ellipse at 62% 48%, var(--color-palette-000000) 12%, transparent 76%);
}

.zz-auth__glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(90px);
  opacity: var(--zz-glow-op);
  will-change: transform;

  &--a {
    top: -18%; left: -8%; width: 46vw; height: 46vw;
    background: var(--zz-primary);
    animation: zz-drift-a 22s ease-in-out infinite alternate;
  }
  &--b {
    bottom: -28%; left: 26%; width: 42vw; height: 42vw;
    background: var(--zz-purple);
    animation: zz-drift-b 27s ease-in-out infinite alternate;
  }
  &--c {
    top: 12%; right: -12%; width: 34vw; height: 34vw;
    background: var(--zz-accent);
    animation: zz-drift-c 19s ease-in-out infinite alternate;
  }
}

.zz-auth__scan {
  position: absolute;
  left: 0; right: 0; top: 0;
  height: 180px;
  background: linear-gradient(180deg, transparent, rgba(255, 255, 255, 0.035), transparent);
  animation: zz-scan 11s linear infinite;
}

.zz-auth__stars {
  position: absolute;
  inset: 0;
  background-image: radial-gradient(circle, var(--zz-primary) 1px, transparent 1.5px);
  background-size: 92px 92px;
  opacity: 0.13;
  animation: zz-twinkle 7s ease-in-out infinite alternate;
}

.zz-auth__top-line {
  position: absolute;
  top: 0; left: 0; right: 0;
  height: 2px;
  background: linear-gradient(90deg, transparent, var(--zz-primary) 28%, var(--zz-accent) 68%, transparent);
  opacity: 0.85;
}

/* ---------- 顶栏 ---------- */
.zz-auth__top {
  position: relative;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 26px clamp(24px, 4vw, 64px) 0;
}

.zz-brand { display: flex; align-items: center; gap: 13px; }
.zz-brand__logo {
  width: 46px; height: 46px;
  border-radius: 14px;
  object-fit: contain;
  background: rgba(255, 255, 255, 0.9);
  box-shadow: 0 8px 24px rgba(20, 24, 60, 0.14), inset 0 0 0 1px var(--zz-line);
  padding: 4px;
}
.zz-brand__text { display: flex; flex-direction: column; line-height: 1.15; }
.zz-brand__name { font-size: 19px; font-weight: 700; letter-spacing: 0.02em; }
.zz-brand__sub {
  margin-top: 4px;
  font-size: 12px; letter-spacing: 0.22em; font-weight: 600;
  color: var(--zz-ink-2); opacity: 0.75;
}
.zz-auth__tools { display: flex; align-items: center; gap: 6px; color: var(--zz-ink); }

/* ---------- 主体 ---------- */
.zz-auth__body {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: 1.06fr 0.94fr;
  align-items: center;
  gap: clamp(20px, 4vw, 72px);
  flex: 1;
  width: 100%;
  max-width: 1500px;
  margin: 0 auto;
  padding: 30px clamp(24px, 4vw, 64px) 20px;
}

.zz-hero { animation: zz-rise 0.9s cubic-bezier(0.2, 0.7, 0.2, 1) both; }

.zz-hero__eyebrow {
  display: inline-flex; align-items: center; gap: 9px;
  padding: 7px 15px;
  border: 1px solid var(--zz-line);
  border-radius: 999px;
  background: var(--zz-card-bg);
  backdrop-filter: blur(12px);
  font-size: 12px; font-weight: 600; letter-spacing: 0.06em;
  color: var(--zz-ink-2);
}
.zz-hero__pulse {
  width: 7px; height: 7px; border-radius: 50%;
  background: var(--zz-accent);
  box-shadow: 0 0 0 4px rgba(15, 169, 154, 0.2);
  animation: zz-pulse 2.4s ease-in-out infinite;
}

.zz-hero__title {
  margin: 30px 0 0;
  font-size: clamp(38px, 4.2vw, 66px);
  font-weight: 750;
  line-height: 1.16;
  letter-spacing: -0.035em;
}
.zz-hero__grad {
  background: linear-gradient(100deg, var(--zz-primary), var(--zz-purple) 52%, var(--zz-accent));
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}
.zz-hero__desc {
  margin: 22px 0 0;
  max-width: 30ch;
  font-size: 14.5px;
  line-height: 1.85;
  color: var(--zz-ink-2);
}

.zz-hero__tags { display: flex; flex-wrap: wrap; gap: 9px; margin-top: 30px; }
.zz-tag {
  display: inline-flex; align-items: center; gap: 8px;
  padding: 8px 14px;
  border: 1px solid var(--zz-line);
  border-radius: 11px;
  background: var(--zz-card-bg);
  backdrop-filter: blur(10px);
  font-size: 12px; font-weight: 500;
  animation: zz-rise 0.7s cubic-bezier(0.2, 0.7, 0.2, 1) both;
}
.zz-tag__idx {
  font-size: 12px; font-weight: 700; letter-spacing: 0.06em;
  color: var(--zz-primary); opacity: 0.85;
}

.zz-hub { position: relative; margin-top: clamp(18px, 4vh, 46px); max-width: 460px; opacity: 0.92; }
.zz-hub svg { display: block; width: 100%; height: auto; }
.zz-hub__spin { transform-origin: 230px 130px; animation: zz-spin 46s linear infinite; }
.zz-hub__node { animation: zz-pulse 3.4s ease-in-out infinite alternate; }
.zz-hub__meta {
  display: flex; align-items: center; justify-content: space-between;
  padding: 0 4px;
  font-size: 12px; letter-spacing: 0.12em; font-weight: 600;
  color: var(--zz-ink-2); opacity: 0.7;
}
.zz-hub__meta span:first-child { display: inline-flex; align-items: center; gap: 7px; }
.zz-hub__meta i { width: 6px; height: 6px; border-radius: 50%; background: var(--zz-accent); }

/* 右：登录卡片 */
.zz-auth__panel {
  display: flex; align-items: center; justify-content: center;
  animation: zz-rise 1s cubic-bezier(0.2, 0.7, 0.2, 1) 0.12s both;
}
.zz-card {
  position: relative;
  width: 100%;
  max-width: 460px;
  padding: 22px 26px 18px;
  border: 1px solid var(--zz-card-border);
  border-radius: 26px;
  background: var(--zz-card-bg);
  backdrop-filter: blur(26px) saturate(1.25);
  -webkit-backdrop-filter: blur(26px) saturate(1.25);
  box-shadow: var(--zz-card-shadow), inset 0 1px 0 rgba(255, 255, 255, 0.14);
}
.zz-card__cap {
  display: flex; align-items: center; justify-content: space-between;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--zz-line);
}
.zz-card__eyebrow {
  font-size: 12px; font-weight: 700; letter-spacing: 0.2em;
  color: var(--zz-ink-2); opacity: 0.8;
}
.zz-card__status {
  display: inline-flex; align-items: center; gap: 7px;
  font-size: 12px; font-weight: 500; color: var(--zz-ink-2);
}
.zz-card__status i {
  width: 6px; height: 6px; border-radius: 50%;
  background: var(--zz-accent);
  box-shadow: 0 0 0 3px rgba(15, 169, 154, 0.2);
}

.zz-card__forms {
  display: flex; align-items: center; justify-content: center;
  min-height: 396px;
  padding: 6px 0;
}
.zz-form { width: 100%; }

.zz-card__foot {
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding-top: 14px;
  border-top: 1px solid var(--zz-line);
  font-size: 12px;
  color: var(--zz-ink-2); opacity: 0.78;
}

.zz-auth__footer {
  position: relative;
  z-index: 1;
  display: flex; align-items: center; justify-content: space-between;
  flex-wrap: wrap; gap: 6px 14px;
  padding: 16px clamp(24px, 4vw, 64px) 24px;
  font-size: 12px;
  color: var(--zz-ink-2);
}
.zz-auth__footer-mark { font-size: 12px; font-weight: 700; letter-spacing: 0.18em; opacity: 0.8; }


/* Element Plus 控件与玻璃卡片融合（只改观感，不动逻辑） */
.zz-card :deep(.el-input__wrapper) {
  background-color: var(--zz-input-bg);
  box-shadow: 0 0 0 1px var(--zz-line) inset;
  border-radius: 11px;
}
.zz-card :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px var(--zz-primary) inset;
}
.zz-card :deep(.el-divider__text) { background-color: transparent; }
.zz-card :deep(.el-card) { background-color: transparent; }
.zz-card :deep(.el-button--primary) {
  border-radius: 11px;
  background: linear-gradient(100deg, var(--zz-primary), var(--zz-purple));
  border-color: transparent;
  box-shadow: 0 10px 26px rgba(33, 87, 172, 0.28);
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}
.zz-card :deep(.el-button--primary:hover) {
  transform: translateY(-1px);
  box-shadow: 0 14px 32px rgba(33, 87, 172, 0.38);
}
.zz-card :deep(.el-button--primary:active) { transform: translateY(0) scale(0.99); }

/* ---------- 动效（只动 transform / opacity） ---------- */
@keyframes zz-drift-a {
  from { transform: translate3d(0, 0, 0) scale(1); }
  to   { transform: translate3d(7vw, 5vh, 0) scale(1.12); }
}
@keyframes zz-drift-b {
  from { transform: translate3d(0, 0, 0) scale(1.08); }
  to   { transform: translate3d(-6vw, -6vh, 0) scale(0.94); }
}
@keyframes zz-drift-c {
  from { transform: translate3d(0, 0, 0) scale(0.95); }
  to   { transform: translate3d(-5vw, 7vh, 0) scale(1.14); }
}
@keyframes zz-scan {
  from { transform: translate3d(0, -200px, 0); }
  to   { transform: translate3d(0, 100dvh, 0); }
}
@keyframes zz-twinkle { from { opacity: 0.07; } to { opacity: 0.2; } }
@keyframes zz-pulse {
  from { opacity: 0.55; transform: scale(0.94); }
  to   { opacity: 1; transform: scale(1.06); }
}
@keyframes zz-spin { to { transform: rotate(360deg); } }
@keyframes zz-rise {
  from { opacity: 0; transform: translate3d(0, 22px, 0); }
  to   { opacity: 1; transform: translate3d(0, 0, 0); }
}

/* ---------- 响应式 ---------- */
@media (max-width: 1200px) {
  .zz-auth__body { grid-template-columns: 1fr; padding-top: 24px; }
  .zz-hero { display: none; }
  .zz-auth__panel { min-height: 56vh; }
}
@media (max-width: 1024px) {
  /* 平板 / 手机触控目标 ≥44px（DESIGN.md §4） */
  .zz-card :deep(.el-input__wrapper) { min-height: 44px; }
  .zz-card :deep(.el-button--primary) { min-height: 44px; }
}
@media (max-width: 640px) {
  .zz-auth__top { padding: 18px 18px 0; }
  .zz-brand__logo { width: 40px; height: 40px; }
  .zz-brand__name { font-size: 16px; }
  .zz-auth__body { padding: 18px 18px 10px; }
  .zz-card { padding: 18px 18px 14px; border-radius: 20px; }
  .zz-card__forms { min-height: 360px; }
  .zz-auth__footer { padding: 12px 18px 18px; }
  .zz-auth__footer span:last-child { display: none; }
}

/* 品牌自定义背景：弱化网格，避免与上传图打架 */
.zz-auth--custom-bg .zz-auth__grid { opacity: 0.3; }
.zz-auth--custom-bg .zz-auth__stars { opacity: 0.06; }

@media (prefers-reduced-motion: reduce) {
  .zz-auth__glow,
  .zz-auth__scan,
  .zz-auth__stars,
  .zz-hub__spin,
  .zz-hub__node,
  .zz-hero__pulse,
  .zz-hero,
  .zz-tag,
  .zz-auth__panel { animation: none !important; }
}
</style>

<style lang="scss">
/* 深色主题：整页统一深底，卡片也是深色玻璃，不出现大白块 */
.dark .zz-auth {
  --zz-bg-1: var(--color-palette-080b18);
  --zz-bg-2: var(--color-palette-11163a);
  --zz-ink: var(--color-palette-f3f5ff);
  --zz-ink-2: var(--color-palette-9aa4c8);
  --zz-line: rgba(255, 255, 255, 0.1);
  --zz-grid: rgba(255, 255, 255, 0.038);
  --zz-card-bg: rgba(16, 21, 45, 0.72);
  --zz-card-border: rgba(255, 255, 255, 0.11);
  --zz-card-shadow: 0 30px 90px rgba(0, 0, 0, 0.55);
  --zz-glow-op: 0.3;
  --zz-input-bg: rgba(255, 255, 255, 0.05);
}

.dark .zz-auth .zz-brand__logo { background: rgba(255, 255, 255, 0.94); }
.dark .zz-auth .zz-auth__scan {
  background: linear-gradient(180deg, transparent, rgba(140, 160, 255, 0.045), transparent);
}

/* 登录表单在深色玻璃卡片里的可读性与边框 */
.dark .zz-auth .login-form {
  .el-divider__text { background-color: transparent; }
  .el-card { background-color: transparent; }
  .el-checkbox__label { color: var(--color-palette-c9d0ea); }
}
</style>
