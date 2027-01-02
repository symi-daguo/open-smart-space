<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div
    ref="viewportRef"
    class="viewer-viewport"
    :class="[`is-${viewMode}`, { 'is-dark': stageDark }]"
    :style="viewportStyle"
  >
    <div ref="stageInnerRef" class="stage-inner" :style="stageStyle">
      <!-- 房屋本体：地板 / 墙侧面 / 墙顶面，全部按原图像素坐标画，
           viewBox 与图片一致，所以和点位对得上 -->
      <!--
        width/height 用**裁剪后的尺寸**（viewW/viewH），不能用整图尺寸。

        之前是 width=1536 height=1024 配 viewBox=裁剪范围（947×966）——
        两者宽高比不一致，SVG 会把内容拉伸进一个更扁的画布，
        内容占不满、四周留一圈背景色，看起来就是「图没铺满 / 有一圈灰边」。
      -->
      <svg
        class="house-svg"
        :class="{ 'is-vector': !hasBaseMap }"
        :style="stageFilterStyle"
        :width="viewW"
        :height="viewH"
        :viewBox="viewBoxStr"
      >
        <!--
          房间光斑的渐变与裁剪

          裁剪是关键：光斑套上房间矩形后，出了房间就看不见 ——
          这就是「透明墙体」。没有它，墙边的灯会把光洒到隔壁房间，
          物理上不可能，客户一眼看出假。

          每个房间一份 gradient + clipPath，用 roomId 拼 id 保证唯一。
        -->
        <defs>
          <!--
            图纸边缘淡出蒙版

            效果图（客户上传/生成的渲染图）自带一圈纯色留白。无论那圈留白是浅灰还是深灰，
            它都是一块**矩形**，压在页面上就是「一张纸」的边界感 —— 深色界面上尤其突兀。

            做法：给底图套一个径向蒙版，从中心到边缘逐渐透明，
            图纸自然融进画布底色（画布已经等于页面色）。**不用去改画布颜色凑留白**，
            那样只是把「两层灰」换成「三层灰」。
          -->
          <!--
            图纸边缘处理：**大圆角 + 羽化**，不要径向淡出。

            试过两种都不对：
              · 不做处理   → 效果图自带的方形留白是一块硬边「纸」，深色界面上很突兀
              · 径向淡出   → 四个角落被吃掉，看着像「透过一个圆孔看图纸」，更像打错了光

            现在是圆角矩形（半径按图宽 2%），再用 feGaussianBlur 羽化边缘：
            图纸形状完整、四角柔和，和画布底色自然过渡，没有"圆孔"也没有"硬纸边"。
          -->
          <!--
            灯光泛光（bloom）

            ★ filter 区域必须开得比模糊半径大得多。
            SVG filter 默认区域是 bbox 外扩 10%，而 stdDeviation=14 的模糊
            会溢出这个框，**超出部分被裁成一条直线边** —— 这正是之前「光斑能看出圆边」的元凶之一。
            设到 -60%/220% 才够。

            只用两个（软/宽），所有灯共用：每盏灯各建一个 filter 会让 GPU 编译一堆着色器。
          -->
          <filter id="edgeFadeBlur" x="-10%" y="-10%" width="120%" height="120%">
            <feGaussianBlur stdDeviation="18" />
          </filter>
          <mask id="edgeFadeMask">
            <rect
              x="0"
              y="0"
              :width="imageW"
              :height="imageH"
              :rx="Math.round(imageW * 0.055)"
              :ry="Math.round(imageW * 0.055)"
              fill="var(--color-palette-ffffff)"
              filter="url(#edgeFadeBlur)"
            />
          </mask>
          <template v-for="g in roomGlows" :key="'glowDef' + g.roomId">
            <!--
              衰减要平缓：46% 就开始掉到一半时，房间四角几乎没光，
              看起来是「中间一盏灯」，而不是「一间屋子亮着」。
              62% 处还有七成，边缘才归零，整间才铺得开。
            -->
            <radialGradient :id="'rgGlow' + g.roomId">
              <stop offset="0%" :stop-color="g.color" :stop-opacity="g.strength" />
              <stop offset="38%" :stop-color="g.color" :stop-opacity="g.strength * 0.86" />
              <stop offset="62%" :stop-color="g.color" :stop-opacity="g.strength * 0.58" />
              <stop offset="82%" :stop-color="g.color" :stop-opacity="g.strength * 0.22" />
              <stop offset="94%" :stop-color="g.color" :stop-opacity="g.strength * 0.05" />
              <stop offset="100%" :stop-color="g.color" stop-opacity="0" />
            </radialGradient>
            <clipPath :id="'cpGlow' + g.roomId">
              <rect :x="g.clipX" :y="g.clipY" :width="g.clipW" :height="g.clipH" />
            </clipPath>
          </template>
          <!--
            每盏灯一份渐变：中心和衰减位置都按这盏灯的光束角算，不能共用。
            gradientUnits 用默认的 objectBoundingBox —— 同一个渐变套在不同半径的 circle 上会自动缩放。
          -->
          <!--
            房间色温洗墙也走径向渐变，不用纯色矩形。

            纯色矩形会在地板上留下一个**明显的方形边界** —— 现实里没有哪个灯
            能照出一个齐边的方块。渐变从房间中心向外淡到 0，边界自然消失；
            外层再套 clipPath，保证不会真的漫到隔壁房间。
          -->
          <radialGradient v-for="w in washedRooms" :key="'wg' + w.id" :id="'washGrad' + w.id">
            <stop offset="0%" :stop-color="w.color" :stop-opacity="w.alpha" />
            <stop offset="40%" :stop-color="w.color" :stop-opacity="w.alpha * 0.8" />
            <stop offset="66%" :stop-color="w.color" :stop-opacity="w.alpha * 0.48" />
            <stop offset="85%" :stop-color="w.color" :stop-opacity="w.alpha * 0.16" />
            <stop offset="96%" :stop-color="w.color" stop-opacity="0.02" />
            <stop offset="100%" :stop-color="w.color" stop-opacity="0" />
          </radialGradient>
          <radialGradient v-for="s in lightSpots" :key="'sg' + s.id" :id="'sptGrad' + s.id">
            <!--
              尾部要「快掉」：只有 3 档 stop 时，85~95% 处还剩 8~12% 的浓度，
              肉眼能看出一个圆边。加密 stop、让最后 20% 陡降，边缘才真的化开。
            -->
            <stop offset="0%" :stop-color="s.color" :stop-opacity="s.alpha" />
            <stop :offset="(s.falloff * 60).toFixed(0) + '%'" :stop-color="s.color" :stop-opacity="s.alpha * 0.8" />
            <stop :offset="(s.falloff * 100).toFixed(0) + '%'" :stop-color="s.color" :stop-opacity="s.alpha * 0.3" />
            <stop offset="88%" :stop-color="s.color" :stop-opacity="s.alpha * 0.06" />
            <stop offset="96%" :stop-color="s.color" stop-opacity="0.012" />
            <stop offset="100%" :stop-color="s.color" stop-opacity="0" />
          </radialGradient>
          <!--
            显示范围裁切

            底图 <image> 是按**原图像素坐标**整张画的（x=0 y=0 width=imageWidth），
            而 viewBox 只是原图的一个子集（这里 1297×1175 里的 804,288 起一块）。
            两者一旦不一致，整张图就会溢出画布 —— 实测底图实际铺了 2848×1600，
            是 viewBox 的 2.2 倍，画布四角全被底图盖住，浅米色底把光斑对比压到 1.2:1。

            SVG 根节点本来默认是 overflow: hidden（按 viewport 裁），
            但 .house-svg 之前写成了 visible。这里补一层显式 clipPath 兜住，
            同时也让 border-radius 的圆角处不会漏出底图。
          -->
          <clipPath id="cpStageView">
            <rect :x="cropBox?.x ?? 0" :y="cropBox?.y ?? 0" :width="viewW" :height="viewH" />
          </clipPath>
        </defs>
        <!--
          户型底图（客户上传/生成的那张图）

          之前这里**根本不画底图**，只画「房间矩形 + 墙体表」。结果是：
          用户辛辛苦苦上传一张带墙线的户型图，演示时屏幕上只有几个浅灰方块 ——
          等于白传。真实户型图本身就是最好的底图，不该只当参考尺寸用。

          底图放在最底层：房间填充与墙体都画在它上面，点位再压在更上层。
        -->
        <image
          v-if="hasBaseMap"
          :href="baseMapSrc"
          x="0"
          @error="baseMapBroken = true"
          y="0"
          :width="imageW"
          :height="imageH"
          :opacity="baseMapOpacity"
          preserveAspectRatio="none"
          mask="url(#edgeFadeMask)"
          clip-path="url(#cpStageView)"
        />

        <!--
          只压暗户型底图（白底图纸），不碰点位 / 灯光 / 墙体。

          SVG 是「后画盖前画」：rect 放在 <image> 之后、房间 <g> 之前，
          就只盖住底图本身；后面的房间描边、墙体、光斑、光晕都在它上层，
          点位更是 SVG 外的 HTML 元素 —— 于是「底图变暗、灯与点位保持原亮度」，
          而不是给整屏蒙一层黑框（用户明确抱怨过后者）。

          套和 <image> 同一个 edgeFadeMask：图纸边缘是圆角 + 羽化渐隐的，
          rect 不跟着羽化就会在四角露出一块硬矩形深色边 —— 那又是「黑框」。
          同一份蒙版保证 rect 形状与图纸完全一致，边缘一起淡出。
        -->
        <rect
          v-if="floorplanDim > 0 && hasBaseMap"
          x="0"
          y="0"
          :width="imageW"
          :height="imageH"
          fill="var(--color-palette-0d1018)"
          :fill-opacity="floorplanDim"
          mask="url(#edgeFadeMask)"
          pointer-events="none"
        />

        <!-- 地板：每间房一块。有底图时只描边不填充，否则会把墙线盖成一片灰 -->
        <g v-if="rooms.length">
          <component
            :is="room.shapeType === 2 ? 'polygon' : 'rect'"
            v-for="room in rooms"
            :key="'floor' + room.id"
            :points="room.shapeType === 2 ? polygonOf(room) : undefined"
            :x="room.shapeType === 2 ? undefined : num(room.rectX)"
            :y="room.shapeType === 2 ? undefined : num(room.rectY)"
            :width="room.shapeType === 2 ? undefined : num(room.rectW)"
            :height="room.shapeType === 2 ? undefined : num(room.rectH)"
            :fill="hasBaseMap ? 'transparent' : 'var(--vs-room-fill)'"
            :stroke="hasBaseMap ? 'none' : 'var(--vs-room-stroke)'"
            :stroke-width="hasBaseMap ? 0 : 2 / scale"
          />
        </g>
        <rect
          v-else
          x="0"
          y="0"
          :width="imageW"
          :height="imageH"
          :fill="hasBaseMap ? 'transparent' : 'var(--vs-room-fill)'"
        />

        <!--
          没有底图时补房名。

          设计器导入的方案（plan_floorplan.image_url = designer-import://placeholder）
          只有矢量房间数据，没有那张图 —— 之前画出来是「灰底 + 几个白块」，
          客户完全认不出哪间是哪间。有房间框就必须有房名，否则等于没渲染。
          有底图时不画：底图自己带房名，再叠一遍会重影。
        -->
        <g v-if="!hasBaseMap && rooms.length" class="room-names" pointer-events="none">
          <text
            v-for="room in rooms"
            :key="'nm' + room.id"
            :x="roomLabel(room).x"
            :y="roomLabel(room).y"
            :font-size="roomLabel(room).size"
            text-anchor="middle"
            dominant-baseline="central"
            fill="var(--vs-room-name)"
          >
            {{ room.name }}
          </text>
        </g>

        <!--
          色温洗墙：把「这个房间的灯光」铺在地板上

          底图之上、房间轮廓之下。没有它，客户只能看到点位周围一小圈光晕，
          判断不出「这间是暖光还是冷白」—— 而这正是双色调光灯/灯带的价值所在。
        -->
        <g v-if="washedRooms.length" class="room-wash" pointer-events="none">
          <rect
            v-for="w in washedRooms"
            :key="'wash' + w.id"
            :x="w.x"
            :y="w.y"
            :width="w.w"
            :height="w.h"
            :fill="'url(#washGrad' + w.id + ')'"
          />
        </g>

        <!--
          房间光斑：一片光铺满该房间，被房间矩形裁掉

          和上面的「色温洗墙」是两层不同的东西：
            洗墙 = soft-light 改地板的**色调**（暖橙/青白），不改变明暗
            光斑 = 正常叠加的**亮度**，表达「这间被灯照亮了」

          两层配合才像真的：只改色会像贴了滤镜，只加亮会像过曝。
        -->
        <!--
          未点亮的房间压暗。
          为什么不是继续提亮亮着的房间：地板是浅灰，暖色叠上去最多到淡暖灰
          （cfcfcf → e7d7c7），人眼在深色 UI 里根本注意不到。
          把其余房间压暗一层，对比一拉开，客厅自然「亮着」——
          这也是摄影里的做法：让主体亮，不如让背景暗。
          只压暗没灯的房间，亮的那间不加遮罩，家具细节一点不损。
        -->
        <g v-if="showRoomGlow && dimRooms.length" class="room-dim" pointer-events="none">
          <rect
            v-for="d in dimRooms"
            :key="'dim' + d.roomId"
            :x="d.x"
            :y="d.y"
            :width="d.w"
            :height="d.h"
            fill="var(--color-palette-05060c)"
            fill-opacity="0.36"
            rx="8"
          />
        </g>

        <g v-if="showRoomGlow" class="room-glow" pointer-events="none">
          <rect
            v-for="g in roomGlows"
            :key="'glowRect' + g.roomId"
            :x="g.cx - g.r"
            :y="g.cy - g.r"
            :width="g.r * 2"
            :height="g.r * 2"
            :fill="'url(#rgGlow' + g.roomId + ')'"
            :clip-path="'url(#cpGlow' + g.roomId + ')'"
          />
        </g>

        <!--
          每盏灯的光斑：半径由光束角决定（D = 2L·tan(θ/2)），中心强度由光通量决定

          射灯 = 小而亮的一个圆；灯带 = 铺满房间的柔和一片。
          两个灯都调 50% 亮度时，画面差别一眼就看得出 —— 这才是「双色温灯 + 灯带」
          这套搭配真正卖的东西。
        -->
        <!--
          灯光泛光层（两层）

          真实灯具的光不止落在地上那一块 —— 空气里还有一圈散射的雾。
          只有主光斑时，看着像「地上贴了个圆形色块」；加了泛光才有「灯在发光」的感觉。

          两层而不是一层：
            · 宽泛光（stdDeviation 26）：大范围的环境提亮，铺满整个房间
            · 软泛光（stdDeviation 10）：围绕光斑的一圈中等亮度的晕
          滤镜加在 <g> 上，整组只模糊一次，不是每个圆各来一次。
        -->
        <!--
          ★ 已移除 light-bloom 两层

          原因：两层都是 SVG feGaussianBlur，滤镜区域分别放大到 260% / 220%，
          1240×827 的画布实际要模糊 3224×2150 和 2728×1820 —— 合计约 1180 万像素/帧，
          而且 SVG filter 走 CPU 重绘，不进合成层。场景播放时每盏灯变化都触发整块重算，
          表现为「点一下场景，整个画面糊一层框、还卡」。

          不要再用 feGaussianBlur 做大面积泛光：它的成本随「滤镜区域面积」平方增长，
          而且和点位数量无关（加在 <g> 上整组一次）也救不了这个面积。

          替代方案（当前生效）：下面的 light-spot 用的是 radialGradient（sptGrad），
          边缘本身就是渐隐的；配合 DeviceEffect 的 .de-glow（CSS radial-gradient，77px），
          视觉上仍有「灯在发光」的层次，但完全不触发 filter，走 GPU 合成。

          如果以后要更强的大范围环境光，用 CSS 的 radial-gradient 铺在容器上（合成层），
          不要回到 SVG filter。
        -->

        <g class="light-spot" pointer-events="none">
          <circle
            v-for="s in lightSpots"
            :key="'spt' + s.id"
            :cx="s.x"
            :cy="s.y"
            :r="s.r"
            :fill="'url(#sptGrad' + s.id + ')'"
            :clip-path="'url(#cpGlow' + s.roomId + ')'"
          />
        </g>

        <!-- 墙：每段画「侧面 + 顶面」两块。
             侧面高度 = 墙高(米) × 每米像素；俯视模式下高度为 0，自动退化成一条线。
             这就是「同一份数据，斜视有立体感、正面就是 2D 平面图」的实现方式。 -->
        <g v-for="wall in walls" :key="'w' + wall.id">
          <rect
            v-if="wallHeightPx(wall) > 0.5"
            :x="-wallLength(wall) / 2"
            :y="num(wall.thicknessPx || 6) / 2"
            :width="wallLength(wall)"
            :height="wallHeightPx(wall)"
            :fill="shade(wallColor(wall), -0.14)"
            :transform="wallTransform(wall)"
          />
          <rect
            :x="-wallLength(wall) / 2"
            :y="-num(wall.thicknessPx || 6) / 2"
            :width="wallLength(wall)"
            :height="num(wall.thicknessPx || 6)"
            :fill="wallColor(wall)"
            :fill-opacity="wallOpacity(wall)"
            :transform="wallTransform(wall)"
          />
        </g>
      </svg>

      <!-- 设备点：外层定位在原图坐标，内层做「反向旋转」抵消父级倾斜。
           不抵消的话，斜视时圆形会被压成椭圆、文字会跟着躺倒 —— 参考视频里
           标记始终正对镜头，是同一个道理（billboard 技术）。 -->
      <div
        v-for="item in placedItems"
        :key="'p' + item.id"
        class="vpoint"
        :data-id="item.id"
        :class="{ 'is-on': item.deviceVisual?.on, 'is-active': activeId === item.id }"
        :style="pointStyle(item)"
        @click.stop="pick(item)"
      >
        <div class="vpoint-inner" :style="billboardStyle">
          <!--
            状态效果层（灯光晕 / 窗帘遮挡 / 空调气流）。
            没有这一层的话，演示视图只能表达「开/关」：
            客户点「观影模式」，主灯从 100% 降到 20% 画面纹丝不动，等于动画没播。
          -->
          <DeviceEffect v-if="item.deviceVisual" :visual="item.deviceVisual" :boost="iconGlow" />
          <span v-if="iconRefOf(item)" class="vpoint-ico">
            <Icon v-if="iconRefOf(item)!.kind === 'iconify'" :icon="iconRefOf(item)!.value" :size="17" />
            <!-- 上传的真实图标（图片 / 内联 SVG 转成的地址）：原样显示 -->
            <img v-else class="vpoint-img" :src="iconRefOf(item)!.value" alt="" />
          </span>
          <!-- 没绑定设备也画个点：空着会让用户以为产品漏了 -->
          <span v-else class="vpoint-dot" :style="{ background: typeColor(item.pointType) }" />
          <span v-if="item.deviceVisual && item.deviceVisual.available !== false" class="vpoint-badge">
            <Icon :icon="item.deviceVisual.on ? 'mdi:power' : 'mdi:power-off'" :size="9" />
          </span>
        </div>
      </div>
    </div>

    <div v-if="!rooms.length && !walls.length" class="viewer-empty">
      <Icon icon="mdi:floor-plan" :size="40" />
      <p>该楼层暂无户型数据</p>
      <p class="sub">切换到其他楼层看看，或联系设计师补充这一层的户型</p>
    </div>

    <!-- 矢量渲染说明：客户知道「这是按房间数据画的」，不会以为是图没加载出来 -->
    <div v-if="!hasBaseMap && rooms.length" class="stage-note">
      该方案没有平面底图，已按房间数据渲染
    </div>
  </div>
