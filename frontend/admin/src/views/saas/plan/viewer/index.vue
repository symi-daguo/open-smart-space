<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <PlanRequiredGuide v-if="!planId && !shareToken" subject="方案演示" entry-name="演示" />

  <!--
    ?skin=st 开启 SmartThings 视觉皮肤（仅换外围 chrome，不动舞台与业务逻辑）。
    data-daypart 按本地时间给 css 提供时段壁纸钩子，默认外观完全不受影响。
  -->
  <div
    v-else
    class="pv-page"
    :class="{ 'skin-st': stSkin, 'is-twin': viewMode === 'twin', 'is-embed-twin': embedTwin }"
    :data-daypart="daypart"
    v-loading="loading"
  >
    <!--
      左侧信息栏：日期 / 设备计数 / 温湿度。
      数据全部来自真实设备状态，没有的就显示「未接入」。

      默认收起，只留一个 44px 的浮起按钮 —— 它不再参与 flex 占宽，
      画布因此拿回 190–232px。展开时浮在画布上（带阴影），点画布空白处收起。
    -->
    <aside v-if="!embedTwin" class="pv-side" :class="{ 'is-open': sideOpen }">
      <button
        class="pv-toggle"
        type="button"
        :aria-label="sideOpen ? '收起信息栏' : '展开信息栏'"
        :aria-expanded="sideOpen"
        @click="sideOpen = !sideOpen"
      >
        <Icon :icon="sideOpen ? 'mdi:chevron-left' : 'mdi:menu'" :size="18" />
      </button>

      <!--
        返回：这个页面改成静态路由后不套 Layout（投屏要全屏），
        没有侧边栏就没有回方案列表的入口，得自己给一个。
        投屏（?token=）时不显示 —— 电视上没有"返回"这回事。
      -->
      <button v-if="!shareToken" class="pv-back" type="button" aria-label="返回方案" @click="goBackFromViewer">
        <Icon icon="mdi:arrow-left" :size="18" />
      </button>

      <div class="pv-date">
        <div class="d-main">{{ todayLabel }}</div>
        <div class="d-sub">{{ planName || '未命名方案' }}</div>
      </div>

      <div class="pv-stat">
        <Icon icon="mdi:lightbulb-on" :size="17" />
        <span class="s-label">灯光</span>
        <span class="s-num">{{ lightOn }}</span>
        <span class="s-total">/ {{ lightTotal }}</span>
      </div>
      <div class="pv-stat">
        <Icon icon="mdi:air-conditioner" :size="17" />
        <span class="s-label">空调</span>
        <span class="s-num">{{ climateOn }}</span>
        <span class="s-total">/ {{ climateTotal }}</span>
      </div>
      <div class="pv-stat">
        <Icon icon="mdi:curtains" :size="17" />
        <span class="s-label">窗帘</span>
        <span class="s-num">{{ coverOpen }}</span>
        <span class="s-total">/ {{ coverTotal }}</span>
      </div>

      <div v-if="tempSensor" class="pv-metric">
        <div class="m-head">
          <span>温度</span>
          <span class="m-val">{{ tempSensor.numericValue }}{{ tempSensor.unit || '℃' }}</span>
        </div>
        <div class="m-bar"><i :style="{ width: tempPct + '%' }"></i></div>
      </div>
      <div v-if="humiditySensor" class="pv-metric">
        <div class="m-head">
          <span>湿度</span>
          <span class="m-val">{{ humiditySensor.numericValue }}{{ humiditySensor.unit || '%' }}</span>
        </div>
        <div class="m-bar"><i :style="{ width: humidityPct + '%' }"></i></div>
      </div>
      <div v-if="!tempSensor && !humiditySensor" class="pv-hint">
        这个方案还没绑温湿度传感器，接上后这里会显示实时曲线
      </div>

      <!-- 点位清单铺满剩下的高度：空白留着没有信息量，清单能直接点 -->
      <ViewerSideList
        :items="activeItems"
        :rooms="activeRooms"
        :active-id="activeItem?.id"
        @pick="onPick"
      />

      <!--
        报价：客户随时会问「这套多少钱」，让他自己一眼看到，比销售每次翻报价单专业。
        放侧边栏底部而不是舞台中央 —— 看效果时不想被数字干扰，谈价时再往下看。
        数据源是 plan_main（和册子报价页同源），不在前端重算。
      -->
      <div v-if="quote" class="pv-quote">
        <div class="pq-row">
          <span class="pq-label">设备 {{ quote.count }} 台</span>
          <span class="pq-amount">¥{{ formatAmount(quote.final) }}</span>
        </div>
        <div v-if="quote.discount < 1" class="pq-sub">
          原价 ¥{{ formatAmount(quote.total) }} · 折扣 {{ (quote.discount * 10).toFixed(1) }} 折
        </div>
        <el-button link size="small" class="pq-more" @click="openDoc">
          查看完整方案与报价
          <Icon icon="ep:arrow-right" class="ml-2px" />
        </el-button>
      </div>

      <!-- 免登录演示页：这两个入口都要登录态（分享要 planId 管理接口，编辑要设计器权限） -->
      <div v-if="!shareToken" class="pv-foot">
        <!-- 分享是演示视图的主要去向：给客户看的下一步就是发链接 -->
        <el-button type="primary" size="small" class="pv-share" @click="shareVisible = true">
          <Icon icon="mdi:share-variant-outline" class="mr-4px" />分享给客户
        </el-button>
        <el-button link size="small" @click="goDesigner">
          <Icon icon="ep:edit" class="mr-3px" />去设计器编辑
        </el-button>
      </div>
    </aside>

    <!-- 舞台：点击捕获只用来记点位坐标（给锚定小卡定位），不影响舞台自己的点击 -->
    <main class="pv-main" :style="{ background: viewMode === 'twin' ? $palette['e7edf4'] : stageBg }" @click.capture="rememberAnchor" @click="onStageClick">
      <!--
        场景条浮在舞台顶部（和底部视角切换对称）
        舞台组件是绝对定位铺满的，放进普通流会把布局顶乱。
      -->
      <!--
        信息栏展开时给场景条让出左侧安全区：pv-side z-index 9 盖在场景条 z-index 6 上，
        实测「回家」chip 被压住 2550px²，客户点不到。这里只在展开态加左内边距。
      -->
      <div v-if="viewMode !== 'twin' && !embedTwin" class="pv-scenes" :class="{ 'is-side-open': sideOpen }">
        <ViewerSceneBar
          :scenes="scenes"
          :active-code="scenePlay.activeCode.value"
          :playing="scenePlay.playing.value"
          :step="scenePlay.step.value"
          :step-total="scenePlay.stepTotal.value"
          :hide-admin="Boolean(shareToken)"
          @play="onPlayScene"
          @reset="onResetScene"
          @toggle-dispatch="onToggleDispatch"
          @cast="onCast"
          @config="openHallConfig"
        />
      </div>

      <!--
        ?token= 取数失败：给一整张错误卡，而不是一闪而过的 toast。
        客户点开的链接失效后再对着空画布猜，比看到一句「链接无法打开」糟得多。
      -->
      <div v-if="shareError" class="pv-share-error" role="alert">
        <Icon icon="mdi:link-off" :size="34" class="se-icon" />
        <h3 class="se-title">链接无法打开</h3>
        <p class="se-desc">{{ shareError }}</p>
        <p class="se-tip">请联系您的顾问重新获取链接。</p>
      </div>

      <!--
        三档视角：
          正面 = 标准 2D 平面图（CSS 零变换）
          斜视 = CSS 3D 伪等轴测（默认，零依赖、够用）
          3D   = three.js 真实渲染（可拖拽旋转，按需动态加载，不进首屏 chunk）

        3D 子 chunk 加载失败时（弱网/移动端常见），不要留一块空白画布：
        渲染错误卡片 + 「重试」/「切回平面图」两个出口。L0/L1 没有 3D 按钮，
        进不到 viewMode === '3d'，所以这两个档位永远不会看到失败态。
      -->
      <Iso3DStage
        v-if="viewMode === '3d' && !stage3dFailed"
        :key="stage3dKey"
        ref="stage3dRef"
        :floorplan="activeFloorplan"
        :rooms="activeRooms"
        :items="activeItems"
        :walls="walls3d"
        :theme="theme3d"
        :quality="quality"
        :hide-admin="Boolean(shareToken)"
        @pick="on3dPick"
        @fallback="on3dFallback"
      />
      <div v-else-if="viewMode === '3d'" class="pv-3d-fail" role="alert">
        <Icon icon="mdi:cube-off-outline" :size="34" class="fail-icon" />
        <p class="fail-title">3D 视图加载失败</p>
        <p class="fail-desc">可能是网络不稳，3D 素材包没下载完整。平面图与设备控制照常可用。</p>
        <div class="fail-actions">
          <el-button v-if="stage3dRetry < 2" type="primary" size="small" @click="retry3d">重试</el-button>
          <el-button size="small" @click="switchView('top')">切回平面图</el-button>
          <el-button v-if="stage3dRetry >= 2" link size="small" @click="reloadPage">刷新页面</el-button>
        </div>
        <p v-if="stage3dRetry >= 2" class="fail-hint">已连续重试 2 次仍失败，请刷新页面后再试。</p>
      </div>
      <TwinStage
        v-else-if="viewMode === 'twin' && !stageTwinFailed"
        :key="stageTwinKey"
        :plan-name="planName"
        :floorplan="activeFloorplan"
        :rooms="activeRooms"
        :items="activeItems"
        :walls="walls3d"
        :floors="floorplansWithData"
        :active-floor-id="activeFloorplanId"
        :quality="quality"
        ref="twinStageRef"
        :minimal="embedTwin"
        :share-mode="Boolean(shareToken)"
        :control-request="onTwinControlRequest"
        @fallback="onTwinFallback"
        @floor-change="pickFloor"
      />
      <div v-else-if="viewMode === 'twin'" class="pv-3d-fail" role="alert">
        <Icon icon="mdi:cube-off-outline" :size="34" class="fail-icon" />
        <p class="fail-title">3D 数字孪生加载失败</p>
        <p class="fail-desc">可能是网络不稳，孪生视图素材包没下载完整。平面图与设备控制照常可用。</p>
        <div class="fail-actions">
          <el-button v-if="stageTwinRetry < 2" type="primary" size="small" @click="retryTwin">重试</el-button>
          <el-button size="small" @click="switchView('top')">切回平面图</el-button>
          <el-button v-if="stageTwinRetry >= 2" link size="small" @click="reloadPage">刷新页面</el-button>
        </div>
        <p v-if="stageTwinRetry >= 2" class="fail-hint">已连续重试 2 次仍失败，请刷新页面后再试。</p>
      </div>
      <ViewerStage
        v-else
        :base-map-url="demoBaseMap"
        :floorplan-dim="dim"
        :icon-glow="glow"
        :stage-bg="stageBg"
        :stage-dark="theme3d === 'night'"
        ref="stageRef"
        :floorplan="activeFloorplan"
        :rooms="activeRooms"
        :items="activeItems"
        :walls="activeWalls"
        :view-mode="viewMode"
        :active-id="activeItem?.id"
        @pick="onPick"
      />

      <!--
        三档视角都开放，但**默认仍是平面图**：
        对客分享/交付册用正面平面图（客户一眼认得出自己家、不会因立体感不真实而怀疑方案），
        主持人现场演示时再切「斜视」或「3D」。3D 是完整 three.js 场景（墙/门窗/8 类设备/
        状态发光/可点击控制），不再是空壳，所以可以放心放出来。
      -->
      <!--
        视角条是一个整体浮层：风格与复位也放在里面，而不是右上角另开一个工具条。
        右上角已被场景条 .vsb__right 与投屏按钮占据，独立工具条会被它们盖住（实测
        elementFromPoint 命中的是别的元素，真人点不到），共用一个容器才能稳稳可点。
      -->
      <!-- data-tier 供 scripts/verify-capability-tier.py 断言真实档位；否则 L2/L3 的 DOM 完全同形 -->
      <div v-if="!embedTwin" class="pv-view-toggle" :data-tier="tier">
        <button class="pv-view-btn" :class="{ on: viewMode === 'top' }" @click="switchView('top')">
          <Icon icon="mdi:floor-plan" :size="15" /><span>平面图</span>
        </button>
        <!-- 能力分档：L0 连斜视都不给（可能连 2D 都吃力）；L1 只到斜视；L2/L3 才开 3D -->
        <button
          v-if="tier !== 'L0'"
          class="pv-view-btn"
          :class="{ on: viewMode === 'iso' }"
          @click="switchView('iso')"
        >
          <Icon icon="mdi:axis-arrow" :size="15" /><span>斜视</span>
        </button>
        <button
          v-if="tier !== 'L0' && tier !== 'L1'"
          class="pv-view-btn"
          :class="{ on: viewMode === '3d' }"
          @click="switchView('3d')"
        >
          <Icon icon="mdi:cube-outline" :size="15" /><span>3D</span>
        </button>
        <button
          v-if="tier !== 'L0' && tier !== 'L1'"
          class="pv-view-btn"
          :class="{ on: viewMode === 'twin' }"
          @click="switchView('twin')"
        >
          <Icon icon="mdi:home-city-outline" :size="15" /><span>孪生</span>
        </button>
        <template v-if="viewMode === '3d'">
          <i class="pv-view-sep"></i>
          <!--
            主题下拉只在管理端出现。
            客户拿到的是「看效果」的链接，看到四个风格选项第一反应是「方案还没定稿」，
            而且 390px 下这一项就占 106px，正是视角条溢出、复位按钮点不到的元凶。
            客户态保留「复位」—— 拖乱了视角要能一键拉回来，这是功能不是配置。
          -->
          <el-select
            v-if="!shareToken"
            v-model="theme3d"
            size="small"
            class="pv-view-theme"
            @change="stage3dRef?.setTheme?.(theme3d)"
          >
            <el-option label="玻璃拟态" value="glass" />
            <el-option label="卡通风" value="cartoon" />
            <el-option label="奶油风" value="cream" />
            <!-- 夜景：深色底上灯光/场景染色才看得出来，浅色玻璃底会被冲淡 -->
            <el-option label="夜景" value="night" />
          </el-select>
          <el-button class="pv-view-reset" size="small" @click="stage3dRef?.reset?.()">复位</el-button>
        </template>
        <!--
          画质按钮不能放进 3D 专属区：一旦自动/手动降到 L1，3D 控件会整块移除，
          用户就再也调不回来了（实测点第 3 次降到 L1 后按钮消失、无从恢复）。
          所以只要不是 L0 就常驻，降档后还能一键调回自动或强制高画质。
        -->
        <!--
          画质档位是内部调试开关，客户演示页(?token=)不显示：
          客户看到「画质 自动」会以为是系统设置/后台配置，削弱演示的专业感。
          管理端仍常驻，降档后还能一键调回。
        -->
        <template v-if="tier !== 'L0' && !shareToken">
          <i class="pv-view-sep"></i>
          <el-tooltip :content="tierTip" placement="top">
            <el-button class="pv-view-quality" size="small" @click="cycleTier">{{ tierButtonText }}</el-button>
          </el-tooltip>
        </template>
        <!--
          「分享给客户」常显入口：原来只放在收起的侧栏底部，侧栏收起后看不到。
          管理端演示态（无 shareToken）挂在视角切换条末尾；?token= 分享态与 embed 嵌入态不显示，保持只读/嵌入干净。
        -->
        <template v-if="!shareToken">
          <i class="pv-view-sep"></i>
          <el-button type="primary" size="small" class="pv-view-share" @click="shareVisible = true">
            <Icon icon="mdi:share-variant-outline" :size="14" /><span>分享给客户</span>
          </el-button>
        </template>
      </div>

      <!-- 楼层切换（复用设计器那套，语义一致：ALL = 叠墙段） -->
      <FloorSwitcher
        v-if="viewMode !== 'twin' && !embedTwin"
        :floorplans="floorplansWithData"
        :active-id="activeFloorplanId"
        :show-all="showAll"
        @pick="pickFloor"
        @pick-all="pickAll"
      />

        <!--
        演示效果面板是内部调参工具（底图暗度/图标亮度），只给管理端用。
        客户页 ?token= 隐藏：右下角那个齿轮面板会让客户误以为进了后台配置界面。
      -->
      <div class="pv-visual" v-if="!shareToken && viewMode !== 'twin' && !embedTwin">
        <DemoVisualPanel v-model:dim="dim" v-model:glow="glow" placement="top" />
      </div>
    </main>

    <!--
      设备控制小卡：锚定在点位旁边，点哪出现哪

      更早是浮在画布右上角（right:74px）的常驻卡片，挡住右上角房间；
      中间一版改成居中浮窗 + 半透明遮罩，又遮住半张图。
      现在是 272px 的锚定小卡，右侧放不下自动翻到左侧，不占布局、不压图。

      免登录页（?token=）两个参数一起改：
        allow-device=false → DevicePopup 把 source 强制成 local，底部说明说「演示模式 · 只会改变画面」，
                            而不是「已连接 HA · 会同步到真实设备」（分享 token 根本不下发真机，那是假承诺）
        control-handler   → 走 externalControl 分支，面板只算「要调什么」，不发 controlDevice（会 401）
    -->
    <DevicePopup
      v-if="activeItem && !embedTwin"
      :item="activeItem"
      :anchor="anchor"
      :allow-device="shareToken ? shareAllowDevice : true"
      :room-name="roomNameOf(activeItem)"
      :control-handler="shareToken ? onShareControl : undefined"
      @close="activeItem = null"
      @device-changed="onControlChanged"
    />

    <!-- 分享链接管理：生成 / 复制 / 撤销。链接本身由前端拼（后端不知道访问域名） -->
    <ShareDialog v-model="shareVisible" :plan-id="planId" />

    <!-- 展厅投屏设置：门店配一次，之后点「投屏到电视」直接用 -->
    <el-dialog v-model="hallVisible" title="展厅投屏设置" width="620px">
      <el-alert type="info" :closable="false" show-icon style="margin-bottom: 12px">
        <template #title>
          电视先在 HA 里配成 androidtv 集成（电视上开一次 ADB 调试，IP 填在 HA 里），
          这里填它在 HA 里的实体。投屏通过 HA 下发 adb 命令，后台不需要装 adb。
        </template>
      </el-alert>
      <el-form :model="hallConfig" label-width="120px">
        <el-form-item label="HA 实例">
          <el-input-number
