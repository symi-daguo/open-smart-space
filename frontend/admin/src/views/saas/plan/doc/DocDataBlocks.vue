<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    数据页内容块

    「数据页」的正文由服务端按当前点位与设备装配（PlanDocAssembler），
    前端只负责排版 —— 这样加一个点位，册子里的清单自动多一行，不需要人去改文案。

    四种版式，共同点是**都吃满内容区**（flex:1 + grid-auto-rows:1fr）：
    一页纸里 6 个房间如果只占上面 2 行，下面半页就是空白；
    让行高跟着容器长，才是「分布均匀」的实际做法，不是调 padding。
  -->
  <div class="db">
    <!-- 空间：每间房一张卡，3 列铺满 -->
    <div
      v-if="page.type === 'spaces'"
      class="db__grid"
      :class="(page.spaces?.length || 0) >= 7 ? 'is-4' : 'is-3'"
    >
      <div v-for="space in page.spaces || []" :key="space.roomName" class="db__card">
        <div class="db__card-head">
          <!--
            卡片加一枚房间类型图标：原来卡片里只有两行字，放大卡片只会更空；
            一枚图标既不占地方，又让「这是哪类房间」一眼可辨。
          -->
          <span class="db__card-title">
            <Icon :icon="roomIcon(space.roomName)" :size="15" class="db__ico" />
            <span class="db__card-name">{{ space.roomName }}</span>
          </span>
          <span v-if="space.areaSqm" class="db__card-meta">{{ formatArea(space.areaSqm) }} ㎡</span>
        </div>
        <p class="db__card-sub">{{ space.itemCount }} 个点位</p>
        <!--
          设备类型图标带：卡片被行高拉到这么高，只放三行字上下都空。
          一排图标把中段填起来，客户扫一眼就知道这间房配了哪几类设备。
        -->
        <div v-if="spaceIcons(space).length" class="db__icons">
          <span v-for="ic in spaceIcons(space)" :key="ic" class="db__icons-item">
            <Icon :icon="ic" :size="15" />
          </span>
        </div>
        <ul v-if="space.products?.length" class="db__tags">
          <li v-for="(p, i) in space.products" :key="i">
            <Icon :icon="productIcon(p)" :size="11" class="db__ico-sm" />
            <span>{{ p }}</span>
          </li>
        </ul>
      </div>
    </div>

    <!-- 场景：一场景一卡，横排铺满 -->
    <div v-else-if="page.type === 'scenes'" class="db__grid is-scenes">
      <div v-for="scene in page.scenes || []" :key="scene.id" class="db__card is-scene">
        <div class="db__card-head">
          <span class="db__card-title">
            <Icon :icon="sceneIcon(scene.name)" :size="14" class="db__ico" />
            <span class="db__card-name">{{ scene.name }}</span>
          </span>
          <span v-if="scene.category" class="db__badge">{{ scene.category }}</span>
        </div>
        <p v-if="scene.description" class="db__card-sub">{{ scene.description }}</p>
        <ol class="db__steps">
          <li v-for="(step, i) in scene.steps" :key="i">
            <span class="db__step-no">{{ i + 1 }}</span>
            <span class="db__step-text">{{ step }}</span>
          </li>
        </ol>
        <p class="db__card-foot">
          {{ scene.matchedActions }} / {{ scene.totalActions }} 条动作可落到本方案点位
        </p>
      </div>
    </div>

    <!-- 设备清单：按域分组，2×2 铺满 -->
    <div v-else-if="page.type === 'devices'" class="db__grid is-2">
      <div v-for="group in page.devices || []" :key="group.domain" class="db__card">
        <div class="db__card-head">
          <span class="db__card-name">{{ group.label }}</span>
          <span class="db__card-meta">
            {{ group.count }} 台
            <!-- 行数被截断时说清楚：不说的话客户会以为就这几台 -->
            <template v-if="group.rows.length < group.count">
              · 列前 {{ group.rows.length }}
            </template>
          </span>
        </div>
        <table class="db__table">
          <thead>
            <tr>
              <th class="is-name">名称</th>
              <th class="is-room">位置</th>
              <th class="is-state">当前状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(row, i) in group.rows" :key="i">
              <td>{{ row.name || '—' }}</td>
              <td>{{ row.roomName || '—' }}</td>
              <td>{{ row.stateText || '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <!-- 户型：按真实几何渲染的 3D 效果图（主题配色）+ 编号图例 -->
    <div v-else-if="page.type === 'floorplan' && page.floorplan" class="db__floorplan">
      <!--
        有装修渲染图就用图 —— 那才是「装完什么样」，客户看得懂；
        没有（老方案没生成过）才退到按房间矩形现画的 SVG。
      -->
      <div class="db__plan">
        <!--
          两条渲染路径，共用同一层点位

          - 有装修渲染图：<img>，图本身已裁好，坐标就是原图像素
          - 没有渲染图：PlanFloorplanRender 现画 SVG，它裁到房间包围盒

          两条路径的坐标系不同（SVG 会裁掉四周留白），所以包围盒由
          floorplanBounds 统一算，点位按同一个 bounds 换算百分比。
          这样「有没有渲染图」不影响点位的图标、点击、与右侧清单的联动 ——
          以前 SVG 那条路径画的是没有图标的圆点，同一个功能两条路径长得不一样。
        -->
        <div class="db__plan-wrap" :style="planWrapStyle">
          <img
            v-if="renderImage"
            class="db__render"
            :class="{ 'is-dark-filter': theme?.dark && !page.floorplan.renderImageDark }"
            :src="renderImage"
            alt="户型装修效果图"
          />
          <PlanFloorplanRender
            v-else
            class="db__plan-svg"
            :floorplan="page.floorplan"
            :rooms="page.floorplan.rooms || []"
            :theme="theme"
          />

          <!--
            点位 = 设备图标 + 编号角标
            以前只有一个绿点写编号，客户看不出这里装的是筒灯还是窗帘电机。
            图标来自产品配置（后端定好），开启状态下加一圈发光环 —— 客户一眼看得出
            哪几台现在是开着的，不用去对照右侧清单。
          -->
          <span
            v-for="point in page.floorplan.points || []"
            :key="point.no"
            class="db__pin"
            :class="{ 'is-on': point.on, 'is-picked': activeNo === point.no }"
            :style="dotStyle(point)"
            :title="`${point.no}. ${point.name}${point.stateText ? ' · ' + point.stateText : ''}`"
            @click="activeNo = activeNo === point.no ? null : point.no"
          >
            <Icon :icon="point.iconKey || 'mdi:chip'" :size="12" class="db__pin-ico" />
            <em class="db__pin-no">{{ point.no }}</em>
          </span>
        </div>
      </div>
      <ol class="db__legend">
        <li
          v-for="point in page.floorplan.points || []"
          :key="point.no"
          :class="{ 'is-picked': activeNo === point.no }"
          @mouseenter="activeNo = point.no"
        >
          <span class="db__legend-no">{{ point.no }}</span>
          <!--
            清单里也带图标和状态：
            客户在图上看到 5 号是个亮着的灯，翻到清单要能对上同一个信息，
            否则「图上 3 个亮着、清单里看不出哪个亮」，等于白标。
          -->
          <Icon :icon="point.iconKey || 'mdi:chip'" :size="11" class="db__legend-ico" />
          <span class="db__legend-name">{{ point.name }}</span>
          <span v-if="point.roomName" class="db__legend-room">{{ point.roomName }}</span>
          <span
            v-if="point.stateText"
            class="db__legend-state"
            :class="{ 'is-on': point.on }"
          >{{ point.stateText }}</span>
        </li>
      </ol>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { assetUrl } from '@/utils/assetUrl'
import { computeBounds, fullBounds, toPercent } from './floorplanBounds'
import type { DocPageVO, DocThemeVO } from '@/api/saas/plan/doc'
import PlanFloorplanRender from './PlanFloorplanRender.vue'

defineOptions({ name: 'DocDataBlocks' })

const props = defineProps<{
  page: DocPageVO
  /** 主题色：户型渲染图要跟着主题换配色，页面是什么风格它就什么风格 */
  theme?: DocThemeVO
}>()

/** 按主题选渲染图：深色主题用深色版，浅色用浅色版；只有一张就都用它 */
const renderImage = computed(() => {
  const fp = props.page.floorplan
  if (!fp) {
    return ''
  }
  /*
   * 按主题选图，但**两张图必须同源同结构**
   *
   * 踩过的坑：深色版原来是拿线稿重新生成的，AI 每次都换布局
   * （浅色版卧室在右上、深色版在左上），而点位坐标只能按一张图算，
   * 切主题点位就全跑到别的房间。现在的深色版是**以浅色版为底图**生成的，
   * 只改配色，墙位和家具位置不动。
   *
   * 没有深色版时退回浅色版 + CSS 压暗（见 .db__render-wrap.is-dark 的滤镜），
   * 至少结构是对的。
   */
  const dark = Boolean(props.theme?.dark)
  const pick = dark ? fp.renderImageDark || fp.renderImageLight : fp.renderImageLight || fp.renderImageDark
  return assetUrl(pick)
})

/**
 * 点位在图上的位置
 *
 * 点位坐标是原图像素（1536×1024），换算成百分比才能跟着 img 一起缩放 ——
 * 写死 px 的话，图一缩放点就跑出房间。
 */
/**
 * 当前渲染路径的可视范围
 *
 * 有渲染图 → 整张图（图已裁好，四周无多余边距）
 * SVG 路径 → 房间包围盒（渲染器会裁掉留白，坐标系跟着变）
 *
 * 两边必须用同一个范围换算点位百分比，否则「切到没有渲染图的老方案」
 * 点位会整体偏移 —— 而偏移量取决于留白大小，看不出来是错的。
 */
const planBounds = computed(() =>
  renderImage.value
    ? fullBounds(props.page.floorplan?.imageWidth, props.page.floorplan?.imageHeight)
    : computeBounds(
        props.page.floorplan?.rooms || [],
        props.page.floorplan?.imageWidth,
        props.page.floorplan?.imageHeight
      )
)

/** 画布容器的宽高比：跟着可视范围走，点位百分比才对得上 */
const planWrapStyle = computed(() => ({
  aspectRatio: `${planBounds.value.w} / ${planBounds.value.h}`
}))

const dotStyle = (point: any) => toPercent((point as any).x, (point as any).y, planBounds.value)

/** 面积去掉多余小数：45.0 → 45，45.25 → 45.25 */
/**
 * 当前高亮的点位编号
 *
 * 图上 14 个点、右边 14 行，客户要一行一行去对编号 —— 点一下就联动高亮，
 * 比让他数数字快得多。打印时这个状态不会出现在纸上（只是高亮底色）。
 */
const activeNo = ref<number | null>(null)

const formatArea = (value: number | string) => {
  const num = Number(value)
  if (!Number.isFinite(num)) {
    return String(value)
  }
  return String(Number(num.toFixed(2)))
}

/**
 * 卡片上的点缀图标
 *
 * 卡片的毛病是「留白多、内容单一」：放大卡片只会更空。加一枚图标既不占地方，
 * 又让「这是哪类房间 / 什么设备 / 什么场景」一眼可辨，一眼扫过去就有层次。
 *
 * 图标全部来自项目锁定的 mdi（`@iconify/vue` + 离线子集）。
 * 名字必须是 mdi 里真实存在的 —— 配错不会报错，只是渲染成空白，
 * 所以每次加图标都要跟一次 `node scripts/gen-iconify-subset.mjs`。
 */
const ROOM_ICONS: Array<[RegExp, string]> = [
  [/客厅|起居/, 'mdi:sofa'],
  [/卧|儿童|榻榻米/, 'mdi:bed'],
  [/餐/, 'mdi:table-chair'],
  [/厨/, 'mdi:stove'],
  [/卫|浴|洗手/, 'mdi:shower'],
  [/玄关|门厅|过道/, 'mdi:door-open'],
  [/阳台|露台/, 'mdi:balcony'],
  [/书房|工作/, 'mdi:desk'],
  [/衣帽/, 'mdi:wardrobe']
]

/** 产品名是「3164款筒灯套装」这种自由文本，只能按关键词认 */
const PRODUCT_ICONS: Array<[RegExp, string]> = [
  [/窗帘/, 'mdi:curtains'],
  [/开关|面板/, 'mdi:light-switch'],
  [/空调/, 'mdi:air-conditioner'],
  [/传感|人体|温湿度|门磁/, 'mdi:motion-sensor'],
  [/灯带|灯条/, 'mdi:led-strip-variant'],
  [/灯/, 'mdi:ceiling-light'],
  [/音箱|音响|音乐/, 'mdi:speaker'],
  [/门锁/, 'mdi:door-closed-lock'],
  [/摄像|监控/, 'mdi:cctv']
]

const SCENE_ICONS: Array<[RegExp, string]> = [
  [/回家|归家/, 'mdi:home-import-outline'],
  [/离家|安防|布防/, 'mdi:shield-home'],
  [/观影|影院|电影/, 'mdi:movie'],
  [/睡眠|就寝|睡觉/, 'mdi:weather-night'],
  [/就餐|用餐/, 'mdi:silverware-fork-knife'],
  [/会客|待客/, 'mdi:account-group'],
  [/起夜/, 'mdi:bed-clock'],
  [/晨起|起床/, 'mdi:weather-sunset-up']
]

const pickIcon = (table: Array<[RegExp, string]>, text: any, fallback: string) => {
  const name = String(text || '')
  for (const [pattern, icon] of table) {
    if (pattern.test(name)) {
      return icon
    }
  }
  return fallback
}

const roomIcon = (name: any) => pickIcon(ROOM_ICONS, name, 'mdi:floor-plan')

/**
 * 一个房间里出现过哪几类设备（去重，最多 6 个）
 *
 * 产品名是自由文本，只能按关键词归类；同类的多个产品只出一个图标，
 * 否则三盏灯排三个一样的图标，信息反而更乱。
 */
const spaceIcons = (space: any) => {
  const seen = new Set<string>()
  for (const p of space?.products || []) {
    seen.add(productIcon(p))
    if (seen.size >= 6) {
      break
    }
  }
  return [...seen]
}
const productIcon = (name: any) => pickIcon(PRODUCT_ICONS, name, 'mdi:chip')
const sceneIcon = (name: any) => pickIcon(SCENE_ICONS, name, 'mdi:palette-swatch')
</script>

<style scoped>
/* 容器吃满 DocPagePreview 给出的内容区 */
.db {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

/* ============ 卡片网格 ============ */
/*
 * grid-auto-rows: 1fr 是关键：行高跟着容器长，6 个房间自然铺满一页。
 * 写成 auto 的话卡片只有内容那么高，底下空一大块。
 */
.db__grid {
  display: grid;
  flex: 1;
  gap: 10px;
  min-height: 0;

  /*
   * 卡片高度按内容，整组在容器里均匀分布。
   *
   * 原来是 grid-auto-rows: 1fr —— 4 张卡均分整页高度，
   * 但「空调 1 台」只有一行数据，卡片下半就是一大块空白，
   * 客户看着像没加载完。改成 auto + space-between：卡片贴合内容，
   * 组与组之间拉开距离，整页仍然是铺满的。
   */
  &.is-2 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    grid-auto-rows: minmax(0, auto);
    align-content: space-between;
  }

  /*
   * ≥7 张房间卡用 4 列
   *
   * 三居 8 个房间走 3 列要排 3 行，在概览页（右侧有配图、内容区只占 6 成宽）
   * 第 3 行会超出页面底部 11px，而且底部房间卡被裁掉一截。
   * 4 列改成 2 行，同一页就放得下。
   */
  &.is-4 {
    grid-template-columns: repeat(4, minmax(0, 1fr));
    /*
     * 行高下限用 min-content 而不是 0：minmax(0, 1fr) 允许行被压到比内容还矮，
     * 卡片里的产品标签就会被挤成一行 7px。下限抬到内容高度后，卡片按内容撑高。
     */
    grid-auto-rows: minmax(min-content, 1fr);
    align-content: stretch;
  }

  &.is-3 {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    /*
     * 均分而非 space-between：space-between 会让两行分别贴住上下边，
     * 中间空出一条和一行等高的大缝 —— 更像「少了两张卡」而不是「两张卡很大」。
     * 下限用 min-content 而不是 0：允许压到 0 时，卡片里的产品标签会被挤成 7px 一行。
     */
    grid-auto-rows: minmax(min-content, 1fr);
    align-content: stretch;
  }

  &.is-scenes {
    grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
    grid-auto-rows: 1fr;
  }
}

/* 页内信息卡：surface + 1px 细边，比描边更轻的层次分隔 */
.db__card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  /*
   * 内容在卡片里垂直居中。
   *
   * 卡片按行均分高度（空间规划页 6 张排两行），每张的高度由整页决定，
   * 不由内容决定 —— 不留居中就会全部堆在卡片顶部，下半截空着，看着像没加载完。
   */
  justify-content: center;
  min-height: 0;
  padding: 12px 14px;
  overflow: hidden;
  background: var(--dp-surface);
  border: 1px solid color-mix(in srgb, var(--dp-text) 8%, transparent);
  border-radius: 10px;
}

/* 设备图标带：一排浅色圆角小方块，视觉上填住卡片中段 */
.db__icons {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 2px 0;
}

.db__icons-item {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: var(--dp-accent);
  background: color-mix(in srgb, var(--dp-accent) 8%, transparent);
  border-radius: 7px;
}

.db__card-head {
  display: flex;
  flex-shrink: 0;
  gap: 8px;
  align-items: baseline;
  justify-content: space-between;
}

/*
 * 图标 + 名称必须是一组。
 *
 * 直接让 head 用 space-between 的话，图标被推到最左、名称居中、面积靠右，
 * 三样等距散开 —— 看着像三个不相干的元素。包一层让图标贴着名字，面积才单独靠右。
 */
.db__card-title {
  display: flex;
  gap: 6px;
  align-items: baseline;
  min-width: 0;
}

.db__card-name {
  font-size: 13.5px;
  font-weight: 650;
  overflow-wrap: anywhere;
}

.db__card-meta {
  flex: none;
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  color: var(--dp-sub);
}

.db__card-sub {
  margin: 0;
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--dp-sub);
}