</template>

<script setup lang="ts">
import { PALETTE } from '@/styles/palette'

/**
 * 房间级光效（未亮房间压暗 + 亮房间提亮）—— 默认关闭
 *
 * 为什么要关：这两层合起来会把整个户型铺满一层颜色，
 * 用户看到的不是「这间亮了」，而是「整张图糊了一层框」——
 * 七间房同时点亮时，房间边界和家具细节都被压掉，像贴了个滤镜。
 *
 * 关掉后只有点位本身发光（DeviceEffect 的 .de-glow，77px radial-gradient），
 * 语义从「整屋泛光」变成「这盏灯亮着」，反而更清楚哪盏灯在动。
 *
 * 要恢复旧观感：改成 true 即可 —— 两层都是纯 SVG 渐变，不涉及 feGaussianBlur，开回来不会卡。
 */
const showRoomGlow = false
/**
 * 户型演示舞台（只读展示 + 就地控制）
 *
 * 和设计器的区别：设计器是「画」的工具（吸附、草稿、属性面板），
 * 这里是「给客户看」的工具 —— 视角可切、点设备就控、界面干净。
 *
 * 为什么不用 three.js 做「3D」：
 *   参考效果的本质是**等轴测视角**，不是真三维。用 CSS 3D 变换（perspective + rotateX + rotateZ）
 *   倾斜同一套 SVG，就能得到一样的观感，而且：
 *     · 零新依赖，包体不涨
 *     · 同一份数据俯视时就是标准 2D 平面图，切回斜视不用重建场景
 *     · 过渡是一条 CSS transition，天然平滑
 *   真 3D 引擎（three.js）要重做材质/相机/拾取，收益只在「转圈看」，不属于本轮目标。
 *
 * 墙的立体感：每段墙画「顶面 + 侧面」两块，侧面高度 = 墙高(米) × 每米像素。
 * 俯视时高度为 0，侧面自动消失 —— 这就是「斜视和正面是同一份几何」的证明。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { DesignerFloorplan, DesignerItem, DesignerRoom, DesignerWall } from '@/api/saas/plan/designer'
import { pointTypeMeta } from '../designer/constants'
import { usePointIconMap, type IconRef } from '../designer/usePointIconMap'
import { matchProductIcon } from './productIcons'
import DeviceEffect from './DeviceEffect.vue'
import { computeSpot, resolveOptics } from './lightOptics'
import { detectContentBounds, padBounds, type ContentBounds } from './imageBounds'

const props = withDefaults(defineProps<{
  floorplan: DesignerFloorplan | null
  rooms: DesignerRoom[]
  items: DesignerItem[]
  walls: DesignerWall[]
  /** top = 正面俯视（2D） / iso = 等轴测斜视 */
  viewMode: 'top' | 'iso'
  activeId: any
  /**
   * 底图不透明度
   *
   * 分享页给客户看 → 1（就是他家户型，越清楚越好）
   * 设计器画图 → 0.35 左右（压淡，别跟房间轮廓、点位抢视线）
   */
  baseMapOpacity?: number
  /**
   * 底图地址覆盖
   *
   * 传了就用它（方案的装修渲染图），没传退回 floorplan.imageUrl（线稿）。
   * 画布本身不关心是哪张图 —— 房间填充、墙体、点位都按同一套坐标叠在上面，
   * 而渲染图和线稿是同一张图生成的，坐标完全一致。
   */
  baseMapUrl?: string
  /**
   * 底图暗度 0~0.75：只在 <image> 之上铺一层半透明深色 rect 压暗白底图纸，
   * 让暖色光晕和点位在浅色户型图上重新有对比度。0 = 不压暗。
   * 只作用于底图，墙体 / 房间 / 点位 / 光晕全部保持原亮度。
   */
  floorplanDim?: number
  /**
   * 点位图标亮度 / 发光 0~1：驱动圆底、图标色、外圈光与 drop-shadow 一组 CSS 变量，
   * 以及 DeviceEffect 光晕的增强系数。0 = 原白底灰图标，1 = 深色玻璃底 + 亮图标 + 发光。
   */
  iconGlow?: number
  /**
   * 舞台底色
   *
   * 由页面按当前主题传进来（演示页的三档视角共用同一底色），
   * 组件自己不硬编码主题色板 —— 否则平面图 / 斜视 / 3D 会各是一个底色。
   */
  stageBg?: string
  /** 深色底色（夜景主题）：空态、房名等文字要反过来配色 */
  stageDark?: boolean
}>(), { baseMapOpacity: 1, floorplanDim: 0.55, iconGlow: 0.70, stageDark: false })
/* 上面只是组件被独立使用时的兜底；实际页面的最佳预设统一由 useDemoVisual.BEST_PRESET 传入 */
const emit = defineEmits<{
  (e: 'pick', item: DesignerItem): void
}>()