v-model="hallConfig.instanceId" :min="1" :controls="false"
            placeholder="留空取第一个可用实例" style="width: 220px" />
        </el-form-item>
        <el-form-item label="电视实体">
          <el-input v-model="hallConfig.tvEntityId" placeholder="media_player.shou_ting_dian_shi" />
        </el-form-item>
        <el-form-item label="播报设备">
          <el-input v-model="hallConfig.ttsEntityId" placeholder="media_player.voice_assistant" />
        </el-form-item>
        <el-form-item label="TTS 服务">
          <el-input v-model="hallConfig.ttsDomain" placeholder="tts" style="width: 45%" />
          <span style="margin: 0 6px; color: var(--el-text-color-secondary)">/</span>
          <el-input v-model="hallConfig.ttsService" placeholder="speak" style="width: 45%" />
        </el-form-item>
        <el-form-item label="文本参数名">
          <el-input v-model="hallConfig.ttsParam" placeholder="语音助手 TTS 集成填 text，HA 通用 tts.speak 填 message" />
        </el-form-item>
        <el-form-item label="演示页地址">
          <el-input v-model="hallConfig.castUrl" placeholder="http://127.0.0.1:18080/plan/viewer?id={planId}" />
          <div class="hint">地址里的 {planId} 会被替换成当前方案编号</div>
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="hallConfig.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="hallVisible = false">取消</el-button>
        <el-button type="primary" :loading="hallSaving" @click="submitHallConfig">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'
