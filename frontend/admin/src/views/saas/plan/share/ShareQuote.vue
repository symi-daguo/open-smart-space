<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <!--
    设备清单与报价

    放在演示区正下方而不是只塞进册子里：客户看完房子第一句一定问「多少钱」，
    原来册子第 8 页只写「以正式报价单为准」，滚到底也看不到数。

    两种视图：
      · 按房间 —— 客户视角，「客厅怎么这么贵」当场有答案（默认）
      · 按产品 —— 采购视角，同型号合并看总量
  -->
  <section v-if="show" class="sq">
    <header class="sq__head">
      <div class="sq__title">
        <Icon icon="mdi:receipt-text-outline" :size="18" />
        <span>设备清单与报价</span>
      </div>
      <div class="sq__sum">
        <span class="sq__count">{{ totalCount }} 台设备</span>
        <span class="sq__amount">{{ money(finalAmount) }}</span>
      </div>
    </header>

    <!-- 视图切换 -->
    <div class="sq__tabs">
      <button
        v-for="tab in TABS"
        :key="tab.key"
        class="sq__tab"
        :class="{ 'is-on': view === tab.key }"
        @click="view = tab.key"
      >
        {{ tab.label }}
      </button>
      <span class="sq__tabs-hint">{{ view === 'room' ? '按空间看谁花得多' : '同型号已合并' }}</span>
    </div>

    <!-- 按房间：分组 + 可折叠 -->
    <div v-if="view === 'room'" class="sq__groups">
      <div v-for="g in roomGroups" :key="g.id" class="sq__group">
        <button class="sq__group-head" @click="toggle(g.id)">
          <Icon
            :icon="isOpen(g.id) ? 'mdi:chevron-down' : 'mdi:chevron-right'"
            :size="16"
            class="sq__group-arrow"
          />
          <span class="sq__group-name">{{ g.name }}</span>
          <span class="sq__group-meta">{{ g.qty }} 台</span>
          <span class="sq__group-amount">{{ money(g.amount) }}</span>
        </button>
        <div v-show="isOpen(g.id)" class="sq__table">
          <div v-for="row in g.rows" :key="row.name" class="sq__tr sq__tr--sub">
            <span class="sq__c-name" :title="row.name">{{ row.name }}</span>
            <span class="sq__c-qty">{{ row.qty }}</span>
            <span class="sq__c-price">{{ money(row.price) }}</span>
            <span class="sq__c-amount">{{ money(row.amount) }}</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 按产品：全屋合并 -->
    <div v-else class="sq__table">
      <div class="sq__tr sq__tr--head">
        <span class="sq__c-name">产品</span>
        <span class="sq__c-qty">数量</span>
        <span class="sq__c-price">单价</span>
        <span class="sq__c-amount">小计</span>
      </div>
      <div v-for="row in rows" :key="row.name" class="sq__tr">
        <span class="sq__c-name" :title="row.name">{{ row.name }}</span>
        <span class="sq__c-qty">{{ row.qty }}</span>
        <span class="sq__c-price">{{ money(row.price) }}</span>
        <span class="sq__c-amount">{{ money(row.amount) }}</span>
      </div>
    </div>

    <!--
      汇总做成明细，不是一行「设备合计」

      客户拿到的是一张报价单，必须看得出钱花在哪：设备多少钱、安装多少钱、调试多少钱。
      口径说明（如「80 元/台 × 14 台」）直接来自后端计费方式，和方案配置页同源。
    -->
    <footer class="sq__foot">
      <div class="sq__line">
        <span>设备小计</span>
        <span>{{ money(totalAmount) }}</span>
      </div>
      <div class="sq__line">
        <span>安装费<em v-if="installLabel" class="sq__hint">{{ installLabel }}</em></span>
        <span>{{ money(installFee) }}</span>
      </div>
      <div class="sq__line">
        <span>调试费<em v-if="debugLabel" class="sq__hint">{{ debugLabel }}</em></span>
        <span>{{ money(debugFee) }}</span>
      </div>
      <div v-if="discountAmount > 0" class="sq__line sq__line--cut">
        <span>优惠（{{ (discount * 10).toFixed(1) }} 折）</span>
        <span>-{{ money(discountAmount) }}</span>
      </div>
      <div class="sq__line sq__line--final">
        <span>应收合计</span>
        <span class="sq__final">{{ money(finalAmount) }}</span>
      </div>
      <p class="sq__note">{{ note }}</p>
    </footer>
  </section>
</template>

<script setup lang="ts">
/**
 * 分享页的报价清单
 *
 * <p>聚合与金额口径全部在 `useQuoteGroups` 里（业务规则和渲染分开），
 * 这里只管视图状态：切哪种视图、哪些分组展开。
 */
import { computed, ref } from 'vue'
import { formatMoney } from '@/utils/format'
import { useQuoteGroups } from './useQuoteGroups'

const props = defineProps<{
  /** 方案数据：floorplans[].items[] 带 originPrice / finalPrice / amount */
  plan: any
  /** 册子报价页的汇总（totalAmount / installFee / finalAmount / discount / note） */
  quoteData?: any
  /** 分享设置里是否允许看价；关闭时整块不渲染（否则会显示一堆 0.00，比不显示更糟） */
  allowPrice?: boolean
}>()

const TABS = [
  { key: 'room' as const, label: '按房间' },
  { key: 'product' as const, label: '按产品' }
]

/** 默认按房间：客户看方案时关心的是「哪个空间花了多少」，不是「买了几种灯」 */
const view = ref<'room' | 'product'>('room')

const planRef = computed(() => props.plan)
const quoteRef = computed(() => props.quoteData)
const {
  rows,
  roomGroups,
  totalCount,
  totalAmount,
  installFee,
  debugFee,
  discount,
  discountAmount,
  finalAmount,
  installLabel,
  debugLabel,
  note
} = useQuoteGroups(planRef, quoteRef)

/**
 * 折叠状态：默认全部展开，客户不用先点一遍才能看到详情。
 * 用「记录被折叠的」而不是「记录展开的」，这样新增房间默认就是展开。
 */
const collapsed = ref<Set<string>>(new Set())
const isOpen = (id: string) => !collapsed.value.has(id)
const toggle = (id: string) => {
  const next = new Set(collapsed.value)
  if (next.has(id)) {
    next.delete(id)
  } else {
    next.add(id)
  }
  collapsed.value = next
}

const show = computed(() => props.allowPrice !== false && rows.value.length > 0)
const money = (v: any) => formatMoney(Number(v) || 0)
</script>

<style lang="scss" scoped src="./ShareQuote.scss"></style>