const { resolve: resolveIcon } = usePointIconMap()

const num = (v: any) => (v == null || v === '' ? 0 : Number(v))

const viewportRef = ref<HTMLElement>()
const stageInnerRef = ref<HTMLElement>()
const fitScale = ref(0.5)
/** 斜视档的垂直补偿：透视把近端放大后，包围盒中心不在元素中心，靠它把图摆回可用区域中央 */
const shiftY = ref(0)

/**
 * 底图地址是不是「真能加载的图」
 *
 * <p>设计器导入的方案会把 `image_url` 写成 `designer-import://placeholder` ——
 * 那不是一个地址，只是一句「底图由矢量数据渲染」的标记。拿它去 new Image()
 * 或者塞进 <image href> 只会得到一条 CORS / ERR_UNKNOWN_URL_SCHEME 报错，
 * 然后整块画布退回灰底兜底 —— 客户看到的就是「灰底 + 几个白块」。
 *
 * <p>所以假地址一律当「没有底图」，直接走房间矢量渲染那条路。
 */
const isLoadableUrl = (url?: string | null): boolean => {
  const u = String(url || '').trim()
  if (!u) {
    return false
  }
  if (/^(https?:)?\/\//i.test(u)) {
    return true
  }
  if (/^(data|blob):/i.test(u)) {
    return true
  }
  // 带协议头但不在白名单里（designer-import://、file://…）：不是能加载的图
  return !/^[a-z][a-z0-9+.-]*:/i.test(u)
}

/**
 * 有没有可显示的底图。
 *
 * 历史方案的 imageUrl 可能指向已被清理的附件；SVG <image> 加载失败时 Chrome 会在
 * 画布左上角渲染一个破图图标，客户演示时很扎眼。先用 Image 探测一次 URL，
 * 失败就干脆不画底图（点位、房间轮廓照常显示），不依赖 SVG image 的 error 事件。
 *
 * 假地址（designer-import://placeholder 这类）在探测之前就判掉：它连探测都会报错。
 */
const baseMapSrc = computed(() => {
  const raw = props.baseMapUrl || props.floorplan?.imageUrl || ''
  return isLoadableUrl(raw) ? raw : ''
})
const baseMapBroken = ref(false)
watch(baseMapSrc, (url) => {
  baseMapBroken.value = false
  if (!url) return
  const probe = new Image()
  probe.src = url
  // decode() 对损坏/截断的 data URL 会 reject，比 onerror 可靠（onerror 对某些 data URL 不触发）
  probe.decode().catch(() => { baseMapBroken.value = true })
}, { immediate: true })
const hasBaseMap = computed(() => !!baseMapSrc.value && !baseMapBroken.value)

const imageW = computed(() => Number(props.floorplan?.imageWidth) || 1200)
const imageH = computed(() => Number(props.floorplan?.imageHeight) || 800)

/**
 * 绘图可见范围：所有房间的外包围盒 + 4% 留边
 *
 * <p><b>为什么必须裁</b>：效果图（客户上传/生成的渲染图）四周自带一圈纯色留白，
 * 实测 palette-b6b7b7 中灰。那圈灰是**图片内容**，不是页面背景 ——
 * 只要它还在，无论画布怎么调色、边缘怎么羽化，客户看到的永远是「一块灰底方纸」。
 * 之前试过把画布调成同色、试过径向淡出、试过圆角羽化，都没真正去掉那一圈。
 *
 * <p>裁掉留白后，显示范围就是户型本身：
 * 画布 = 页面背景，图纸直接长在背景上，没有"纸"这个东西。
 *
 * <p>坐标系统不动（viewBox 只是原图坐标的子集），所以点位、光斑、墙段全都不用改。
 */
/**
 * 图片像素检测出来的内容范围
 *
 * <p>房间框只能覆盖「登记成房间」的区域，阳台/外廊/设备平台都在框外 ——
 * 拿它裁会切内容（客户反馈「平面图显示不完整」）。所以直接用底图自己的像素找内容边界。
 */
const detectedBox = ref<ContentBounds | null>(null)

/** 所有房间的外包围盒（没有房间数据时返回 null） */
const roomUnionBox = () => {
  const rooms = props.rooms || []
  let x1 = Infinity
  let y1 = Infinity
  let x2 = -Infinity
  let y2 = -Infinity
  for (const r of rooms) {
    const rx = num((r as any).rectX)
    const ry = num((r as any).rectY)
    const rw = num((r as any).rectW)
    const rh = num((r as any).rectH)
    if (rw <= 0 || rh <= 0) {
      continue
    }
    x1 = Math.min(x1, rx)
    y1 = Math.min(y1, ry)
    x2 = Math.max(x2, rx + rw)
    y2 = Math.max(y2, ry + rh)
  }
  if (!Number.isFinite(x1) || x2 <= x1 || y2 <= y1) {
    return null
  }
  const pad = Math.max(x2 - x1, y2 - y1) * 0.006
  return { x: x1 - pad, y: y1 - pad, w: x2 - x1 + pad * 2, h: y2 - y1 + pad * 2 }
}

/**
 * 门店手动设的裁剪范围（优先于自动检测）
 *
 * <p>自动检测（按饱和度 + 亮度识别建筑）在大多数图上够用，
 * 但浅色地板、带阴影的渲染图、边缘发灰的扫描件会留边或切多 ——
 * 设计器里填了这四个数就按填的裁，留空仍走自动检测。
 */
const manualCrop = computed(() => {
  const fp: any = props.floorplan
  const w = Number(fp?.cropW)
  const h = Number(fp?.cropH)
  if (!Number.isFinite(w) || !Number.isFinite(h) || w <= 0 || h <= 0) {
    return null
  }
  const x = Number(fp?.cropX) || 0
  const y = Number(fp?.cropY) || 0
  return { x, y, w, h, bg: 'manual' }
})

const cropBox = computed(() => {
  // 手动优先：门店已经量好了，不要再让自动检测去猜
  if (manualCrop.value) {
    return manualCrop.value
  }
  const roomBox = roomUnionBox()
  if (detectedBox.value) {
    const d = padBounds(detectedBox.value, 0.012)
    /*
     * 和房间包围盒取并集。
     *
     * 纯靠像素检测有一种风险：浅色地板 / 纯灰地板的房间会被判成背景切掉。
     * 房间数据是「确定有东西」的地方，取并集兜底 —— 检测多出来的部分保留（阳台、外廊），
     * 房间数据保证的部分也不会丢。
     */
    if (!roomBox) {
      return d
    }
    const x = Math.min(d.x, roomBox.x)
    const y = Math.min(d.y, roomBox.y)
    const x2 = Math.max(d.x + d.w, roomBox.x + roomBox.w)
    const y2 = Math.max(d.y + d.h, roomBox.y + roomBox.h)
    return { x, y, w: x2 - x, h: y2 - y, bg: d.bg }
  }
  const rooms = props.rooms || []
  let x1 = Infinity
  let y1 = Infinity
  let x2 = -Infinity
  let y2 = -Infinity
  for (const r of rooms) {
    const rx = num((r as any).rectX)
    const ry = num((r as any).rectY)
    const rw = num((r as any).rectW)
    const rh = num((r as any).rectH)
    if (rw <= 0 || rh <= 0) {
      continue
    }
    x1 = Math.min(x1, rx)
    y1 = Math.min(y1, ry)
    x2 = Math.max(x2, rx + rw)
    y2 = Math.max(y2, ry + rh)
  }
  if (!Number.isFinite(x1) || x2 <= x1 || y2 <= y1) {
    return null
  }
  /*
   * 外扩 1.5%：只够盖住墙体厚度（约短边 1/80 ≈ 1.2%），再多就会把效果图自带的留白露出来。
   * 试过 4%，四周还剩一圈灰边 —— 那圈不是页面背景，是图片里的留白。
   */
  const pad = Math.max(x2 - x1, y2 - y1) * 0.006
  return { x: x1 - pad, y: y1 - pad, w: x2 - x1 + pad * 2, h: y2 - y1 + pad * 2 }
})