/**
 * 方案演示视图（给客户看的那种，不是画图工具）
 *
 * 和设计器的分工：
 *   设计器 = 画（吸附、草稿、属性面板、要权限）
 *   这里   = 看 + 就地控（视角可切、点设备弹卡片、不跳页）
 *
 * 视角切换为什么用 CSS 3D 而不是 three.js：
 *   参考效果是**等轴测视角**，不是真三维。倾斜同一套 SVG 就能得到同样的观感，
 *   零依赖、俯视时天然就是标准 2D 平面图、过渡是一条 CSS transition。
 *   真 3D 要重做材质/相机/拾取，收益只在「能转圈」，不属于这一步的目标。
 */
import { computed, defineAsyncComponent, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  controlPlanItem,
  getDesignerData,
  getPlanScenes,
  type DesignerItem,
  type PlanDesignerVO,
  type PlanScene
} from '@/api/saas/plan/designer'
import { getPlan } from '@/api/saas/plan'
import { controlSharedItem, getSharedPlan } from '@/api/saas/plan/share'
import { formatAmount } from '@/utils/format'
import { controlDevice } from '@/api/saas/iot/device'
import { getHallConfig, saveHallConfig as saveHallConfigApi, castToHall } from '@/api/saas/iot/hall'
import ViewerSceneBar from './ViewerSceneBar.vue'
import { useScenePlay } from './useScenePlay'
import { applyLocalControl } from './scenePlayer'
import ViewerStage from './ViewerStage.vue'
import { wallsFromDesignerJson, wallsFromRooms } from './wallSource'
import { useDemoVisual } from './useDemoVisual'
import DemoVisualPanel from './DemoVisualPanel.vue'
import {
  TIER_LABEL,
  downgradeByFps,
  getOverride,
  qualityOf,
  resolveTier,
  setOverride,
  type Tier,
  type TierSource
} from './useCapabilityTier'
/**
 * three.js 舞台按需加载：只有切到「3D」时才拉这 700KB 左右，
 * 首页与普通平面浏览完全不受影响（这是 3D 唯一的前端代价）。
 *
 * 失败兜底（P0）：
 *   原来是裸 loader，没有 timeout / onError。移动端弱网下拉这个按需 chunk
 *   一旦超时或 404，画布区就是一块永久空白 —— 没提示、没重试，
 *   客户只会以为演示页坏了。现在 20s 超时、自动重试 2 次，
 *   仍失败就置 stage3dFailed，由模板渲染错误卡片（不再渲染空组件）。
 */
const stage3dFailed = ref(false)
/** 手动重试次数：连续两次仍失败就改为提示刷新页面（失败的 import 会被浏览器缓存） */
const stage3dRetry = ref(0)
/** 递增它可强制 Vue 卸载并重建异步组件，让 loader 重新走一次 */
const stage3dKey = ref(0)
const Iso3DStage = defineAsyncComponent({
  loader: () => import('./Iso3DStage.vue'),
  timeout: 20000,
  onError(_err, retry, fail, attempts) {
    if (attempts <= 2) {
      retry()
      return
    }
    stage3dFailed.value = true
    fail()
  }
})
/** 3D 数字孪生（TwinManifest + 程序化 PBR 户型）同样按需加载，失败兜底与 3D 一致 */
const stageTwinFailed = ref(false)
const stageTwinRetry = ref(0)
const stageTwinKey = ref(0)
const TwinStage = defineAsyncComponent({
  loader: () => import('../twin/TwinStage.vue'),
  timeout: 20000,
  onError(_err, retry, fail, attempts) {
    if (attempts <= 2) {
      retry()
      return
    }
    stageTwinFailed.value = true
    fail()
  }
})
import FloorSwitcher from '../designer/FloorSwitcher.vue'
import PlanRequiredGuide from '../PlanRequiredGuide.vue'
import DevicePopup from '../device/DevicePopup.vue'
import ShareDialog from './ShareDialog.vue'
import ViewerSideList from './ViewerSideList.vue'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'SaasPlanViewer' })

const route = useRoute()
const router = useRouter()
const message = useMessage()

import { assetUrl } from '@/utils/assetUrl'

const planId = computed(() => String(route.query.id || ''))
/*
 * 投屏演示用的免登录令牌。
 *
 * 电视浏览器没有登录态，后端投屏时会把一个分享 token 拼进 URL
 * （HallCastServiceImpl.resolveCastToken）。有 token 就走公开接口取数，
 * 没有则走原来的登录态接口 —— 两条路拿到的 plan 是同一个类型。
 */
const shareToken = computed(() => String(route.query.token || ''))

/**
 * 嵌入模式：/plan/viewer?token=...&embed=twin 仅渲染 3D 孪生舞台，
 * 供 HTML 交付页/plan-deck 的 3D 页以 iframe 方式嵌入，不显示外围侧栏与视角条。
 */
const embedTwin = computed(() => String(route.query.embed || '') === 'twin')
/** 初始视角：?view=twin / ?view=3d 让「交互 PPT 全屏 3D」直接进入对应视角 */
const initialView = computed(() => String(route.query.view || ''))
/** 分享令牌是否开放设备操作（验收模式可下真机，演示模式仅本地预演或由后端按模式处理） */
const shareAllowDevice = ref(false)

/** SmartThings 皮肤开关：默认关闭，?skin=st 才启用，保证已验证的默认外观零改动 */
const stSkin = computed(() => String(route.query.skin || '') === 'st')

/**
 * 时段壁纸钩子：dawn(5-9) / day(9-17) / dusk(17-20) / night(20-5)。
 * 只读展示用，不参与任何设备/场景/视图状态。
 */
const daypart = computed(() => {
  const h = new Date().getHours()
  if (h >= 5 && h < 9) return 'dawn'
  if (h >= 9 && h < 17) return 'day'
  if (h >= 17 && h < 20) return 'dusk'
  return 'night'
})

/** 演示页是静态无 Layout 路由，自己给返回入口；历史为空就回方案列表 */
const goBackFromViewer = () => {
  if (window.history.length > 1) router.back()
  else router.push('/plan')
}
const loading = ref(true)
const data = ref<PlanDesignerVO | null>(null)
/**
 * ?token= 取数失败的人话文案（空 = 没失败）
 *
 * 客户态用页面内卡片展示，管理端仍走 toast —— 两种人两种说法：
 * 客户只关心「我该怎么办」，同事需要看到真正的错误信息。
 */
const shareError = ref('')

/** 本方案能播的场景（模板库现场解析，只含能落到点位上的） */
const scenes = ref<PlanScene[]>([])
/**
 * 真实下发开关
 *
 * <p>默认关：演示页最常被「在客户家里」打开，误把灯关了比不演示更糟。
 * <p>打开后播放场景，每条动作会按同一个时钟下发给 HA，展厅设备真的跟着动。
 */
const realDispatch = ref(false)
/** 一轮播放的下发统计：逐条弹窗会刷屏，结束时汇总一次 */
const dispatchStat = ref({ sent: 0, failed: 0, skipped: 0 })
const dispatchFirstError = ref('')

const scenePlay = useScenePlay(
  () => (data.value?.floorplans || []).flatMap((fp: any) => fp.items || []),
  {
    // 视觉动画落地的同一刻下发真机，两条时间轴不各走各的
    onAction: (action, item) => {
      /*
       * 免登录演示页（?token=）绝不真下发。
       *
       * 电视/客户浏览器没有后台登录态，controlDevice 会 401，
       * axios 拦截器弹「登录超时，请重新登录！」把整个演示页盖住 ——
       * 客户会以为系统坏了。同一个坑 usePointIconMap.ts:95 也踩过，
       * 当时的解法就是「没登录态就别请求」。
       */
      if (shareToken.value) {
        return
      }
      if (!realDispatch.value) {
        return
      }
      const deviceId = (item as any).deviceId
      if (!deviceId) {
        // 点位没绑设备（方案里放了产品但没落到具体那台机器）：跳过并计数，结束时告诉人
        dispatchStat.value.skipped++
        return
      }
      dispatchStat.value.sent++
      controlDevice({
        deviceId,
        service: action.service,
        data: action.data
      }).catch((err: any) => {
        dispatchStat.value.failed++
        if (!dispatchFirstError.value) {
          dispatchFirstError.value = err?.msg || '下发失败'
        }
      })
    },
    onFinish: () => {
      if (!realDispatch.value) {
        return
      }
      const { sent, failed, skipped } = dispatchStat.value
      if (!sent && !skipped) {
        return
      }
      const parts = [`已下发 ${sent - failed} 条`]
      if (failed) {
        parts.push(`${failed} 条失败：${dispatchFirstError.value}`)
      }
      if (skipped) {
        parts.push(`${skipped} 个点位未绑设备`)
      }
      ElMessage({
        type: failed ? 'warning' : 'success',
        message: parts.join('，'),
        duration: 6000
      })
    }
  }
)