.db__card-foot {
  margin: auto 0 0;
  font-size: 10.5px;
  color: var(--dp-sub);
}

.db__badge {
  flex: none;
  padding: 1px 7px;
  font-size: 10px;
  color: var(--dp-accent);
  border: 1px solid var(--dp-accent);
  border-radius: 999px;
}

/* 产品标签：浅色药丸，一行一个不换行，多了自己省略 */
.db__tags {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 0;
  margin: 2px 0 0;
  overflow: hidden;
  font-size: 11px;
  color: var(--dp-sub);
  list-style: none;

  li {
    /*
     * flex: none 必须显式写：li 是 column flex 的子项，默认 flex-shrink: 1，
     * 卡片高度不够时 11 条标签会被压成每行 7px，文字只剩上半截。
     */
    flex: none;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

/* ============ 场景步骤 ============ */
.db__steps {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
  padding: 0;
  margin: 2px 0 0;
  overflow: hidden;
  list-style: none;

  li {
    display: flex;
    gap: 7px;
    align-items: baseline;
  }
}

.db__step-no {
  flex: none;
  width: 14px;
  height: 14px;

  /* 9px 是文件里最后一处 < 10px 的客户可见字号（场景步骤序号），一并提到 10px */
  font-size: 10px;
  font-weight: 700;
  line-height: 14px;
  color: var(--dp-accent);
  text-align: center;
  border: 1px solid color-mix(in srgb, var(--dp-accent) 45%, transparent);
  border-radius: 999px;
}

.db__step-text {
  font-size: 11px;
  line-height: 1.5;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ============ 设备表 ============ */
.db__table {
  width: 100%;
  margin-top: 2px;
  font-size: 10.5px;
  border-collapse: collapse;
  table-layout: fixed;

  th,
  td {
    padding: 3px 5px;
    overflow: hidden;
    text-align: left;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  th {
    font-weight: 500;
    color: var(--dp-sub);
    border-bottom: 1px solid color-mix(in srgb, var(--dp-text) 14%, transparent);
  }

  td {
    border-bottom: 1px solid color-mix(in srgb, var(--dp-text) 7%, transparent);
  }

  .is-name {
    width: 44%;
  }

  .is-room {
    width: 26%;
  }

  .is-state {
    width: 30%;
  }
}

/* ============ 户型 ============ */
.db__floorplan {
  display: flex;
  flex: 1;
  gap: 12px;
  min-height: 0;
}

.db__plan {
  display: flex;
  /* 图给 2、图例给 1：户型是这一页的主角，图例只是对照用 */
  flex: 2;
  align-items: center;
  justify-content: center;
  min-width: 0;
  overflow: hidden;
  background: var(--dp-surface);
  border: 1px solid color-mix(in srgb, var(--dp-text) 8%, transparent);
  border-radius: 10px;
}

/* 渲染图容器：比例跟着原图走，点位百分比定位才准 */
.db__plan-wrap {
  position: relative;
  max-width: 100%;
  max-height: 100%;
  aspect-ratio: 1536 / 1024;
  margin: auto;
  overflow: hidden;
  border-radius: 8px;
}

.db__render {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: fill;
}

/*
 * 深色主题：把浅色户型图压暗，而不是换一张深色图
 *
 * 深色版那张是**单独生成**的，不是浅色版的滤镜结果 —— AI 出图每次布局都会变
 * （实测浅色版卧室在右上、深色版在左上），而点位坐标只能按一张图算，
 * 换图就必然错位。一张图 + CSS 滤镜：结构 100% 一致，坐标永远对得上。
 *
 * brightness 0.68 是试出来的：再暗墙和家具糊成一块；
 * 保留 0.92 饱和度是因为完全降饱和会让木地板变成水泥地。
 */
.db__render.is-dark-filter {
  filter: brightness(0.68) saturate(0.92) contrast(1.04);
}

/*
 * 点位：设备图标圆 + 编号角标
 *
 * 尺寸按「14 个点不打架」定：圆 20px、图标 12px、角标 9px。
 * 圆再大就会盖住房间名，再小图标就看不清是灯还是窗帘。
 */
.db__pin {
  position: absolute;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  color: var(--color-palette-ffffff);
  background: color-mix(in srgb, var(--dp-accent) 88%, var(--color-palette-000000));
  border: 1.5px solid var(--color-palette-ffffff);
  border-radius: 999px;
  box-shadow: 0 1px 4px rgb(0 0 0 / 35%);
  transform: translate(-50%, -50%);
  /* transform 也要过渡，否则 hover 放大是瞬间跳的，像卡了一下 */
  transition: transform 160ms cubic-bezier(0.2, 0.8, 0.2, 1),
    box-shadow 240ms cubic-bezier(0.2, 0.8, 0.2, 1),
    background-color 240ms cubic-bezier(0.2, 0.8, 0.2, 1);
}

/* 开着的设备：外圈发光。静态效果，不做呼吸 —— 无限闪烁在印刷稿里没意义，也晃眼 */
/*
 * 开着的设备：外圈发光 + 底色提亮
 *
 * 偏移量不能用 inset —— 图钉是 20px 圆，inset 光会糊在图标上。
 * 用两层实心外环（0 0 0 Npx）在纸面上也能印出来，比模糊阴影可靠。
 */
.db__pin.is-on {
  background: color-mix(in srgb, var(--dp-accent) 100%, var(--color-palette-000000));
  border-color: color-mix(in srgb, var(--dp-accent) 40%, var(--color-palette-ffffff));
  box-shadow:
    0 0 0 2.5px color-mix(in srgb, var(--dp-accent) 55%, transparent),
    0 0 0 4px color-mix(in srgb, var(--dp-accent) 18%, transparent),
    0 1px 6px rgb(0 0 0 / 45%);
}

.db__pin-ico {
  pointer-events: none;
}

/*
 * 动效降级
 *
 * 打印时要的是「最终完整帧」，任何过渡/发光环都可能在纸上变成灰块或半截；
 * 系统设了「减少动态效果」的用户也不该被发光晃到。两处都收敛到静态。
 */
@media print {
  .db__pin {
    transition: none;
    transform: translate(-50%, -50%);
    box-shadow: 0 0 0 1px rgb(0 0 0 / 45%);
  }

  /* 打印时不带交互态：纸上不该出现「正在选中某个点位」的高亮 */
  .db__pin.is-picked {
    box-shadow: 0 0 0 1px rgb(0 0 0 / 45%);
  }

  .db__legend li.is-picked {
    background: none;
    border-left-color: transparent;
  }

  .db__pin.is-on {
    box-shadow: 0 0 0 1px rgb(0 0 0 / 45%);
  }
}

@media (prefers-reduced-motion: reduce) {
  .db__pin {
    transition: none;
  }

  /* 关掉放大，只留描边变化 */
  .db__pin:hover {
    transform: translate(-50%, -50%);
  }

  .db__legend li {
    transition: none;
  }
}

/*
 * 编号角标：压在圆的右上，白底深字，任何底色上都读得清
 *
 * 8px 在手机上（390 宽）是「看得见但读不出」，客户要放大才认得出几号点位；
 * 提到 10px 后角标盒同步从 12px 抬到 13px（行高/最小宽度一起动），
 * 否则字会把白底顶破。圆点仍是 20px —— 不动圆的尺寸，14 个点才不会互相压住。
 */
.db__pin-no {
  position: absolute;
  top: -6px;
  right: -7px;
  min-width: 13px;
  padding: 0 3px;
  font-size: 10px;
  font-style: normal;
  font-weight: 700;
  line-height: 13px;
  color: var(--color-palette-1f1f1f);
  text-align: center;
  background: var(--color-palette-ffffff);
  border-radius: 999px;
  box-shadow: 0 1px 2px rgb(0 0 0 / 30%);
}

/* 清单行：跟图上点位联动高亮 */
.db__legend li {
  padding: 0 4px;
  border-left: 2px solid transparent;
  border-radius: 3px;
  transition: background-color 180ms cubic-bezier(0.2, 0.8, 0.2, 1),
    border-left-color 180ms cubic-bezier(0.2, 0.8, 0.2, 1);

  &.is-picked {
    background: color-mix(in srgb, var(--dp-accent) 9%, transparent);
    border-left-color: var(--dp-accent);
  }
}

/* 清单里的小图标：跟文字同色系，不抢产品和房间名 */
.db__legend-ico {
  flex: none;
  color: var(--dp-sub);
}

/*
 * 状态标签
 *
 * 「开」用强调色实心、其余用浅底 —— 客户扫一眼就知道哪几台在开。
 * 不只靠颜色：文字里本身就写了「开 · 60%」/「关」，色觉障碍也读得出。
 */
.db__legend-state {
  flex: none;
  padding: 0 5px;
  margin-left: auto;

  /* 9.5px 在手机上读不出「开 · 60%」，提到 10.5px；行高保持 15px，图例总高不变 */
  font-size: 10.5px;
  line-height: 15px;
  color: var(--dp-sub);
  white-space: nowrap;
  background: color-mix(in srgb, var(--dp-text) 7%, transparent);
  border-radius: 4px;

  &.is-on {
    color: var(--color-palette-ffffff);
    background: var(--dp-accent);
  }
}

/*
 * 图例：单列 + 行距均分
 *
 * 走过三次弯路，结论是**单列**：
 *   1. `align-content: start` 两列 → 14 项挤在上半截，下半空一大块；
 *   2. `space-between` 两列 → 铺满了，但每列只有 ~140px，
 *      产品名（「示例Mesh双色温灯带控制器Ultra」）全被截成「3164款筒灯...」，
 *      房间名换行，状态标签再挤一下就掉出去了；
 *   3. 单列 + `space-between` → 一行放得下完整产品名 + 房间 + 状态，行距拉开后
 *      14 行正好跟左边的户型图等高。
 */
.db__legend {
  display: flex;
  flex: 1;
  /*
   * min-width: 0 是必须的：行内是 nowrap 的产品名 + 房间名 + 状态标签，
   * flex 子项默认 min-width: auto，点位一多（实测 32 条）整列会被最小内容宽度顶宽，
   * 状态标签跑到页面右边缘之外。允许收缩后产品名先省略，标签留在版心里。
   */
  min-width: 0;
  flex-direction: column;
  justify-content: space-between;
  padding: 4px 2px;
  margin: 0;
  /*
   * 点位多到一列放不下时必须能滚：原来是 overflow: hidden，
   * 35 条只能看到 9 条，客户以为方案就这几个点位。
   */
  overflow-x: hidden;
  overflow-y: auto;
  font-size: 10.5px;
  list-style: none;

  li {
    display: flex;
    flex: none;
    gap: 5px;
    align-items: baseline;
    min-height: 0;
    padding: 0;
  }
}

.db__legend-no {
  flex: none;
  width: 14px;
  font-variant-numeric: tabular-nums;
  color: var(--dp-accent);
}

/*
 * 产品名：单列下基本放得下，仍留省略号兜底
 *
 * flex-shrink 要允许收缩 —— 不让收的话超长名字会把房间名和状态顶出容器，
 * 而 `overflow: hidden` 在外面，被顶出去的部分是直接消失，不是省略号。
 */
.db__legend-name {
  flex: 0 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/*
 * 房间名紧跟产品名，不再靠右
 *
 * 状态标签也要靠右，两个 margin-left:auto 会平分空白 ——
 * 房间名被挤到中间、状态贴最右，一行里出现两个孤立的对齐点，看着像串行。
 * 让状态独占靠右，房间名就跟在产品名后面。
 */
.db__legend-room {
  flex: none;
  margin-left: 0;

  /* 9.5 → 11px：房间名是图例里最需要「一眼对上房型」的一列，比状态高一档 */
  font-size: 11px;
  color: var(--dp-sub);
  white-space: nowrap;
}

/*
 * ============ 屏幕态：页框高度固定时不许静默裁内容 ============
 *
 * 桌面分享页的页框是严格 16:9（ShareDeck 的 .sdk__sheet），数据块拿到的剩余高度
 * 只有 447px；设备总览 4 张卡的天然高度是 516px，`overflow: hidden` 会把最后一排
 * 「卫生间」那条切在页脚上方且不报错 —— 客户以为方案就这几台。
 *
 * 屏幕态改成可纵向滚动（内容没超时不会出现滚动条，版式一个像素都不变）。
 * 打印态**保持 overflow: hidden**：纸上每页必须严格 186mm，超高靠 @page 分页，
 * 用 overflow:auto 会把超出的内容变成不可见的滚动内容，等于凭空少一页。
 */
@media screen {
  .db {
    overflow-y: auto;
  }
}

/* ============ 窄屏 ============ */
@media (max-width: 860px) {
  /* 手机上 3 列会把房间卡压成一条，改成单列自然高度 */
  .db__grid {
    flex: none;

    &.is-2,
    &.is-3 {
      grid-template-columns: minmax(0, 1fr);
      grid-auto-rows: auto;
    }

    &.is-scenes {
      grid-template-columns: minmax(0, 1fr);
      grid-auto-rows: auto;
    }
  }

  .db__floorplan {
    flex-direction: column;
    min-height: 220px;
  }

  .db__legend {
    /*
     * 这里原来写了 grid-template-columns: repeat(2, …) —— 但 .db__legend 是
     * display: flex，grid 属性对它完全无效；再叠一个 max-height: 140px +
     * overflow: hidden，等于 35 条只能露出 9 条，还滚不动。
     * 现在：保持单列（长产品名才放得下），限高但可滚动，全部 35 条都能翻到。
     */
    flex: none;
    max-height: 42vh;
    overflow-y: auto;
  }
}
</style>