/** 实际要显示的范围（没有房间数据时退回整张图） */
const viewBoxStr = computed(() => {
  const c = cropBox.value
  return c ? `${c.x} ${c.y} ${c.w} ${c.h}` : `0 0 ${imageW.value} ${imageH.value}`
})

/** 显示范围的像素尺寸（fit 用它算缩放，不能用整图尺寸） */
const viewW = computed(() => cropBox.value?.w || imageW.value)
const viewH = computed(() => cropBox.value?.h || imageH.value)

/**
 * 楼层净高（米）
 *
 * <p>光斑直径 = 2 × 层高 × tan(光束角/2)。老房 2.4~2.6m、平层 2.8~2.9m、别墅 3.2m+，
 * 层高差 0.4m 光斑就差 15~30%。楼层没填按 2.8 兜底 —— 这也是改造前写死的值，
 * 存量方案的光效不会因为升级突然变样。
 */
const ceilingHeightM = computed(() => {
  const v = Number(props.floorplan?.ceilingHeight)
  return Number.isFinite(v) && v >= 1.5 && v <= 6 ? v : 2.8
})

/** 每米多少像素：没标比例尺就按 60 兜底（1.3m 墙约 78px 视觉高度） */
const pxPerMeter = computed(() => {
  const v = Number(props.floorplan?.scaleRatio)
  return Number.isFinite(v) && v > 0 ? v : 60
})

/**
 * 灯的发光强度 0~1（与 designer/deviceVisual 的 lightIntensity 同口径）
 *
 * <p>这里**内联实现而不是 import**：跨目录引一次之后，只要解析出任何问题，
 * 这个 computed 就会抛错 —— 而 computed 抛错会让整棵 ViewerStage 组件被卸载，
 * 表现是「舞台整块空白、控制台不报错」。演示页最核心的就是这块画布，
 * 不值得为了省 6 行代码把它的存活绑在一条 import 上。
 */
const glowIntensity = (visual: any): number => {
  if (!visual || !visual.on || visual.available === false) {
    return 0
  }
  const pct = visual.brightnessPct
  if (pct === undefined || pct === null) {
    // 不支持调光的灯：开了就是满亮
    return 1
  }
  return Math.max(0.12, Math.sqrt(Math.max(0, Math.min(100, pct)) / 100))
}

/**
 * 环境亮度：整张户型图跟着「亮灯情况」一起明暗 —— **只做极轻微的呼吸**（收紧）
 *
 * <p><b>为什么从 0.45 改成 0.88</b>：原来「全灭 → 0.45，深色主题再 ×0.5 = 0.225」，
 * 七间房关灯时整张户型图暗到几乎看不见 —— 用户截图里的表现就是
 * 「整个画面变成一大块黑底，只剩几个白点」，原话「一定要有这个大背景框才能变黑吗？别人不是这样的」。
 *
 * <p>问题在于**用整图压暗来表达"灯灭了"**：户型图是客户要看的**平面图**，
 * 亮度变化一旦超过 ~15%，家具和墙体就开始看不清，语义从「灯的状态」变成了「页面坏了一层蒙版」。
 *
 * <p>正确做法（也是同类产品普遍做法）：**底图亮度恒定，灯的亮灭只体现在点位光晕上**。
 * 点位有 `.de-glow`（77px radial-gradient），亮/灭肉眼一眼能分辨，不需要把整张图拖黑。
 *
 * <p>这里保留 0.88~1.0 的极小区间，只是为了「全屋关闭」和「全开」之间还有一丝氛围差异，
 * 人眼在这个幅度内不会觉得"蒙了一层"。
 */
const ambientBrightness = computed(() => {
  const lights = (props.items || []).filter((it: any) => it.deviceVisual?.domain === 'light')
  if (!lights.length) {
    return 1
  }
  const onLights = lights.filter((it: any) => it.deviceVisual?.on)
  if (!onLights.length) {
    return 0.88
  }
  const avg = onLights.reduce((sum: number, it: any) => sum + glowIntensity(it.deviceVisual), 0) / onLights.length
  const ratio = onLights.length / lights.length
  // 0.88 起步、最多到 1.0 —— 区间收窄到 12%，只够表达「有点不一样」，不足以"糊掉图纸"
  return Math.min(1.0, 0.88 + 0.12 * avg * Math.sqrt(ratio))
})

/**
 * 房间色温洗墙：把该房间灯光的颜色铺在地板上
 *
 * <p><b>为什么需要</b>：光晕只是点位周围一小圈，客户看不出「这个房间是暖光还是冷白」。
 * 真实灯光设计软件都是给整个空间染色 —— 暖光房间地板泛橙、冷白房间泛青，
 * 客户一眼就能分辨「温馨」和「明亮」的差别。
 *
 * <p><b>感知驱动，不是物理驱动</b>（刻意如此）：
 * 物理色温 4000K 的 RGB 是 (255,206,166)，看起来还是暖白；6000K 是 (255,246,237)，
 * 几乎就是白色 —— 直接拿物理颜色染色，客户根本分不出冷暖和中性。
 * 所以这里以 4000K 为中性基准：低于叠暖色、高于叠冷色、接近则几乎不染色。
 * 演示要的是「看得出区别」，不是「色度学精确」。
 *
 * <p>冷色透明度比暖色低（0.30 vs 0.42）：蓝色大面积铺开会显得画面脏，
 * 而且暖光在生活场景里本来就更常见、更该被强调。
 */
const ROOM_NEUTRAL_K = 4000

const washedRooms = computed(() => {
  const rooms = props.rooms || []
  const items = props.items || []
  if (!rooms.length || !items.length) {
    return []
  }
  // 先按房间把「亮着的灯」分好组：6 个房间 × 14 个点位不该算 84 次
  const byRoom = new Map<string, any[]>()
  for (const it of items) {
    const v = (it as any).deviceVisual
    if (!v || v.domain !== 'light' || !v.on) {
      continue
    }
    const key = String((it as any).roomId)
    const list = byRoom.get(key)
    if (list) {
      list.push(it)
    } else {
      byRoom.set(key, [it])
    }
  }
  if (!byRoom.size) {
    return []
  }

  const out: { id: any; x: number; y: number; w: number; h: number; color: string; alpha: number }[] = []
  for (const room of rooms) {
    const lights = byRoom.get(String(room.id))
    if (!lights || !lights.length) {
      continue
    }
    let weightedK = 0
    let weight = 0
    for (const it of lights) {
      const v = (it as any).deviceVisual
      const w = glowIntensity(v)
      if (w <= 0) {
        continue
      }
      // 没报色温的灯按 3000K 算（暖白，最常见）
      weightedK += (Number(v.colorTempK) || 3000) * w
      weight += w
    }
    if (weight <= 0) {
      continue
    }
    const kelvin = weightedK / weight
    /*
     * 染色浓度主要由「色温偏离中性多少」决定，亮度只做 0.6~1.0 的轻微调制。
     *
     * 一开始用 `weight / 3` 做强度，结果观影场景（只有一盏灯带 23% 亮度）
     * 算出来的 alpha 是 0.06 —— 肉眼完全看不见，等于没做。
     * 真实观感是：**色温偏得越远，整个空间越"被染上颜色"**，
     * 亮度影响的是「亮不亮」，不是「什么颜色」。所以主因换成色温。
     */
    const strength = 0.6 + 0.4 * Math.min(1, weight / 2)
    /*
     * alpha 在 soft-light 下要更高才有效（这个混合模式本身衰减大）。
     *
     * 之前用普通叠加 alpha 0.28，视觉上是「蒙了一层橙纱」—— 沙发、茶几的
     * 轮廓全被糊掉，客户反而看不清布局。soft-light 只改色不改明暗，
     * 纹理和家具都留着，这才是「灯光洒在地板上」而不是「贴了张色纸」。
     */
    let color: string
    let alpha: number
    if (kelvin < ROOM_NEUTRAL_K) {
      color = 'rgb(255,150,60)'
      alpha = 0.72 * Math.min(1, (ROOM_NEUTRAL_K - kelvin) / 1500) * strength
    } else {
      // 冷色用更青一档的蓝：rgb(130,185,255) 在 soft-light 下几乎看不出来，
      // 客户会说「明亮和温馨差不多，就是亮一点」—— 那就体现不出双色温的价值
      color = 'rgb(118,178,255)'
      alpha = 0.7 * Math.min(1, (kelvin - ROOM_NEUTRAL_K) / 2000) * strength
    }
    if (alpha < 0.02) {
      continue
    }
    /*
     * 洗墙上限 0.34（P1-7）。
     *
     * 实测原始值 0.379~0.624，再乘 .room-wash 的 opacity 后仍有 0.27~0.44；
     * 「观影」场景里客厅同时叠 3 个光斑 + 2 层洗墙，整块地板变成橘雾，家具纹理不可辨。
     * 洗墙的职责只是「这间是暖光还是冷白」，不是给地板刷漆 —— 封到 0.34。
     */
    alpha = Math.min(0.34, alpha)
    out.push({
      id: room.id,
      x: num(room.rectX),
      y: num(room.rectY),
      w: num(room.rectW),
      h: num(room.rectH),
      color,
      alpha
    })
  }
  return out
})

/**
 * 房间级光斑：一个房间一片光，**被房间矩形裁掉**，天然不穿墙
 *
 * <p><b>为什么不用「每个点位一圈光晕」做主要照明</b>：
 * 点在墙边时，那圈光晕有一半照到隔壁房间去了 —— 物理上不可能，
 * 客户一看就觉得「假」。真实场景是光在房间内漫射、被墙挡住。
 *
 * <p>所以照明改成**按房间算一片光**：
 * 中心 = 该房间亮灯的加权位置，半径 = 覆盖到房间边角，颜色 = 加权色温。
 * 渲染时套一个 `clipPath`（房间矩形），出了房间就看不见 —— 这就是「透明墙体」。
 *
 * <p>点位上的小光晕保留（那是「这盏灯亮着」的标记），但收得很小，不会跨墙。
 */
/**
 * 色温 → 灯光颜色（几档预设）
 *
 * <p>内联而不是从 designer/deviceVisual 引 `colorTempToRgb`：
 * 跨目录 import 一旦解析出问题，computed 抛错会让整棵 ViewerStage 被卸载，
 * 表现是「舞台空白、控制台不报错」。这个坑踩过一次，不再踩。
 *
 * <p>用档位而不是连续计算：灯光颜色本来就分「暖黄 / 暖白 / 中性 / 冷白」四档，
 * 连续色在屏幕上根本分不出来，档位反而更稳定。
 */
const lightColorOf = (kelvin: number): string => {
  if (kelvin < 3000) {
    return PALETTE['ffb066']
  }
  if (kelvin < 3800) {
    return PALETTE['ffcf9e']
  }
  if (kelvin < 4500) {
    return PALETTE['ffe8d0']
  }
  return PALETTE['e6f2ff']
}