const onPlayScene = (scene: PlanScene) => {
  // 每轮播放重新计数，避免上一轮的数字累加到这一轮
  dispatchStat.value = { sent: 0, failed: 0, skipped: 0 }
  dispatchFirstError.value = ''
  scenePlay.play(scene)
  if (viewMode.value === '3d') stage3dRef.value?.markScene?.(true)
  // 播场景不再动相机：相机完全由用户手动控制（复位按钮仍走 setPreset('iso')）。
  // 原来这里 focusRoom 会强制拉近，导致 3D 场景切换画面变化几乎全是相机移动而非灯光。
}

const onResetScene = () => {
  scenePlay.reset()
  if (viewMode.value === '3d') stage3dRef.value?.markScene?.(false)
  dispatchStat.value = { sent: 0, failed: 0, skipped: 0 }
  dispatchFirstError.value = ''
}

/**
 * 切换「真实下发」
 *
 * <p>打开时立刻说清楚这一步会让现场设备动 —— 门店里客户正在看，
 * 不说话就开灯会让人以为设备坏了。
 */
const onToggleDispatch = (value: boolean) => {
  realDispatch.value = value
  if (value) {
    ElMessage({
      type: 'warning',
      message: '已开启真实下发：播放场景时展厅设备会真的动作',
      duration: 4000
    })
  } else {
    ElMessage({ type: 'info', message: '已关闭真实下发：只演示画面', duration: 2500 })
  }
}
/** 展厅投屏配置弹窗 */
const hallVisible = ref(false)
const hallSaving = ref(false)
const casting = ref(false)
const hallConfig = reactive<any>({
  instanceId: undefined,
  tvEntityId: '',
  ttsEntityId: '',
  ttsDomain: 'tts',
  ttsService: 'speak',
  ttsParam: 'message',
  castUrl: '',
  enabled: 1,
  remark: ''
})

async function openHallConfig() {
  try {
    const data: any = await getHallConfig()
    if (data) {
      Object.assign(hallConfig, data)
    }
  } catch {
    /* 没配过就按空表单打开，让人直接填 */
  }
  hallVisible.value = true
}

async function submitHallConfig() {
  hallSaving.value = true
  try {
    await saveHallConfigApi({ ...hallConfig })
    ElMessage.success('展厅设置已保存')
    hallVisible.value = false
  } finally {
    hallSaving.value = false
  }
}

/**
 * 投屏到电视
 *
 * <p>做两件事：让电视打开当前方案的演示页 + 播一句讲解词。
 * 页面里的动画与设备动作由播放器继续，所以这里不碰 scenePlay。
 */
async function onCast() {
  if (!planId.value) {
    return
  }
  casting.value = true
  try {
    const sceneName = scenePlay.activeName.value || '本方案'
    const r: any = await castToHall({
      planId: planId.value,
      ttsText: `现在为您演示${sceneName}`
    })
    const parts = [r?.tvOk ? '电视已切到演示页' : `电视未切换：${r?.tvMessage || '未知原因'}`]
    parts.push(r?.ttsOk ? '已播报讲解词' : r?.ttsMessage || '未播报')
    ElMessage({ type: r?.tvOk ? 'success' : 'warning', message: parts.join('；'), duration: 8000 })
  } catch (e: any) {
    // 没配置时后端会给可直接照做的原因（缺电视实体 / 缺演示页地址），原样展示
    ElMessage.error(e?.msg || '投屏失败')
  } finally {
    casting.value = false
  }
}

/** 报价摘要：和册子报价页同源（plan_main），前端只展示不算 */
const quote = ref<{ count: number; total: number; final: number; discount: number } | null>(null)

/** 去册子看完整方案与报价（报价明细、按房间分组都在那边） */
const openDoc = () => {
  if (!planId.value) {
    return
  }
  window.open(`${import.meta.env.VITE_BASE_PATH || '/'}plan/doc?id=${planId.value}`.replace('//plan', '/plan'), '_blank')
}
const activeFloorplanId = ref<any>(null)
const showAll = ref(false)
/** top = 正面俯视（2D）/ iso = 等轴测斜视（CSS）/ 3d = three.js 真实渲染 */
const viewMode = ref<'top' | 'iso' | '3d' | 'twin'>('top')
const theme3d = ref<'glass' | 'cartoon' | 'cream' | 'night'>('glass')
const activeItem = ref<DesignerItem | null>(null)

/*
 * 能力分档（L0–L3）
 *
 * 判据只信两件可靠的事：能不能拿到 WebGL context、软渲染除外。
 * Safari 不提供 WEBGL_debug_renderer_info、也不支持 deviceMemory，
 * 所以「缺值」一律当未知，不当低配；高档位最后由 probeFps 实测帧率确认。
 */
const capInit = resolveTier()
const tier = ref<Tier>(capInit.tier)
const tierReasons = ref<string[]>(capInit.reasons)
const tierSource = ref<TierSource>(capInit.source)
const override = ref<Tier | ''>(getOverride())
const tierPixels = ref(capInit.signals.pixels)
// 大视口只把画质压一档，能力档位不变（4K 双屏仍可用 3D）
const quality = computed(() => qualityOf(tier.value, tierPixels.value))
const tierTip = computed(() => {
  const head =
    tierSource.value === 'override'
      ? `手动指定 ${tier.value}`
      : tierSource.value === 'perf'
        ? `实测降档 ${tier.value}`
        : `自动判定 ${tier.value}`
  return `${head}｜${TIER_LABEL[tier.value]}｜${tierReasons.value.join('；')}`
})
const tierButtonText = computed(() => {
  const map: Record<string, string> = { '': '画质 自动', L3: '画质 高', L2: '画质 中', L1: '画质 低' }
  return map[override.value] || '画质 自动'
})

/** 手动覆盖循环：自动 → 高(L3) → 中(L2) → 低(L1) → 自动。不提供 L0（无 WebGL 是客观状态，不该手动选） */
const cycleTier = () => {
  const seq: Array<Tier | ''> = ['', 'L3', 'L2', 'L1']
  const cur = seq.indexOf(override.value)
  const next = seq[(cur + 1) % seq.length]
  override.value = next
  setOverride(next)
  const r = resolveTier()
  tier.value = r.tier
  tierReasons.value = r.reasons
  tierSource.value = r.source
  if ((r.tier === 'L0' || r.tier === 'L1') && (viewMode.value === '3d' || viewMode.value === 'twin')) {
    viewMode.value = 'iso'
    activeItem.value = null
    stageRef.value?.fit?.()
  }
  ElMessage.info(
    `${next ? `已指定 ${next}` : '已恢复自动判定'}：${TIER_LABEL[r.tier]}`
  )
}

/** 切视角：3D 是按需动态加载的组件，切走时它会被销毁并释放 WebGL 资源 */
const switchView = (v: 'top' | 'iso' | '3d' | 'twin') => {
  // 双保险：按钮已按档隐藏，这里再挡一次直接调用
  if ((v === '3d' || v === 'twin') && (tier.value === 'L0' || tier.value === 'L1')) return
  if (v === 'iso' && tier.value === 'L0') return
  /*
   * 进 3D 前先确认当前楼层有东西可画。
   * 设计器会留下「建了楼层但一间房都没画」的空层，客户点进去是一片空板，
   * 看上去像 3D 坏了 —— 这里自动落到第一层有数据的楼层。
   */
  if ((v === '3d' || v === 'twin') && !floorHasData(activeFloorplan.value)) {
    const first = floorplansWithData.value[0]
    if (first) {
      activeFloorplanId.value = first.id
      showAll.value = false
    }
  }
  viewMode.value = v
  activeItem.value = null
  if (v !== '3d' && v !== 'twin') stageRef.value?.fit?.()
}

/**
 * 3D 加载失败后的「重试」
 *
 * <p>不能只调 async component 的 retry()：浏览器的 module map 会把失败的动态 import
 * 记成 errored record，同一个 URL 再 import 多半直接复用那次失败，点了等于没点。
 * <p>所以递增 key 让 Vue 卸载旧实例、用新实例重新走一次 loader（顺带清掉失败态）。
 * 连续两次仍失败就说明不是偶发抖动，引导用户刷新页面 —— 整页重载才会重新发起请求。
 */
const retry3d = () => {
  stage3dRetry.value += 1
  stage3dFailed.value = false
  stage3dKey.value += 1
}
const retryTwin = () => {
  stageTwinRetry.value += 1
  stageTwinFailed.value = false
  stageTwinKey.value += 1
}

const reloadPage = () => window.location.reload()

/** 3D 里点到设备：复用现有 DevicePopup，锚点直接用鼠标屏幕坐标（3D 没有 .vpoint DOM） */
const on3dPick = (item: DesignerItem, pos: { x: number; y: number }) => {
  activeItem.value = item
  anchor.value = pos
}

/**
 * 进入 3D 后实测一次帧率：静态指纹只能挡住明显低配，
 * 真正「能不能流畅跑」必须用 GPU 实际出帧速度确认。
 * 只降不升；手动指定过画质就不干预。
 */