const roomGlows = computed(() => {
  const rooms = props.rooms || []
  const items = props.items || []
  if (!rooms.length || !items.length) {
    return []
  }
  const byRoom = new Map<string, any[]>()
  for (const it of items) {
    const v = (it as any).deviceVisual
    if (!v || v.domain !== 'light' || !v.on) {
      continue
    }
    const key = String((it as any).roomId)
    const list = byRoom.get(key)
    if (list) {
      list.push(it)
    } else {
      byRoom.set(key, [it])
    }
  }

  const out: {
    roomId: any
    cx: number
    cy: number
    r: number
    color: string
    strength: number
    clipX: number
    clipY: number
    clipW: number
    clipH: number
  }[] = []

  for (const room of rooms) {
    const lights = byRoom.get(String(room.id))
    if (!lights || !lights.length) {
      continue
    }
    let sumW = 0
    let sumX = 0
    let sumY = 0
    let sumK = 0
    for (const it of lights) {
      const v = (it as any).deviceVisual
      const w = glowIntensity(v)
      if (w <= 0) {
        continue
      }
      sumW += w
      sumX += num((it as any).posX) * w
      sumY += num((it as any).posY) * w
      sumK += (Number(v.colorTempK) || 3000) * w
    }
    if (sumW <= 0) {
      continue
    }
    /*
     * 中心用**房间几何中心**，不是灯的加权位置。
     *
     * 第一版按灯的位置加权，结果「观影」时灯带在客厅右侧，光斑整个偏到右下角，
     * 客厅左半边还是暗的 —— 客户会说「我开了灯怎么还有一半黑」。
     * 真实场景里光是会在房间里多次反射铺满的，房间开了灯就是整间亮。
     * 灯的加权位置只用来算**色温**（哪盏灯更亮，颜色听谁的），不决定光落在哪。
     */
    const roomW = num(room.rectW)
    const roomH = num(room.rectH)
    const cx = num(room.rectX) + roomW / 2
    const cy = num(room.rectY) + roomH / 2
    const kelvin = sumK / sumW
    // 半径取长边的一半多一点：铺满整个房间，边界交给 clipPath 裁
    // 0.86：0.72 时房间四角还留一圈灰底，客户会觉得「灯只照到中间」
    const r = Math.max(roomW, roomH) * 0.86
    out.push({
      roomId: room.id,
      cx,
      cy,
      r,
      color: lightColorOf(kelvin),
      // 亮度决定光的强弱；一盏 20% 的灯不该把整间照亮
      /*
       * 上限 0.62：试过 0.92，全屋满亮的「明亮」场景直接过曝 ——
       * 冷白光本身接近白色，再叠上去就只剩一片白，家具全看不见。
       * 房间光斑的职责是「让人看出这间亮着」，不是把地板刷白。
       */
      // normal 混合下就是这个不透明度：0.42 能看到「整间亮着」，又不糊住沙发和床的细节。
      strength: Math.min(0.62, 0.42 + sumW * 0.28),
      clipX: num(room.rectX),
      clipY: num(room.rectY),
      clipW: roomW,
      clipH: roomH
    })
  }
  return out
})

/**
 * 每盏灯的光斑（按光束角算，不是拍脑袋定的半径）
 *
 * <p>射灯（24°/650lm）在 2.8m 层高下光斑直径 1.19m，图纸上约 50px 半径 —— 又小又亮；
 * 灯带（120°/1000lm/m）直径 9.7m，直接铺满房间 —— 大而柔。
 * 这不是美术调参，是 D = 2·L·tan(θ/2) 算出来的。
 *
 * <p>光斑被所在房间的矩形裁掉（`cpGlow*`），所以不会穿墙。
 */

/**
 * 未点亮的房间矩形（用来压暗）。
 *
 * 只在「有房间亮着」时才算 —— 一个场景都没播时整张图保持原亮度，
 * 否则客户打开演示页第一眼看到的是全屋压暗，像没通电。
 */
const dimRooms = computed(() => {
  const rooms = props.rooms || []
  if (!rooms.length) {
    return []
  }
  const lit = new Set(roomGlows.value.map((g) => String(g.roomId)))
  if (!lit.size) {
    return []
  }
  return rooms
    .filter((r: any) => !lit.has(String(r.id)))
    .map((r: any) => ({
      roomId: r.id,
      x: num(r.rectX),
      y: num(r.rectY),
      w: num(r.rectW),
      h: num(r.rectH)
    }))
    .filter((d) => d.w > 0 && d.h > 0)
})

const lightSpots = computed(() => {
  const items = props.items || []
  const scale = Number((props.floorplan as any)?.scaleRatio) || 40
  const out: {
    id: string
    roomId: any
    x: number
    y: number
    r: number
    color: string
    alpha: number
    falloff: number
    opticsLabel: string
  }[] = []
  for (const it of items) {
    const v = (it as any).deviceVisual
    if (!v || v.domain !== 'light' || !v.on) {
      continue
    }
    const optics = resolveOptics((it as any).iconKey, (it as any).productName)
    const spot = computeSpot(optics, v.brightnessPct, scale, ceilingHeightM.value)
    /*
     * 半径硬上限 220px（P1-7）。
     *
     * 按 D = 2L·tan(θ/2) 算，灯带（120°）在 2.8m 层高、40px/m 下半径是 577px ——
     * 直径 896px，占 1920 画布的 47%。客厅一屏叠 3 个这样的光斑，再加两层洗墙，
     * 覆盖率接近 70%，地毯和茶几的纹理全被糊掉，单盏灯反而看不出亮。
     *
     * 物理上没错，但灯带的形状本来就是**长条矩形**，用圆去近似它必然铺掉半个房间。
     * 二期应该按 posX/posY + 长度画矩形光带（见 uiux 报告 P1-7），
     * 这一版先用硬上限收住，避免一个灯带毁掉整张图。
     */
    const r = Math.min(spot.radiusPx, 220)
    out.push({
      id: String((it as any).id),
      roomId: (it as any).roomId,
      x: num((it as any).posX),
      y: num((it as any).posY),
      r,
      color: lightColorOf(Number(v.colorTempK) || 3000),
      alpha: spot.centerAlpha,
      falloff: spot.falloff,
      opticsLabel: optics.label
    })
  }
  return out
})

/** 只压暗户型图（底图 + 房间填充 + 墙体），点位图标在 svg 外层，不受影响，始终可读 */
const stageFilterStyle = computed(() => ({
  /*
   * 用 CSS 变量而不是直接写 filter：
   * inline 的 filter 会盖掉样式表里的规则，深色主题就没办法再压一档了。
   * 走变量之后，浅色 `brightness(var(--ambient))`、深色 `brightness(calc(var(--ambient) * 0.86))`
   * 两套规则共用同一个环境亮度值。
   */
  '--ambient': ambientBrightness.value.toFixed(3),
  transition: 'filter 600ms ease-out'
}))

/** 线性插值 + 夹取：图标亮度相关的 CSS 变量全部走这里，避免 if 硬切造成亮度跳变 */
const clampGlow = (v: number) => (Number.isFinite(v) ? Math.min(1, Math.max(0, v)) : 0)
const lerp = (a: number, b: number, t: number) => a + (b - a) * t

/**
 * 点位视觉变量：由 iconGlow 插值出一组 CSS 自定义属性，注入到 .viewer-viewport。
 *
 * glow=0 → 现有白底 + 中灰图标 + 无外圈光；
 * glow=1 → 深色玻璃底 + 近白图标 + 暖色外圈光 / drop-shadow。
 * 全程线性插值，没有阈值切换，拖动滑块时是连续过渡。
 */
const vpointVars = computed(() => {
  const g = clampGlow(props.iconGlow)
  // 圆底：白 (255,255,255,0.96) → 深色玻璃 (20,23,33,0.92)
  const bg = `rgba(${Math.round(lerp(255, 20, g))}, ${Math.round(lerp(255, 23, g))}, ${Math.round(lerp(255, 33, g))}, ${lerp(0.96, 0.92, g).toFixed(3)})`
  // 图标色：palette-4b5563 (75,85,99) → palette-f8fafc (248,250,252)
  const fg = `rgb(${Math.round(lerp(75, 248, g))}, ${Math.round(lerp(85, 250, g))}, ${Math.round(lerp(99, 252, g))})`
  // 外圈光：强度 0 → rgba(255,214,140,0.55)，基础投影常驻
  const ring = `0 0 0 ${lerp(0, 3, g).toFixed(2)}px rgba(255, 214, 140, ${lerp(0, 0.55, g).toFixed(3)}), 0 2px 8px rgb(28 27 46 / 12%)`
  // 图标 drop-shadow：0 → 0 0 6px rgba(255,210,130,.9)
  const shadow = `drop-shadow(0 0 ${lerp(0, 6, g).toFixed(2)}px rgba(255, 210, 130, ${lerp(0, 0.9, g).toFixed(3)}))`
  return {
    '--vpoint-bg': bg,
    '--vpoint-fg': fg,
    '--vpoint-ring': ring,
    '--vpoint-shadow': shadow
  }
})

/**
 * 舞台底色 + 点位视觉变量
 *
 * <p>底色由页面按主题传入（见 props.stageBg）：演示页的平面图 / 斜视 / 3D 三档
 * 必须同一个底色。之前斜视档被页面单独写死成 palette-0d1119，同主题下三档三种底色，
 * 切一次视角就闪一下。
 */
const viewportStyle = computed(() => ({
  ...vpointVars.value,
  ...(props.stageBg ? { background: props.stageBg } : {})
}))


/** 缩放系数：让整张图完整落在画布内（留边），斜视时额外留一些给高度投影 */
const scale = computed(() => fitScale.value)

/*
 * 容器尺寸必须和 svg 的显示范围一致（viewW × viewH），不能用整图尺寸。
 *
 * svg 现在只显示裁剪后的范围，而点位是 HTML 元素、按 px 绝对定位在这个容器里。
 * 容器还是 1536×1024 而 svg 只有 970×990 时，两个坐标系从左上角开始各算各的 ——
 * 实测右侧的点位直接跑到图纸外面去了。
 */
/**
 * 点位定位：原图坐标 → 裁剪后的容器坐标
 *
 * <p>posX/posY 是原图像素坐标，容器现在是裁剪矩形（可能从 x=282, y=14 开始），
 * 所以要减掉裁剪原点。不减的话所有点位整体偏移，越靠右下偏得越多。
 */
const pointStyle = (item: any) => {
  const c = cropBox.value
  const ox = c ? c.x : 0
  const oy = c ? c.y : 0
  return {
    left: (num(item.posX) - ox) + 'px',
    top: (num(item.posY) - oy) + 'px'
  }
}

const stageStyle = computed(() => ({
  width: viewW.value + 'px',
  height: viewH.value + 'px',
  /*
   * translateY 在最外层：它作用在「投影后的屏幕坐标」上，
   * 用来把透视放大的近端补偿回去（见 fit）。俯视时恒为 0。
   */
  transform: `translateY(${shiftY.value.toFixed(2)}px) scale(${scale.value}) rotateX(${props.viewMode === 'iso' ? 52 : 0}deg) rotateZ(${props.viewMode === 'iso' ? -38 : 0}deg)`
}))

/**
 * 设备点反向变换：两件事一起做
 *   ① 抵消父级的 rotateZ/rotateX → 圆形不被压成椭圆、图标始终正对镜头（billboard）
 *   ② 乘以 1/scale → 屏幕上恒定 30px。不补偿的话缩到 0.64 时只剩 19px，
 *      斜视下图标几乎看不清（实测截图就是这个观感）
 */
const billboardStyle = computed(() => {
  const inv = 1 / Math.max(0.2, fitScale.value)
  const base = `scale(${inv})`
  return {
    transform: props.viewMode === 'iso' ? `rotateZ(38deg) rotateX(-52deg) ${base}` : base
  }
})

const placedItems = computed(() => props.items.filter((it) => it.posX != null && it.posY != null))

/** 地板色：走 CSS 变量（浅色/夜景两套），不在这里写死 —— 房名与描边也共用同一套 */
const polygonOf = (room: DesignerRoom) =>
  (room.polygon || []).map((p) => `${num(p.x)},${num(p.y)}`).join(' ')

/**
 * 房名位置与字号
 *
 * <p>矩形房间取矩形中心；多边形房间取顶点包围盒中心（够用，房名不需要精确质心）。
 * 字号按房间短边取，小卫生间不会顶满、大客厅也不会小到看不见。
 */
const roomLabel = (room: DesignerRoom) => {
  let x1 = Infinity
  let y1 = Infinity
  let x2 = -Infinity
  let y2 = -Infinity
  if (room.shapeType === 2 && room.polygon?.length) {
    for (const p of room.polygon) {
      x1 = Math.min(x1, num(p.x))
      y1 = Math.min(y1, num(p.y))
      x2 = Math.max(x2, num(p.x))
      y2 = Math.max(y2, num(p.y))
    }
  } else {
    x1 = num(room.rectX)
    y1 = num(room.rectY)
    x2 = x1 + num(room.rectW)
    y2 = y1 + num(room.rectH)
  }
  if (!Number.isFinite(x1) || x2 <= x1 || y2 <= y1) {
    return { x: 0, y: 0, size: 18 }
  }
  const short = Math.min(x2 - x1, y2 - y1)
  return {
    x: (x1 + x2) / 2,
    y: (y1 + y2) / 2,
    /* 16~34：小卫生间也读得清，大客厅不会压住墙线 */
    size: Math.max(16, Math.min(34, short * 0.14))
  }
}

const wallLength = (w: DesignerWall) => Math.max(1, Math.hypot(num(w.x2) - num(w.x1), num(w.y2) - num(w.y1)))

/** 墙的摆放：平移到中点，再按方向角旋转。rect 以自身中心为原点，所以先 translate 再 rotate */
const wallTransform = (w: DesignerWall) => {
  const cx = (num(w.x1) + num(w.x2)) / 2
  const cy = (num(w.y1) + num(w.y2)) / 2
  const deg = (Math.atan2(num(w.y2) - num(w.y1), num(w.x2) - num(w.x1)) * 180) / Math.PI
  return `translate(${cx} ${cy}) rotate(${deg})`
}

/** 侧面高度：俯视时归零，斜视时按真实墙高换算 */
const wallHeightPx = (w: DesignerWall) => {
  if (props.viewMode !== 'iso') {
    return 0
  }
  const h = Number(w.heightM)
  return (Number.isFinite(h) && h > 0 ? h : 1.3) * pxPerMeter.value
}

const WALL_COLORS: Record<string, string> = {
  // 比设计器里的暖灰再亮一档：这里是「展示」，墙面要干净，靠明暗区分顶面/侧面
  drywall: PALETTE['e6e8f0'],
  brick: PALETTE['d9b8a5'],
  concrete: PALETTE['dcdde6'],
  rc: PALETTE['cfd1dd'],
  glass: PALETTE['cfe0f2'],
  low_e: PALETTE['bfd8ef']
}
const wallColor = (w: DesignerWall) => (w.color || '').trim() || WALL_COLORS[w.material || 'drywall'] || PALETTE['e6e0d5']
const wallOpacity = (w: DesignerWall) => {
  const v = Number(w.opacity)
  return Number.isFinite(v) ? Math.min(1, Math.max(0.1, v)) : 1
}

/** 颜色明暗调整：侧面比顶面暗一点，靠明暗区分「顶」和「侧」，不用描边 */
const shade = (hex: string, amount: number) => {
  const m = /^#([0-9a-f]{6})$/i.exec(hex)
  if (!m) {
    return hex
  }
  const n = parseInt(m[1], 16)
  const ch = [(n >> 16) & 255, (n >> 8) & 255, n & 255].map((c) =>
    Math.max(0, Math.min(255, Math.round(c * (1 + amount))))
  )
  return '#' + ch.map((c) => c.toString(16).padStart(2, '0')).join('')
}

const typeColor = (t?: number | null) => pointTypeMeta(t).color
/**
 * 点位图标解析结果
 *
 * <p>返回 `{ kind, value }`：`iconify` 走 `<Icon>`，`url` 走 `<img>`。
 *
 * <p>之前这里只放行 iconify，把 `url` 类型吞掉了 —— 结果**换成上传的真实图标后，
 * 点位上反而变成了一个灰圆点**（客户以为换失败）。图标库能换、上传的图也要能换，
 * 两条路都是「设计界面里配好的东西」，展示时必须一视同仁。
 */
/**
 * 点位图标优先级：
 *   ① 后端下发的产品图标 iconUrl（图片地址或 data:image/svg+xml;base64,...）—— 直接塞 <img src>
 *   ② 设计器里配好的 iconKey（iconify 名 / 自定义键 → 图片地址）
 *   ③ 离线兜底 productIcons.ts：按产品名 / 点位类型给一个已注册在 mdi 离线子集里的 iconify 名
 *   ④ 都没命中 → 返回 null，模板回退到 .vpoint-dot
 *
 * ★ 第 ③ 级刻意不用 usePointIconMap 的 matchByName：它依赖登录态加载的图标库（icons.value），
 *   客户分享页免登录必然为空，产品图标兜底不该依赖任何需要登录的接口。
 *   productIcons.ts 全是离线 mdi 子集里核对过的名字，客户页也能稳定渲染、不会空白。
 *
 * 用 (item as any).iconUrl 取字段：DesignerItem 的可选 iconUrl 由另一处并行补类型定义，
 * 这里不依赖类型是否已同步。
 */
const iconRefOf = (item: DesignerItem): IconRef | null => {
  const url = (item as any).iconUrl
  if (typeof url === 'string' && url.trim()) {
    return { kind: 'url', value: url }
  }
  const byKey = resolveIcon(item.iconKey)
  if (byKey) {
    return byKey
  }
  const offline = matchProductIcon((item as any).productName, (item as any).pointType)
  return offline ? { kind: 'iconify', value: offline } : null
}

const pick = (item: DesignerItem) => emit('pick', item)

/**
 * 适应画布
 *
 * <p>等轴测不是「原图缩一点」：rotateZ(−38°) 会把 1536×1024 转成 1841×1753 的包围盒，
 * rotateX(52°) 再把垂直方向压到 cos52。以前按原图尺寸算、乘一个 0.72 的折扣兜底，
 * 结果是图上只占容器一半、四周全是灰底 —— 客户第一眼看到的就是一片空白。
 *
 * <p>现在按旋转后的真实包围盒算，不再拍折扣：
 * <pre>
 *   bw = w·cos38 + h·sin38
 *   bh = (w·sin38 + h·cos38) · cos52
 * </pre>
 *
 * <p>0.96 是墙体立体高度与设备浮标的缓冲 —— 几何包围盒是「纸面」的范围，
 * 立起来的墙会往上顶出几个像素。
 */
const FIT_PADDING = 24
const COS38 = Math.cos((38 * Math.PI) / 180)
const SIN38 = Math.sin((38 * Math.PI) / 180)
const COS52 = Math.cos((52 * Math.PI) / 180)
/** 斜视档上下被浮层占掉的高度：顶部场景条 ≈60、底部视角切换条 ≈96 */
const TOP_BAR_H = 60
const BOTTOM_BAR_H = 96
/** fit 的调用序号：异步校正期间又来了新的一次，就丢弃旧的那条链 */
let fitSeq = 0

/**
 * 取斜视档真正参与视觉包围盒的元素。
 *
 * <p>为什么不用 stageInner：底图的 viewBox 与实际铺设尺寸不一致（实测铺到 2848×1600），
 * SVG 会溢出它的父容器 —— 父容器量出来是"刚好装下"，实际画面却超出画布底部。
 * 收敛与居中都必须对着 SVG 自己的包围盒算。
 */
const fitTargetEl = (): HTMLElement | null => {
  const svg = viewportRef.value?.querySelector('.house-svg') as HTMLElement | null
  return svg || (stageInnerRef.value as HTMLElement | null)
}