/** 每次进入 3D 递增；异步链回来时 token 变了就丢弃，避免快速来回切时两链互抢帧率 */
let probeToken = 0
watch(viewMode, async (v) => {
  if (v !== '3d' || override.value) {
    probeToken++
    return
  }
  const my = ++probeToken
  await new Promise((r) => setTimeout(r, 1200))
  /*
   * 三个必须复核的条件（原来只 await 一次就继续，会出三种真问题）：
   *  ① 用户在这 1.2 秒里手动指定了画质 → 不能再自动降，否则按钮显示"高"、实际跑 medium
   *  ② 标签页不可见 → rAF 停摆，probe 只在超时里拿到 1–2 帧，会误报"实测 1fps"
   *  ③ 又快速切了一次 3D → 两条链各自强制渲染 48 帧，互相把对方测成一半帧率
   */
  if (my !== probeToken || override.value || document.hidden) return
  const fps = await stage3dRef.value?.probeFps?.(48)
  if (my !== probeToken || override.value || document.hidden || !fps) return
  const lower = downgradeByFps(tier.value, fps)
  if (!lower) return
  tier.value = lower
  tierSource.value = 'perf'
  tierReasons.value = [`实测 ${fps.toFixed(0)}fps，自动降到 ${lower}`]
  if (lower === 'L1') {
    if (viewMode.value === '3d' || viewMode.value === 'twin') {
      viewMode.value = 'iso'
      activeItem.value = null
      stageRef.value?.fit?.()
    }
    ElMessage.warning(`当前设备实测 ${fps.toFixed(0)}fps，已切到轻量斜视`)
  } else {
    ElMessage.info(`当前设备实测 ${fps.toFixed(0)}fps，画质已降到中`)
  }
})

/** WebGL 不可用/上下文丢失：退回平面图，绝不留在黑屏 */
const on3dFallback = (reason: string) => {
  viewMode.value = 'top'
  ElMessage.warning(`${reason}，已切回平面图`)
}
/** 孪生视图不可用：与 3D 一致退回平面图，避免黑屏 */
const onTwinFallback = (reason: string) => {
  viewMode.value = 'top'
  ElMessage.warning(`${reason}，已切回平面图`)
}
/** 左侧信息栏：默认收起，只留浮起按钮；点画布空白处自动收起 */
const sideOpen = ref(false)

/**
 * 点位中心（视口坐标）—— 设备小卡按它定位
 *
 * <p>`.vpoint` 是 0×0 的定位锚，可见圆形是里面的 `.vpoint-inner`，
 * 优先量后者；拿不到时退回前者（0×0 的中心就是点位本身）。
 */
const anchor = ref<{ x: number; y: number } | null>(null)

const rememberAnchor = (e: MouseEvent) => {
  const t = e.target as HTMLElement | null
  const el = t?.closest?.('.vpoint-inner') || t?.closest?.('.vpoint')
  if (!el) {
    return
  }
  const r = el.getBoundingClientRect()
  anchor.value = { x: r.left + r.width / 2, y: r.top + r.height / 2 }
}

/** 点画布空白（不包含点位：点位上有 .stop）收起信息栏 */
const onStageClick = () => {
  if (sideOpen.value) {
    sideOpen.value = false
  }
}
/** 分享弹窗 */
const shareVisible = ref(false)
/**
 * 从方案卡片点「分享」进来时直接拉起分享弹窗
 *
 * 卡片上那个按钮的意图很明确就是发链接，让他落地后再找一遍「分享给客户」
 * 按钮，等于白点一次。数据加载完成后再开，否则弹窗里的方案名是空的。
 */
const openShareIfAsked = () => {
  if (String(route.query.share || '') === '1') {
    shareVisible.value = true
  }
}
const stageRef = ref<any>()
const twinStageRef = ref<any>(null)
const stage3dRef = ref<any>()
/** 演示视觉参数（底图暗度 / 图标亮度），三页共用 localStorage 偏好 */
const { dim, glow } = useDemoVisual()

const planName = computed(() => data.value?.planName || '')
const todayLabel = computed(() => {
  const d = new Date()
  const week = ['日', '一', '二', '三', '四', '五', '六'][d.getDay()]
  // 日期走统一工具；星期是中文短名，dayjs 的 dd 受 locale 影响，这里直接算更稳
  return `${formatDate(d, 'YYYY-MM-DD')} 星期${week}`
})

/**
 * 演示画布底图
 *
 * 分享页按方案主题选深浅；演示页是管理端浅色界面，优先用浅色版，
 * 没有浅色版才用深色版 —— 之前这里没接，演示时画布还是白底线稿，
 * 和客户在分享页看到的完全不是一个东西。
 */
const demoBaseMap = computed(() => {
  const fp: any = activeFloorplan.value
  return assetUrl(fp?.renderImageLight || fp?.renderImageDark || '')
})

const activeFloorplan = computed(
  () => (data.value?.floorplans || []).find((f) => String(f.id) === String(activeFloorplanId.value)) || null
)

/**
 * 主题 → 舞台底色
 *
 * <p>与 Iso3DStage 的 THEMES[t].bg 一一对应。平面图 / 斜视 / 3D 三档共用这一个值：
 * 之前只有 3D 跟随主题，平面图是白、斜视被写死成 palette-0d1119，同主题下三档三种底色，
 * 切一次视角画面就闪一下。
 */
const STAGE_BG: Record<'glass' | 'cartoon' | 'cream' | 'night', string> = {
  glass: PALETTE['eef1f7'],
  cartoon: PALETTE['eaf2ff'],
  cream: PALETTE['faf5ec'],
  night: PALETTE['151a24']
}
const stageBg = computed(() => STAGE_BG[theme3d.value] || STAGE_BG.glass)

/** 这一层有没有内容可看（房间 / 设备 / 墙段任一非空） */
const floorHasData = (fp: any): boolean => {
  if (!fp) {
    return false
  }
  const rooms = fp.rooms?.length || 0
  const items = fp.items?.length || 0
  const walls = (data.value?.walls || []).filter((w: any) => String(w.floorplanId) === String(fp.id)).length
  return rooms + items + walls > 0
}

/**
 * 只把「有数据的楼层」交给楼层切换器
 *
 * <p>设计器新建楼层时会先落一条空的楼层记录（A 方案的 2F 就是 0 房间 0 设备），
 * 客户点进去只看到一块空板；单层方案也不该出现 2F。
 * 不存在的楼层不渲染，单层时切换器自然整块消失（组件本身 length > 1 才显示）。
 */
const floorplansWithData = computed(() => (data.value?.floorplans || []).filter((f) => floorHasData(f)))

const activeRooms = computed(() => activeFloorplan.value?.rooms || [])
const activeItems = computed(() => activeFloorplan.value?.items || [])
const activeWalls = computed(() => {
  const all = data.value?.walls || []
  return showAll.value
    ? all
    : all.filter((w: any) => String(w.floorplanId) === String(activeFloorplanId.value))
})

/**
 * 3D 舞台的墙：**永远只给当前楼层**
 *
 * <p>2D 的「全部楼层」是叠在一起看的（每层各画各的，平面图能分辨），
 * 但 3D 里所有墙的 y 都从 0 起（Iso3DStage.buildWall），两层共用的外墙会精确重叠 →
 * 整面墙 z-fighting 闪烁。3D 看单层的墙 + 全部楼层的房间/设备，已经足够表达空间关系。
 */
/**
 * 3D 舞台的墙体
 *
 * 三级来源，优先级从高到低（补充）：
 *   1. `plan_wall` 表 —— 设计器逐面存过的真实墙，含手工调的墙厚/材质
 *   2. `plan_floorplan.designer_json` —— 设计器整份 JSON 里的 nodes+walls+openings
 *   3. 房间矩形合成 —— 连 designer_json 都没有的老方案（如大锅小区）
 *
 * 为什么必须有 2、3：`plan_wall` 当时只有 6 行（仅自测方案），客户方案是 0 行。
 * 只认第 1 级的话，3D 永远是「一张底图贴在平板上斜着看」，不是户型。
 */
const walls3d = computed(() => {
  const fromDb = (data.value?.walls || []).filter(
    (w: any) => String(w.floorplanId) === String(activeFloorplanId.value)
  )
  if (fromDb.length) return fromDb

  const fp: any = activeFloorplan.value
  if (!fp) return []
  const scale = Number(fp.scaleRatio) || 119
  const ceiling = Number(fp.ceilingHeight) || 2.8

  const fromDesigner = wallsFromDesignerJson(fp.designerJson, scale)
  if (fromDesigner.length) return fromDesigner

  return wallsFromRooms(activeRooms.value as any, scale, ceiling)
})

/** 所有绑了设备的点位（统计与传感器读数都基于它，跨楼层一起算） */
const allBoundItems = computed(() =>
  (data.value?.floorplans || []).flatMap((f) => (f.items || []).filter((it) => it.deviceVisual))
)

const byDomain = (domain: string) => allBoundItems.value.filter((it) => it.deviceVisual?.domain === domain)
const lightTotal = computed(() => byDomain('light').length)
const lightOn = computed(() => byDomain('light').filter((it) => it.deviceVisual?.on).length)
const climateTotal = computed(() => byDomain('climate').length)
const climateOn = computed(() => byDomain('climate').filter((it) => it.deviceVisual?.on).length)
const coverTotal = computed(() => byDomain('cover').length)
const coverOpen = computed(
  () => byDomain('cover').filter((it) => (it.deviceVisual?.positionPct ?? 0) > 0 || it.deviceVisual?.on).length
)

/** 温湿度：从传感器的 numericValue 找，不编造 */
const tempSensor = computed(() => {
  const hit = allBoundItems.value.find((it) => {
    const v = it.deviceVisual
    return v?.domain === 'sensor' && (v.unit === '°C' || v.unit === '℃') && v.numericValue != null
  })
  return hit?.deviceVisual || null
})
const humiditySensor = computed(() => {
  const hit = allBoundItems.value.find((it) => {
    const v = it.deviceVisual
    return v?.domain === 'sensor' && v.unit === '%' && v.numericValue != null
  })
  return hit?.deviceVisual || null
})
/** 温度条按 10~35℃ 映射，只为给一个直观长度，不是精确刻度 */
const tempPct = computed(() => Math.min(100, Math.max(0, ((Number(tempSensor.value?.numericValue) - 10) / 25) * 100)))
const humidityPct = computed(() => Math.min(100, Math.max(0, Number(humiditySensor.value?.numericValue) || 0)))