const fit = async () => {
  const seq = ++fitSeq
  /*
   * 必须先等这一帧的 props 落地。
   *
   * 父级切视角是「先改 viewMode，再同步调 fit()」—— 这一步里子组件的 props 还停在
   * 旧值（Vue 要等父组件重渲染才更新），于是斜视档拿到的是俯视档的 viewMode，
   * 按「不旋转的包围盒」算出一个偏大的 scale（实测 A 0.797 / B 0.665），
   * 转到 52°/−38° 之后底部恒定溢出 16%~21%。等一个 tick 再读就对了。
   */
  await nextTick()
  if (seq !== fitSeq) {
    return
  }
  const el = viewportRef.value
  if (!el) {
    return
  }
  const iso = props.viewMode === 'iso'
  const vw = el.clientWidth
  const vh = el.clientHeight
  /*
   * 斜视档的可用高度必须扣掉浮层。
   *
   * 场景条浮在顶部（14~60）、视角切换条浮在底部（H-60~H-18）——
   * 图按整个视口去 fit，底部那截就被视角条压住、再被画布裁掉。
   * 实测底溢 16%（A）/ 21%（B），而顶部反而空着 13%~18%。
   */
  /*
   * 可用高度必须扣掉顶部场景条与底部视角切换条 —— **两个视角档都要扣**。
   *
   * 原来只有斜视档扣（`iso ? TOP_BAR_H : 0`），俯视档按整视口 fit。
   * 实测（1440×900）俯视档：图形 256,30 → 928×841，底边到 871；
   * 而视角条浮在 840~882、场景条浮在 14~66 —— 户型上下各被压掉 31px / 36px，
   * 底部那排点位图标直接藏在视角条后面，客户点不到也看不清。
   * 两条浮层在**两个视角档里都存在**，所以不该按档位区分。
   */
  const availTop = TOP_BAR_H
  const availBottom = BOTTOM_BAR_H
  const availW = Math.max(80, vw - FIT_PADDING * 2)
  const availH = Math.max(80, vh - availTop - availBottom)
  /*
   * 收敛目标是可用区再内缩 16px。
   * 收敛阈值是 1%，844 的 1% 就是 8px —— 不留这点余量实测四边余量为 -3px（贴边到微溢）。
   */
  const fitW = Math.max(60, availW - 16)
  const fitH = Math.max(60, availH - 16)

  // 用「显示范围」而不是整图尺寸：裁掉留白后，图会按户型本身占满画布
  const w = viewW.value
  const h = viewH.value
  let boxW = w
  let boxH = h
  if (iso) {
    boxW = w * COS38 + h * SIN38
    boxH = (w * SIN38 + h * COS38) * COS52
  }
  /*
   * 俯视档不再额外预留 2%：availBottom 已经把视角条整条扣掉了，再留一次等于重复扣除，
   * 图形会莫名缩小一圈。斜视档本来就是 0，保持不动。
   */
  const reserveBottom = 0
  const kx = availW / boxW
  const ky = (vh - availTop - availBottom - reserveBottom - FIT_PADDING) / boxH
  /*
   * 上下扣掉的浮层高度不对称（场景条 60 / 视角条 96），而 flex 是按**整个视口**居中的。
   * 不补这 18px，744 高的图形居中后落在 78~822，底部又越过 804 压回视角条下方。
   * translateY 在 transform 串里位于 scale 左侧，位移不受缩放影响，直接按像素补即可。
   * 斜视档保持 0：它下面有按真实包围盒收敛的循环，初始偏移会被覆盖。
   */
  shiftY.value = iso ? 0 : (availTop - availBottom) / 2
  fitScale.value = Math.max(0.05, Math.min(kx, ky) * 0.98)

  if (!iso) {
    return
  }

  /*
   * 透视会把近端放大，解析式算不出真实包围盒。
   *
   * rotateX(52°) 之后近端 z 为正，父级 perspective:2400px 把它再放大 d/(d-z)，
   * 远端则缩小 —— 实测同一条 scale 下真实包围盒比解析式高 12%、且整体下移 13%。
   * 所以这里量一次真实包围盒，按比例收敛（最多 3 轮），不是逐帧循环：
   * 只在 fit 时跑，静止时一次都不跑。
   */
  await nextTick()
  if (seq !== fitSeq) {
    return
  }
  /*
   * 「缩放收敛 + 居中补偿」两件事互相影响，必须成对迭代。
   *
   * <p>垂直补偿用的是 translateY，它在 3D 变换链的最外层 —— 移动同样的像素，
   * 近端（f≈1.29）比远端（f≈0.82）挪得多，于是**包围盒本身会变小**：
   * 实测 s=0.711 时高 845.5，加 -125.7px 位移后变成 768（−9%）。
   * 所以「先只调缩放再只调居中」永远差最后 9%，表现为图缩在中间一小块。
   *
   * <p>这里每轮先按 min(availW/w, availH/h) 把缩放收敛到 1±1%，
   * 再把包围盒中心推到可用区中心；位移变小之后对尺寸的影响也变小，两三轮就收敛。
   * 全部跑在 nextTick 微任务里，不产生中间帧、也不是逐帧循环。
   */
  const vr = el.getBoundingClientRect()
  const targetY = vr.top + availTop + availH / 2
  for (let round = 0; round < 3; round++) {
    let done = true
    for (let i = 0; i < 3; i++) {
      const r = fitTargetEl()?.getBoundingClientRect()
      if (!r || r.width < 1 || r.height < 1) {
        return
      }
      const k = Math.min(fitW / r.width, fitH / r.height)
      if (Math.abs(k - 1) <= 0.01) {
        break
      }
      done = false
      fitScale.value = Math.max(0.05, fitScale.value * k)
      await nextTick()
    }
    const r2 = fitTargetEl()?.getBoundingClientRect()
    if (!r2 || r2.height < 1) {
      return
    }
    const dy = targetY - (r2.top + r2.height / 2)
    if (Math.abs(dy) > 0.5) {
      done = false
      shiftY.value += dy
      await nextTick()
    }
    if (done) {
      break
    }
  }
}

/**
 * 底图换了就重新检测内容范围
 *
 * <p>只在有底图（渲染效果图）时做 —— 线稿模式的边界就是房间框，检测没意义。
 */
watch(
  () => props.baseMapUrl,
  async (url) => {
    if (!url) {
      detectedBox.value = null
      fit()
      return
    }
    const box = await detectContentBounds(url)
    detectedBox.value = box
    // 范围变了要重新算缩放，否则图会跑到画布外面
    await nextTick()
    fit()
  },
  { immediate: true }
)

/*
 * floorplan 数据到位后必须重算一次 fit。
 *
 * fit() 在挂载时先跑了一次，那时 props.floorplan 还没到，
 * 用的是兜底 1200×800 —— 实测 (960-48)/1200*0.98 = 0.7448，
 * 而真实 viewBox 是 1297×1175，导致首屏比正确值大 27%、四周被裁。
 * ResizeObserver 只盯视口尺寸，数据变化不触发，所以要单独 watch。
 */
watch([viewW, viewH, () => props.floorplan?.id], async () => {
  await nextTick()
  fit()
})

let ro: ResizeObserver | null = null
onMounted(() => {
  fit()
  if (viewportRef.value) {
    ro = new ResizeObserver(() => fit())
    ro.observe(viewportRef.value)
  }
})
onBeforeUnmount(() => ro?.disconnect())

defineExpose({ fit })
</script>

<style lang="scss" scoped>
/*
 * 深色主题下用比页面稍亮一档的深灰，而不是跟着 var(--color-palette-0a0a0a)。
 * 户型图本身是白底图片，压在纯黑上对比过强、看久了刺眼；
 * 稍亮一档像是「图纸放在深色桌面上」，图纸边界也自然。
 */
:global(html.dark) /*
 * 深色主题下光斑用 screen 混合。
 *
 * normal 叠加是「在图上盖一层半透明色」；screen 是「在这张图上加光」——
 * 亮的更亮、暗的不变，才符合「灯把地板照亮」而不是「贴了一张橙色纸」。
 * 浅色底上 screen 几乎无效（白底加白还是白），所以只在深色开。
 */
html.dark .light-spot,
/*
 * 房间光斑的混合模式。
 *
 * 原来用 screen（加色）—— 那是给深底用的。户型图地板是**浅灰**，
 * screen 的公式 1-(1-a)(1-b) 在亮底上增量极小，实测光斑画了 648×648、
 * 强度 0.78 却几乎看不见，客户以为「开灯没反应」。
 *
 * 改 overlay：浅底上会把暖色往亮暖推、同时保留家具明暗细节，
 * 既不会像 normal 那样糊住沙发和床，也不会像 screen 那样白叠。
 */
/*
 * 压暗层**不能**用 CSS filter: blur()。
 * 实测给 .room-dim rect 加 blur(7px) 之后，整个 SVG 所在的渲染层一起被模糊，
 * 连侧边栏和工具栏都糊了 —— SVG 子元素的 CSS filter 会提升父级合成层。
 * 改用 rx 圆角 + 较低不透明度，边界已经足够柔和。
 */

html.dark .room-glow {
  /*
   * 不用 mix-blend-mode。
   *
   * 试过 screen（加色）和 overlay（叠加），两个都有问题：
   *   ① screen 在浅灰地板上增量极小，648×648 的光斑强度 0.78 也几乎看不见；
   *   ② overlay 没有隔离堆叠上下文，会跟**整页背景**混合 —— 实测整页连同侧栏一起变暗。
   * 要给 mix-blend-mode 做隔离需要独占一层 stacking context，
   * 而这个 SVG 和家具、墙体、点位共用一层，隔离不出来。
   *
   * 所以退回 normal：半透明暖色直接铺在房间上，靠 radialGradient 做中心亮、
   * 边缘归零的层次，靠 clipPath 保证不漫到隔壁。强度由 strength 控制（0.78 → 0.42）。
   */
  mix-blend-mode: normal;
}

/*
 * 图纸卡片化
 *
 * 切掉空白之后，图是直接铺在背景上的 —— 客户看不出"这是户型图"还是"这是页面内容"。
 * 加一圈很淡的边框 + 圆角 + 一层浅浅的投影，它才像一张「图纸」，
 * 但不至于重新变成一块抢眼的灰底。
 */
.house-svg {
  border-radius: 14px;
  box-shadow:
    0 0 0 1px rgb(28 27 46 / 7%),
    0 10px 30px -8px rgb(28 27 46 / 16%);
}

html.dark .house-svg {
  box-shadow:
    0 0 0 1px rgb(255 255 255 / 8%),
    0 10px 30px -8px rgb(0 0 0 / 45%);
}

/*
 * 画布底色：跟户型图 PNG 的白底对齐
 *
 * 原来是 `var(--surface-card)` = var(--color-palette-ebedf4)（浅灰蓝），而客户上传的户型图基本都是白底 PNG，
 * 于是画布区成了一块明显的「白纸放在灰桌上」。用户原话
 * 「总是有这样一个宽屏的背景框，不是完美融入到 web 底背景的」。
 *
 * 统一成 var(--color-palette-ffffff) 后，图纸白底和画布底色一致，视觉上只剩户型图本身。
 * 深色主题由 html.dark 覆盖回深色。
 */
.viewer-viewport {
  background: var(--color-palette-ffffff);
  /*
   * 没有底图时的「矢量渲染」配色（房间填充 / 描边 / 房名）。
   *
   * 之前没有底图时房间填 var(--color-palette-f8f9fc) —— 和白画布几乎同色，画出来就是「几个白块」，
   * 客户认不出户型。现在给一个比底色略亮的纸面色 + 可见描边 + 房名，
   * 即使方案只有矢量数据，也能看出每间房在哪、叫什么。
   */
  --vs-room-fill: var(--color-palette-ffffff);
  /* 描边要能被看见：对 var(--color-palette-f4f6fb) 约 2.4:1，房间轮廓才成形，而不是一片白块 */
  --vs-room-stroke: var(--color-palette-94a0b8);
  --vs-room-name: var(--color-palette-46506a);
}

/* 夜景主题：底色是深的，房间与房名整组反过来 */
.viewer-viewport.is-dark {
  --vs-room-fill: var(--color-palette-232b3b);
  --vs-room-stroke: var(--color-palette-55617a);
  --vs-room-name: var(--color-palette-cbd4e4);
}