/** 房间名：浮窗标题下方那行「房间 · 型号」用它，跨楼层查找（点位可能不在当前层） */
const roomNameOf = (it: DesignerItem | null) => {
  if (!it) {
    return ''
  }
  const fp = (data.value?.floorplans || []).find((f) => (f.items || []).some((x) => x.id === it.id))
  return (fp?.rooms || []).find((r) => String(r.id) === String((it as any).roomId))?.name || ''
}

/**
 * 防止 load 并发重复
 *
 * 实测首屏每个接口都请求了两次（designer/get、plan/get、scenes、brand、point-icon），
 * DOM 里只有一个 .pv-page，说明不是双挂载，而是 load 被触发了两次。
 * 这里用一个 in-flight 标记挡住并发的那一次 —— 不管第二个调用从哪来，都不该再打一遍服务器。
 */
let loadInFlight = false

const load = async (force = false) => {
  /*
   * force = 主动刷新（reload）时必须执行，只有「同一次进入页面的并发调用」才去重。
   *
   * 之前一刀切 return，结果 reload() 被挡住：数据没换，场景播放态也进不去
   * （门禁 verify-plan-interaction 的「进入播放态」就是这么挂的）。
   */
  if (loadInFlight && !force) {
    return
  }
  // 带 token 的投屏演示页可以没有 ?id=，方案 id 由分享数据自己带
  if (!planId.value && !shareToken.value) {
    message.warning('缺少方案 id，请从方案列表点「演示」进入')
    loading.value = false
    return
  }
  loadInFlight = true
  loading.value = true
  shareError.value = ''
  try {
    if (shareToken.value) {
      /*
       * 投屏演示：免登录取数。分享返回的 plan 和 designer/get 是同一个类型，
       * 但价格字段已被后端剥离，所以下面的报价块整体跳过。
       */
      const shared = await getSharedPlan(shareToken.value)
      data.value = shared.plan
      shareAllowDevice.value = Boolean(shared.allowDevice)
      // 分享的场景是「HA 实体 → 动作」，用 entityItemMap 落回点位编号，
      // 否则场景播放器按 itemId 找不到设备
      const map = shared.entityItemMap || {}
      scenes.value = (shared.scenes || []).map((sc: any) => ({
        ...sc,
        /*
         * 分享接口不下发 code，而场景条用 code 判定选中态 ——
         * 不补的话 undefined === undefined 会让 10 个场景同时高亮、
         * 10 个重复 :key、10 条进度条，复位按钮又永远不渲染。
         * id 有值（如 903001），优先用它。
         */
        code: sc.code || sc.category || String(sc.id),
        actions: (sc.actions || []).map((a: any) => ({
          ...a,
          itemId: map[a.entityId] ?? null
        }))
      }))
      scenePlay.takeSnapshot()
    } else {
      data.value = await getDesignerData(planId.value)
    }
    const list = data.value.floorplans || []
    /*
     * 默认落在「第一层有数据的楼层」。
     * 设计器建过的空楼层（A 方案的 2F：0 房间 0 设备）不该成为首屏 ——
     * 客户第一眼看到空板，会以为方案没做好。
     */
    const usable = list.filter((f) => floorHasData(f))
    const pool = usable.length ? usable : list
    if (!pool.some((f) => String(f.id) === String(activeFloorplanId.value))) {
      activeFloorplanId.value = pool[0]?.id ?? null
    }
    // 嵌入孪生 / 交互 PPT 全屏入口：加载完成后直接进入 3D 视角
    if (embedTwin.value || initialView.value === 'twin') {
      if (!floorHasData(activeFloorplan.value)) {
        const first = floorplansWithData.value[0]
        if (first) activeFloorplanId.value = first.id
      }
      viewMode.value = 'twin'
    } else if (initialView.value === '3d') {
      viewMode.value = '3d'
    }
    /*
     * 报价摘要：**不 await**。
     * 它只是侧边栏一个数字，晚 200ms 出来没人会注意；
     * 但 if await 了，方案详情慢一点就会把后面的场景加载一起拖住 ——
     * 客户看到的是「场景条没了」，比报价晚一点出来严重得多。
     */
    quote.value = null
    // 免登录演示没有价格（分享数据已剥离），不发这个请求
    if (!shareToken.value) getPlan(planId.value)
      .then((detail: any) => {
        quote.value = {
          count: (detail?.items || []).length,
          total: Number(detail?.totalAmount) || 0,
          final: Number(detail?.finalAmount) || 0,
          discount: Number(detail?.discount) || 1
        }
      })
      .catch(() => {
        quote.value = null
      })
    // 场景：模板库现场解析，只返回能落到本方案点位上的
    // 单独 try —— 场景拉不到不该让整个演示页空白
    if (!shareToken.value) {
      try {
        scenes.value = await getPlanScenes(planId.value)
        // 存一份初始视觉快照：切场景前要复位，否则两次场景会叠加
        scenePlay.takeSnapshot()
      } catch {
        scenes.value = []
      }
    }
  } catch (err: any) {
    /*
     * 客户态（?token=）改页面内错误卡。
     *
     * token 过期/被撤销/网络异常是客户最可能遇到的情况，一闪而过的 toast
     * 客户既来不及看也不知道下一步找谁。管理端（自己点演示进来）保持原 toast，
     * 那是给同事看的。
     *
     * 补充事实：getSharedPlan 走的是裸 fetch（见 api/saas/plan/share.ts），
     * 不经过 axios 拦截器，所以这里只会有这一条提示，不存在「弹两条」的问题；
     * 也不需要给请求加 silent —— fetch 没有这个开关。
     */
    if (shareToken.value) {
      shareError.value = err?.message || '链接打不开，请联系您的顾问重新获取'
    } else {
      message.error(err?.message || '加载方案失败')
    }
  } finally {
    loading.value = false
    loadInFlight = false
  }
}

/**
 * 控制成功后**本地应用**，不重拉全量
 *
 * <p>以前这里是 `@changed="reload"` —— 客户点一下开关就重发
 * designer/get + plan/scenes + plan/get 三个请求。演示时连点几下会明显卡，
 * 而且这些请求全都是拿「和刚才一样的数据」，纯浪费。
 *
 * <p>现在用控制面板回传的 service/data，按和场景播放**同一套换算**
 * （applyLocalControl）更新这一个点位的 visual，零额外请求。
 * 点一次开关 = 1 个控制请求，没有别的。
 *
 * <p>副作用：真实设备如果对参数做了修正（比如空调温度取整、窗帘限位），
 * 本地显示会短暂和真机有差。切楼层或下次进页面会拉到真实值 ——
 * 演示场景里这个取舍是对的：**响应快比绝对精确更重要**。
 */
const applyVisualToItem = (item: DesignerItem, next: any) => {
  if (!item || !next) return
  item.deviceVisual = next
  // 同一份数据在 floorplans[].items 里也有一份引用，那边一起改，
  // 否则舞台上的图标不会跟着变（画布渲染读的是 floorplans 里的对象）
  for (const fp of data.value?.floorplans || []) {
    const hit = (fp.items || []).find((x: any) => String(x.id) === String(item.id))
    if (hit) {
      hit.deviceVisual = next
    }
  }
}

const onControlChanged = (payload?: { service: string; data?: Record<string, any> }) => {
  const item = activeItem.value
  if (!item) {
    return
  }
  const next = applyLocalControl(item, payload)
  if (!next) {
    return
  }
  applyVisualToItem(item, next)
}

/**
 * 免登录演示页的控制入口：只改本地画面，不发任何请求。
 *
 * <p>电视/客户浏览器没有后台登录态，DeviceControlPanel 直连 controlDevice 会 401，
 * axios 拦截器弹「登录超时，请重新登录！」且不可关闭（showClose / closeOnPressEscape 全 false），
 * 整个演示页被盖住、只能刷新 —— 现场演示直接断。
 * <p>这里走 DevicePopup 的 externalControl 分支：面板只算「要调什么」，
 * 真正改的是本地 deviceVisual，画面照常动，语义正是「演示」。
 */
const onShareControl = async (payload?: { service: string; data?: Record<string, any> }) => {
  const item = activeItem.value
  if (!item || !payload) return
  // 分享只读（allowDevice=false）：只改本地画面，绝不发请求
  if (!shareAllowDevice.value) {
    onControlChanged(payload)
    return
  }
  try {
    const res: any = await controlSharedItem(shareToken.value, String(item.id), payload.service, payload.data || {})
    if (res && res.success === false) {
      message.warning(res.message || '控制失败')
      return
    }
    const next = res?.visual || applyLocalControl(item, payload)
    applyVisualToItem(item, next)
  } catch (err: any) {
    message.error(err?.message || '控制失败，请稍后重试')
  }
}

/**
 * 孪生视图（TwinStage）的控制入口
 *
 * - 免登录分享页（?token=）：与 2D 演示一致，只改本地 deviceVisual，不发请求（避免 401 弹窗）。
 * - 管理端：走统一入口 controlPlanItem（绑了 HA 实体转发真机；未绑走本地虚拟设备）。
 *   成功后用接口返回的 visual（没有就 applyLocalControl 本地换算）写回点位，
 *   同一份数据在 floorplans[].items 里的引用一起更新，3D 舞台 / 2D 视图共享状态。
 */
const onTwinControlRequest = async (
  item: DesignerItem,
  payload: { service: string; data?: Record<string, any> }
): Promise<{ ok: boolean; message?: string }> => {
  if (!item) return { ok: false, message: '点位不存在' }
  const applyVisual = (next: any) => applyVisualToItem(item, next)
  if (shareToken.value) {
    // 只读分享：本地虚拟演示；验收分享（allowDevice=true）：走公开控制接口下发真实设备
    if (!shareAllowDevice.value) {
      applyVisual(applyLocalControl(item, payload))
      return { ok: true }
    }
    try {
      const res: any = await controlSharedItem(shareToken.value, String(item.id), payload.service, payload.data || {})
      if (res && res.success === false) {
        return { ok: false, message: res.message || '控制下发失败' }
      }
      applyVisual(res?.visual || applyLocalControl(item, payload))
      return { ok: true }
    } catch (err: any) {
      return { ok: false, message: err?.message || '控制下发失败' }
    }
  }
  try {
    const res: any = await controlPlanItem({
      itemId: item.id,
      service: payload.service,
      data: payload.data
    })
    if (res && res.success === false) {
      return { ok: false, message: res.message || '控制下发失败' }
    }
    const next = res?.visual || applyLocalControl(item, payload)
    applyVisual(next)
    return { ok: true }
  } catch (err: any) {
    return { ok: false, message: err?.msg || err?.message || '控制下发失败' }
  }
}

const onPick = (item: DesignerItem) => {
  activeItem.value = item
  /*
   * 从左侧清单点进来时没有鼠标点击坐标，这里直接量画布上那个点位。
   * 点位点击走的是同一条路 —— 量出来的值和点上的坐标一致，卡片不会跳。
   */
  const host = Array.from(document.querySelectorAll<HTMLElement>('.vpoint')).find(
    (n) => n.dataset.id === String(item?.id)
  )
  const el = host?.querySelector<HTMLElement>('.vpoint-inner') || host
  if (el) {
    const r = el.getBoundingClientRect()
    anchor.value = { x: r.left + r.width / 2, y: r.top + r.height / 2 }
  }
}

const pickFloor = (id: any) => {
  activeFloorplanId.value = id
  showAll.value = false
  activeItem.value = null
  stageRef.value?.fit()
  stage3dRef.value?.fit()
}
const pickAll = () => {
  showAll.value = true
  activeItem.value = null
  stageRef.value?.fit()
  stage3dRef.value?.fit()
}

const goDesigner = () => router.push({ path: '/plan/designer', query: { id: planId.value } })

/** 嵌入页与宿主（plan-deck）的 3D 快照桥：postMessage 请求 → 抓取当前孪生画面返回 */
const onEmbedMessage = (e: MessageEvent) => {
  const d = e.data
  if (!d || d.type !== 'twin-capture-request') return
  if (e.origin !== location.origin) return
  const reply = (snapshot: string | null) => {
    try {
      ;(e.source as Window | null)?.postMessage(
        { type: 'twin-capture-result', id: d.id, snapshot },
        e.origin
      )
    } catch {
      // 宿主已关闭 / 跨域来源不处理
    }
  }
  const start = Date.now()
  const tryCapture = () => {
    if (twinStageRef.value?.isTwinReady?.()) {
      const snap = twinStageRef.value?.captureSnapshot?.() || null
      if (snap || Date.now() - start > 5000) {
        reply(snap)
        return
      }
    }
    if (Date.now() - start > 6500) {
      reply(null)
      return
    }
    window.setTimeout(tryCapture, 180)
  }
  tryCapture()
}

onMounted(async () => {
  await load()
  // 数据到位后再开分享弹窗，否则弹窗里的方案名与链接列表都是空的
  openShareIfAsked()
  window.addEventListener('message', onEmbedMessage)
})
</script>

<style lang="scss" scoped>
/*
 * 演示页整屏深色：.pv-page 已经占满 100vh，
 * body/html 也上深色，避免移动端地址栏收缩时露出白边。
 * 用 :has() 只在挂了演示页时生效，不影响其它页面。
 */
:global(body:has(.pv-page)),
:global(html:has(.pv-page)) {
  background: var(--color-palette-0d1119);
}

.pv-page.is-embed-twin {
  background: var(--color-palette-e7edf4);
}
.pv-page.is-embed-twin .pv-view-toggle,
.pv-page.is-embed-twin .pv-side,
.pv-page.is-embed-twin .pv-scenes,
.pv-page.is-embed-twin .pv-visual {
  display: none !important;
}
.pv-page.is-embed-twin .pv-main {
  position: absolute;
  inset: 0;
  width: 100vw;
  height: 100vh;
}
.pv-page.is-embed-twin :deep(.twin) {
  border-radius: 0;
}
.pv-page {
  display: flex;
  /*
   * 整屏演示：固定铺满视口，不依赖路由是否套 Layout。
   * 登录态下 /plan/viewer 会命中后台动态菜单（SaasPlanViewer）而被 Layout 包住，
   * 原来的 position:relative + height:100vh 会让页面从 80px 顶栏下方开始、底部 80px 溢出折屏外
   * （视角切换条被裁掉、页面出现滚动条）。fixed 全屏后与电视/分享页表现一致。
   * z-index 800 高于后台外壳（20），低于 Element Plus 弹层（2000+）。
   */
  position: fixed;
  inset: 0;
  z-index: 800;
  /* 深色兜底：SVG 会比容器大一圈（viewBox 裁剪），溢出部分透出的就是这层 */
  background: var(--color-palette-0d1119);
  width: 100vw;
  height: 100vh;
  height: 100dvh;
  overflow: hidden;
}

/* ============ 左侧信息栏（浮层，不再占 flex 宽度） ============ */
.pv-side {
  display: flex;
  position: absolute;
  top: 12px;
  left: 12px;
  z-index: 9;
  flex-direction: column;
  gap: 12px;
  width: 232px;
  max-height: calc(100% - 24px);
  padding: 10px 16px 16px;
  overflow-y: auto;
  background: var(--surface-card);
  border: 1px solid var(--border-base);
  border-radius: 14px;
  box-shadow: 0 14px 36px rgb(28 27 46 / 14%);
  transition: width 160ms ease, padding 160ms ease, box-shadow 160ms ease;
}

/* 收起：只剩 44px 的按钮，画布完整 */
.pv-side:not(.is-open) {
  width: 44px;
  padding: 6px;
  overflow: hidden;
  box-shadow: 0 6px 18px rgb(28 27 46 / 12%);
}

/* 收起时只留按钮，内容不删（日期 / 计数 / 温湿度 / 清单 / 报价都还在） */
.pv-side:not(.is-open) > *:not(.pv-toggle) {
  display: none;
}

/* 返回按钮：演示页不套 Layout，没有侧边栏就得自己给返回入口 */
.pv-back {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  color: var(--text-secondary);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 9px;
  transition: color 140ms ease, background 140ms ease;

  &:hover {
    color: var(--text-primary);
    background: var(--surface-hover);
  }
}

.pv-toggle {
  /* 触控目标：移动端 44pt 建议触控目标 */
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  color: var(--text-secondary);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 9px;
  transition: color 140ms ease, background 140ms ease;

  &:hover {
    color: var(--text-primary);
    background: var(--surface-hover);
  }
}

/*
 * 面板整体滚动：清单不再自己抢高度。
 * 不设 flex: none 时，max-height 一压，.vsl（flex:1 且 min-height:0）会被压成 0。
 */
.pv-side :deep(.vsl) {
  flex: none;
}

.pv-date {
  .d-main {
    font-size: 15px;
    font-weight: 600;
    color: var(--text-primary);
  }

  .d-sub {
    margin-top: 4px;
    overflow: hidden;
    font-size: 12px;
    color: var(--text-secondary);
    white-space: nowrap;
    text-overflow: ellipsis;
  }
}

.pv-stat {
  display: flex;
  align-items: baseline;
  gap: 8px;
  color: var(--text-regular);

  .s-label {
    flex: 1;
    font-size: 13px;
  }

  .s-num {
    font-size: 19px;
    font-weight: 700;
    color: var(--accent-text);
  }

  .s-total {
    font-size: 12px;
    color: var(--text-secondary);
  }
}

.pv-metric {
  .m-head {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    font-size: 12px;
    color: var(--text-secondary);
  }

  .m-val {
    font-size: 15px;
    font-weight: 600;
    color: var(--text-primary);
  }
}

/* 温湿度条：只用一条细色带示意，不做假曲线 */
.m-bar {
  height: 6px;
  margin-top: 8px;
  overflow: hidden;
  background: var(--surface-subtle);
  border-radius: 4px;

  i {
    display: block;
    height: 100%;
    /* 原来是 H=239° 的靛紫，与品牌 var(--color-palette-2157ac)/var(--color-palette-0fa99a) 脱节 */
    background: linear-gradient(90deg, var(--brand-primary), var(--brand-accent));
    border-radius: 4px;
    transition: width 400ms ease;
  }
}