.viewer-viewport {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  overflow: hidden;
  /*
   * 用 flex 居中，不用「top/left 50% + translate(-50%,-50%)」。
   *
   * 后者数学上是对的，但实测图纸会整体偏下（上方空一大片、下方被画布裁掉）：
   * 只要 .stage-inner 的百分比基准和视觉上的画布区域有一点差异（父级 padding、
   * 高度由内容撑开等），偏移就会被放大成「图跑到下面去」。
   * flex 居中由布局引擎算，不依赖百分比基准；transform 只手缩放，
   * transform-origin 是 center，缩放本身也不会挪位置。
   */
  /*
   * 和页面同一个底色变量。
   *
   * 之前这里是写死的白→浅灰渐变，而页面底色是 --surface-page（var(--color-palette-ebedf4)），
   * 两者不是同一个颜色 —— 演示区在页面上像贴了一块不同的纸。
   * 统一走变量后，浅色主题自动同色，深色主题也跟着变。
   */
  /* 取和效果图留白同一档的灰，演示区内部融成一整块图纸 */
  perspective: 2400px;
  perspective-origin: 50% 46%;
}

.stage-inner {
  /* 位置由 .viewer-viewport 的 flex 居中决定，这里只负责缩放 */
  flex: none;
  transform-origin: center center;
  /* 视角切换全靠这一条过渡：从俯视切到斜视是「转过去」而不是「闪一下」 */
  /*
   * 不要给 transform 加过渡。
   *
   * 舞台的 scale 由 fit() 算，而 fit 会随容器尺寸变化重算 ——
   * 场景切换时滚动条出现/消失、卡片弹出挤压布局，都会触发一次重算，
   * 于是整张图做一个 720ms 的缩放动画，看起来就是「点场景，画面抖一下」。
   *
   * 客户要的是「点了场景，灯亮了」，不是「图在动」。
   */
  will-change: transform;
}

.house-svg {
  display: block;
  /* 必须 hidden：SVG 根节点默认就是按 viewport 裁的，写成 visible 会让底图
     按原图尺寸（实测 2848×1600）溢出到画布四角，把深色底全盖成浅米色。 */
  overflow: hidden;
}

/*
 * 矢量渲染（没有底图）时给图纸一层「纸面色」。
 *
 * 没有底图时 SVG 内部是空的，房间块直接压在页面底色上 —— 白块和 var(--color-palette-eef1f7) 只差 1.03:1，
 * 看着像图没加载出来。给一张比底色略亮的纸，房间块（var(--color-palette-ffffff)）+ 描边 + 房名才有层次。
 */
.house-svg.is-vector {
  background: var(--color-palette-f4f6fb);
}

.viewer-viewport.is-dark .house-svg.is-vector {
  background: var(--color-palette-1a2130);
}

/*
 * 色温洗墙（soft-light）—— 重新打开
 *
 * 此前曾整段关掉（display:none），原因是「七间房同时点亮时整张图像蒙了色纸」。
 * 但关掉之后，客户看不出「这间是暖光还是冷白」—— 而这正是双色温灯/灯带的价值所在。
 * 现在保留染色，改用 opacity 收强度：alpha 是 washedRooms 按色温算出来的，
 * 这里再乘一个封顶系数（浅色 0.55 / 深色 0.55），既看得出色调，又不糊住家具轮廓。
 * 注意只开染色，不开 room-glow（showRoomGlow 仍为 false），否则两层叠加会过曝。
 */
.room-wash rect {
  /* 0.7 → 0.55（P1-7）：客厅叠 3 个光斑 + 2 层洗墙时覆盖率 ≈ 70%，橘雾糊掉纹理 */
  opacity: 0.55;
}

.vpoint {
  position: absolute;
  width: 0;
  height: 0;
  cursor: pointer;
}

.vpoint-inner {
  position: absolute;
  display: flex;
  align-items: center;
  justify-content: center;
  /*
   * 尺寸走变量：手机上要缩小。
   * 22 个点位在 390 宽的屏幕上，30px 的圆形会互相压住（实测挤成一团），
   * 缩到 22px 后至少能分辨出「这里有个设备」。
   */
  width: var(--vpoint-size, 30px);
  height: var(--vpoint-size, 30px);
  margin: calc(var(--vpoint-size, 30px) / -2) 0 0 calc(var(--vpoint-size, 30px) / -2);
  background: var(--vpoint-bg, rgb(255 255 255 / 96%));
  border: 1px solid rgb(99 102 241 / 14%);
  border-radius: 50%;
  box-shadow: var(--vpoint-ring, 0 2px 8px rgb(28 27 46 / 12%));
  /* 反向变换也用同一条过渡，切视角时图标不跳 */
  transition:
    transform 720ms cubic-bezier(0.22, 0.61, 0.36, 1),
    box-shadow 160ms ease-out,
    border-color 160ms ease-out;

  &:hover {
    box-shadow: var(--vpoint-ring, 0 2px 8px rgb(28 27 46 / 12%)), 0 4px 14px rgb(28 27 46 / 18%);
  }

  /*
   * 命中区扩到 40×40，可见圆形仍然是 --vpoint-size（手机 22px）。
   *
   * 为什么用 ::before 而不是改尺寸：22px 的圆在密集户型里已经不打架，
   * 放大可见圆会盖住房间名；但 22px 对拇指来说太小，实测相邻点位间距 42–48px，
   * 扩到 40px 不会互相压住，正好把「点不到」变成「点得准」。
   * 伪元素透明、不参与绘制，所以视觉零变化。
   */
  &::before {
    content: '';
    position: absolute;
    top: 50%;
    left: 50%;
    width: 40px;
    height: 40px;
    border-radius: 50%;
    transform: translate(-50%, -50%);
  }
}

.vpoint-ico {
  position: relative;
  z-index: 1;

  display: flex;
  color: var(--vpoint-fg, var(--color-palette-4b5563));
  filter: var(--vpoint-shadow, none);

  /* 图标跟随点位尺寸：22px 的圆里放 17px 图标会顶满边框 */
  :deep(svg) {
    width: var(--vpoint-icon, 17px);
    height: var(--vpoint-icon, 17px);
  }
}

/* 上传的真实图标：保持正方形、等比缩放，和 Iconify 图标视觉重量一致 */
.vpoint-img {
  width: 17px;
  height: 17px;
  object-fit: contain;
  /* 图标发光随 iconGlow 增长（浅色主题下同样生效，不再依赖 html.dark） */
  filter: var(--vpoint-shadow, none);
  pointer-events: none;
}

html.dark .vpoint-img {
  /* 变量由 ViewerStage 注入；没注入时保留原反相兜底 */
  filter: var(--vpoint-shadow, invert(1) hue-rotate(180deg));
}

.vpoint-dot {
  position: relative;
  z-index: 1;

  width: 9px;
  height: 9px;
  border-radius: 50%;
}

/* 开着的设备：暖黄描边 + 轻微光晕，一眼看出「哪些是开着的」 */
.vpoint.is-on .vpoint-inner {
  border-color: var(--accent-text);
  box-shadow:
    var(--vpoint-ring, 0 0 0 0 rgb(255 214 140 / 0%)),
    0 0 0 3px rgb(33 87 172 / 18%),
    0 2px 10px rgb(33 87 172 / 22%);
}

.vpoint.is-on .vpoint-ico {
  /* 开着的状态由上面的紫色外圈表达；图标色仍随 iconGlow 提亮，保证可读 */
  color: var(--vpoint-fg, var(--color-palette-4f46e5));
  filter: var(--vpoint-shadow, none);
}

.vpoint.is-active .vpoint-inner {
  border-color: var(--color-palette-1c1b2e);
  box-shadow: 0 0 0 4px rgb(28 27 46 / 14%);
}

/* 窄屏（手机竖屏）：点位与图标一起缩小，避免密集点位互相覆盖 */
@media (max-width: 860px) {
  .viewer-viewport {
    --vpoint-size: 22px;
    --vpoint-icon: 13px;
  }
}

.vpoint-badge {
  z-index: 1;
  position: absolute;
  right: -3px;
  bottom: -3px;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 13px;
  height: 13px;
  color: var(--color-palette-ffffff);
  background: var(--color-palette-c3c6d4);
  border: 1.5px solid var(--color-palette-ffffff);
  border-radius: 50%;
}

.vpoint.is-on .vpoint-badge {
  background: var(--brand-primary);
}

.room-names text {
  font-weight: 500;
  letter-spacing: 0.02em;
  user-select: none;
}

/*
 * 空态：文案换成客户能懂的话（原来是「先到方案设计器里画房间」这种内部术语），
 * 并加一层浅色卡片兜住对比度 —— 原来 1.3:1，几乎看不见。
 */
.viewer-empty {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: center;
  justify-content: center;
  color: var(--vs-room-name);

  /* 只给文字本身一块浅底，不做整屏遮罩：空态时画布本来就是空的 */
  p {
    margin: 0;
    padding: 5px 14px;
    font-size: 13px;
    background: rgb(255 255 255 / 86%);
    border-radius: 10px;
  }

  p:first-of-type {
    font-weight: 600;
  }

  .sub {
    font-size: 12px;
    color: var(--color-palette-4a5468);
  }
}

.viewer-viewport.is-dark .viewer-empty {
  p {
    background: rgb(20 28 44 / 82%);
  }

  .sub {
    color: var(--color-palette-c2cbdb);
  }
}

/* 矢量渲染说明：不抢视线，只是告诉客户「图是按房间数据画的」 */
.stage-note {
  position: absolute;
  bottom: 12px;
  left: 12px;
  padding: 4px 10px;
  font-size: 11px;
  color: var(--vs-room-name);
  background: rgb(255 255 255 / 72%);
  border-radius: 8px;
  pointer-events: none;
}

.viewer-viewport.is-dark .stage-note {
  background: rgb(20 28 44 / 72%);
}
</style>

<style>
/*
 * 主题相关的两条规则，必须写在**非 scoped** 样式块里。
 *
 * 原因：`:global(html.dark) .viewer-viewport` 这种写法在 scoped 块里
 * 实测没有生效（深色主题下舞台还是浅灰，在黑色页面上非常刺眼）。
 * 单独开一个全局块最稳，选择器也够短，不会污染别处。
 */

/* 浅色：跟随页面底色；深色：比页面稍亮一档的深灰 ——
   户型图是白底图片，压在 var(--color-palette-0a0a0a) 上对比过强、看久了刺眼，
   稍亮一档像是「图纸放在深色桌面上」。 */
/* 环境亮度：浅色直接用，深色再压一档（白图纸在暗色界面里要收一点） */
.house-svg {
  filter: brightness(var(--ambient, 1));
}

html.dark .house-svg {
  /* ★ 不再 ×0.5：原来 0.45 × 0.5 = 0.225，关灯时整张图接近全黑。
     深色主题只做 0.96 的轻微收敛，保持图纸可读。 */
  filter: brightness(calc(var(--ambient, 1) * 0.96));
}

/* 深色主题再收一档染色：图纸本身已经被压暗，同强度的暖橙/青白会显得更"脏"。
   多带一层 .house-svg 提高优先级，避免被 scoped 块里的 0.55 压回去。 */
html.dark .house-svg .room-wash rect {
  opacity: 0.55;
}
</style>