.pv-hint {
  /* var(--color-palette-a8a8b8) on var(--color-palette-ffffff) 实测 2.34:1，远低于 4.5:1；换成正文次级色（var(--color-palette-666a7d) on 白 = 5.35）并抬到 12px */
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.pv-foot {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: flex-start;
  margin-top: auto;
}

.pv-share {
  width: 100%;
}

/* ============ 舞台 ============ */
.pv-main {
  position: relative;
  flex: 1;
  min-width: 0;

  /*
   * 演示区统一底色（后改为跟随主题）
   *
   * 白底上灯光看不出效果：发光球、地面光斑、房间染色都是低强度叠加，
   * 铺在浅色底上对比度不足 1.2:1，客户只会觉得「点了没反应」。
   *
   * ★ 但底色不能由这里写死：舞台的真实底色由 stageBg（跟随 3D 主题）内联注入，
   *   平面图 / 斜视 / 3D 三档必须同一个颜色。这行只是内联样式生效前的兜底。
   */
  background: var(--color-palette-0d1119);
}

/*
 * 3D 子 chunk 加载失败：画布中央给一句人话 + 两个出口。
 * 不写死色值，跟随现有主题变量，深色皮肤/夜景主题下也不会突然出现一块浅色。
 */
.pv-3d-fail {
  display: flex;
  position: absolute;
  inset: 0;
  z-index: 5;
  flex-direction: column;
  gap: 6px;
  align-items: center;
  justify-content: center;
  padding: 24px;
  text-align: center;
  color: var(--el-text-color-secondary);
  /* 卡片铺满画布但没有底色：不能挡住视角条/点位的点击，只有按钮自己接收事件 */
  pointer-events: none;

  .fail-icon {
    color: var(--el-text-color-placeholder);
  }

  .fail-title {
    margin: 2px 0 0;
    font-size: 15px;
    font-weight: 600;
    color: var(--el-text-color-primary);
  }

  .fail-desc {
    max-width: 300px;
    margin: 0;
    font-size: 12px;
    line-height: 1.6;
  }

  .fail-actions {
    display: flex;
    gap: 8px;
    align-items: center;
    margin-top: 6px;
    pointer-events: auto;
  }

  .fail-hint {
    margin: 2px 0 0;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

/* 客户态取数失败：整屏卡片，替代一闪而过的 toast（z-index 压在视角条/场景条之上） */
.pv-share-error {
  display: flex;
  position: absolute;
  inset: 0;
  z-index: 20;
  flex-direction: column;
  gap: 6px;
  align-items: center;
  justify-content: center;
  padding: 24px;
  text-align: center;
  background: var(--surface-card);

  .se-icon {
    color: var(--el-text-color-secondary);
  }

  .se-title {
    margin: 4px 0 0;
    font-size: 17px;
    font-weight: 600;
    color: var(--el-text-color-primary);
  }

  .se-desc {
    max-width: 320px;
    margin: 0;
    font-size: 13px;
    line-height: 1.6;
    color: var(--el-text-color-regular);
  }

  .se-tip {
    margin: 0;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }
}

/*
 * 斜视画布翻白（P1-1）
 *
 * 已由 stageBg 统一接管（见 STAGE_BG）：三档视角必须同一个底色，
 * 不能再单独给斜视写死一个 var(--color-palette-0d1119)。
 */

.pv-quote {
  margin: 8px 0 0;
  padding: 10px 12px;
  background: var(--el-fill-color-light);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
}

.pq-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.pq-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pq-amount {
  font-size: 20px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--el-color-primary);
}

.pq-sub {
  margin-top: 2px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.pq-more {
  margin-top: 4px;
}

.pv-scenes {
  position: absolute;
  top: 14px;
  right: 14px;
  left: 14px;
  z-index: 6;
}

/* 信息栏展开时把场景条推到侧栏右侧，避免「回家」chip 被盖住点不到（实测重叠 2550px²） */
.pv-scenes.is-side-open {
  left: 266px;
}

/*
 * 楼层切换挪到场景条下方。
 *
 * FloorSwitcher 是设计器和演示页共用的组件，它自己是 top:16px + right:14px + 无 z-index，
 * 而场景条是 top:14px + right:14px + z-index:6 —— 两者精确重叠且楼层被压住。
 * 实测 960 视口下 2F 完全不可见、1F 只露 11px 下沿，客户点不到 2 楼。
 * 不改共用组件（会动到设计器），只在演示页作用域内下移。
 */
.pv-page :deep(.floor-switcher) {
  top: 76px;
  z-index: 7;
}

/* 演示效果面板：落在画布右下角，卡片向上展开，避开底部居中的视角切换 */
.pv-visual {
  position: absolute;
  right: 14px;
  bottom: 18px;
  z-index: 8;
}

/* 孪生视图：整屏交给 TwinStage，隐藏演示页外围浮层（侧栏 / 场景条 / 效果面板） */
.pv-page.is-twin {
  .pv-side,
  .pv-scenes,
  .pv-visual {
    display: none !important;
  }
  .pv-main {
    overflow: hidden;
  }
  .pv-view-toggle {
    z-index: 14;
    /* 孪生模式只保留视角切换按钮（无主题/复位/画质），容器收窄 */
    box-shadow: 0 8px 24px -10px rgb(31 42 61 / 28%);
  }
}

.pv-view-toggle {
  /*
   * 居中方式改 margin auto（P1-2）。
   *
   * 原来 left:50% + width:auto + translateX(-50%)：shrink-to-fit 的可用宽度只有视口一半，
   * 960 宽下 3D 模式的按钮被压到 79/68/66px，「平面图」断成「平面/图」、
   * 「斜视」断成「斜/视」，容器从 337×42 变成 480×58，按钮高 48 —— 整条栏跳一下。
   * 改成左右贴边 + width:max-content + margin auto：容器按内容取宽，不再受视口一半限制。
   */
  position: absolute;
  right: 0;
  bottom: 18px;
  left: 0;
  display: flex;
  gap: 4px;
  align-items: center;
  width: max-content;
  height: 42px;
  padding: 4px;
  margin: 0 auto;
  background: var(--surface-card);
  border: 1px solid var(--border-base);
  border-radius: 12px;
  box-shadow: 0 3px 12px rgb(28 27 46 / 8%);

  /* 统一 --el-component-size-small，让 el-select 与 el-button 跟上按钮的 32px 基线 */
  --el-component-size-small: 32px;

  button.pv-view-btn {
    display: flex;
    gap: 8px;
    align-items: center;
    padding: 7px 14px;
    font-size: 12px;
    /* 不许折行：960 视口下原本会断成两行，把容器撑高到 58px */
    white-space: nowrap;
    color: var(--text-secondary);
    cursor: pointer;
    background: transparent;
    border: 0;
    border-radius: 12px;
    transition: all 140ms ease;

    &.on {
      color: var(--text-primary);
      background: var(--state-info-bg);
      /* 原来硬编码 var(--color-palette-c7d2fe)，暗色主题下对 var(--color-palette-1e1f3a) 是 10.7:1 的刺眼亮边 */
      box-shadow: inset 0 0 0 1px var(--brand-primary);
    }
  }

  .pv-view-sep {
    width: 1px;
    height: 20px;
    margin: 0 2px;
    background: var(--border-base);
    align-self: center;
  }

  .pv-view-theme {
    width: 106px;
  }

  .pv-view-reset,
  .pv-view-quality,
  .pv-view-share {
    height: 32px;
    padding: 0 12px;
  }

  .pv-view-share {
    display: inline-flex;
    gap: 6px;
    align-items: center;
    white-space: nowrap;
  }
}

/*
 * 就地控制卡片已搬到 views/saas/plan/device/DevicePopup.vue（锚定小卡）。
 *
 * 原来是 right:74px 的常驻卡片，压在户型图右上角、房间被遮住一半；
 * 现在卡片只出现在被点的点位旁（272px，右侧放不下就翻到左侧），关掉即消失。
 */

@media (max-width: 900px) {
  .pv-side {
    display: none;
  }

  /*
   * 视角条在移动端不能溢出（P0）
   *
   * 桌面端那套 left:0 + right:0 + width:max-content + margin:0 auto 在内容宽于包含块时，
   * margin:auto 会退化成 0，元素从 left:0 起排、右端直接顶出视口：
   * 实测 390px 视口下容器 width=419（超 29px），3D 模式「复位」有 48% 在屏幕外，真人点不到。
   *
   * 改成 left/right 同时给 + width:auto，容器宽度就由包含块决定（390-16=374），
   * 再用 max-width 与 overflow:hidden 兜底 —— 数学上不可能再溢出。
   * 内容放不下时换行（管理端手机预览有 8 个控件），绝不把按钮裁到屏幕外。
   */
  .pv-page .pv-view-toggle {
    right: 8px;
    /* 贴着底部安全区：iPhone 横条上方才点得到 */
    bottom: max(12px, env(safe-area-inset-bottom, 0px));
    left: 8px;
    flex-wrap: wrap;
    justify-content: center;
    width: auto;
    max-width: calc(100% - 16px);
    /* 桌面端 42px 固定高只够放 32px 按钮，移动端按钮要 40px 触控高度 */
    height: auto;
    min-height: 48px;
    padding: 4px;
    margin: 0;
    gap: 2px;
    overflow: hidden;
  }

  /* 文字 nowrap 的元素缩了就是切字，一律不缩 */
  .pv-page .pv-view-toggle button.pv-view-btn {
    flex: 0 0 auto;
    min-height: 40px;
    padding: 8px 10px;
    gap: 6px;
  }

  .pv-page .pv-view-toggle .pv-view-sep {
    flex: 0 0 auto;
    margin: 0 1px;
  }

  /* 唯一可收缩项：管理端手机预览时把宽度让给按钮；客户态根本不渲染这个下拉 */
  .pv-page .pv-view-toggle .pv-view-theme {
    flex: 0 1 96px;
    width: 96px;
    min-width: 0;
  }

  /* 复位/画质：视觉紧凑，但触控高度撑到 40px */
  .pv-page .pv-view-toggle .pv-view-reset,
  .pv-page .pv-view-toggle .pv-view-quality {
    flex: 0 0 auto;
    height: 40px;
    padding: 0 12px;
  }
}

.hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}
</style>

<!-- SmartThings 皮肤：非 scoped + .skin-st 前缀限定作用域，可穿透子组件 ViewerSceneBar -->
<style lang="scss">
@import './smartthings-skin.scss';
</style>
