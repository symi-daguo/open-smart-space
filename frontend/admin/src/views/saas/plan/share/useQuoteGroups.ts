/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 报价清单的分组与聚合
 *
 * <h3>为什么单独抽出来</h3>
 * 组件本身已经有表格 + 汇总 + 切换 + 折叠，逻辑再堆进去就过 300 行了。
 * 而且这套聚合规则（按产品合并同型号、按房间再分一层）是**业务口径**，
 * 和渲染没关系 —— 抽出来以后改口径不用碰模板，也方便单测。
 *
 * <h3>金额一律取后端汇总</h3>
 * 设备小计 / 安装费 / 调试费 / 应收都由后端按方案配置算好（和门店报价单同源）。
 * 这里只做「拆行」和「求和校验」，**不重新发明金额** ——
 * 前端再算一遍就是两个口径，改个配置两边对不上，客户拿着册子来问就没法解释。
 */
import { computed, type Ref } from 'vue'

/** 表格里的一行（同型号已合并） */
export interface QuoteRow {
  name: string
  qty: number
  price: number
  amount: number
}

/** 按房间分组后的一组 */
export interface RoomGroup {
  id: string
  name: string
  /** 这组下的产品行 */
  rows: QuoteRow[]
  /** 这组的设备台数 */
  qty: number
  /** 这组的小计 */
  amount: number
}

/** 从点位里取产品名：常带「主名|型号」后缀，表格只留主名 */
const productNameOf = (item: any): string => {
  const raw = String(item?.productName || '未命名产品')
  return raw.split('|')[0].trim()
}

/** 一个点位的数量、单价、小计 */
const amountOf = (item: any) => {
  const qty = Number(item?.quantity) || 1
  const price = Number(item?.finalPrice ?? item?.originPrice ?? 0)
  const amount = Number(item?.amount ?? price * qty)
  return { qty, price, amount }
}

/** 把一批点位按产品名合并 */
const mergeByProduct = (items: any[]): QuoteRow[] => {
  const map = new Map<string, QuoteRow>()
  for (const it of items) {
    const name = productNameOf(it)
    const { qty, price, amount } = amountOf(it)
    const hit = map.get(name)
    if (hit) {
      hit.qty += qty
      hit.amount += amount
    } else {
      map.set(name, { name, qty, price, amount })
    }
  }
  // 金额大的排前面：客户最关心的是大头
  return [...map.values()].sort((a, b) => b.amount - a.amount)
}

export const useQuoteGroups = (plan: Ref<any>, quoteData: Ref<any>) => {
  /** 所有楼层所有点位拍平 */
  const planItems = computed<any[]>(() => {
    const out: any[] = []
    for (const fp of plan.value?.floorplans || []) {
      for (const it of fp.items || []) {
        out.push(it)
      }
    }
    return out
  })

  /** 房间 id → 名称（跨楼层取第一份，重名不影响） */
  const roomNames = computed<Record<string, string>>(() => {
    const map: Record<string, string> = {}
    for (const fp of plan.value?.floorplans || []) {
      for (const r of fp.rooms || []) {
        if (r?.id != null) {
          map[String(r.id)] = r.name || '未命名空间'
        }
      }
    }
    return map
  })

  /** 按产品（全屋合并，用于「按产品」视图） */
  const rows = computed<QuoteRow[]>(() => mergeByProduct(planItems.value))

  /**
   * 按房间分组
   *
   * <p>客户看完报价第一句常常是「客厅怎么这么贵」—— 按产品排他看不出哪个房间花得多。
   * 分组后再给每组一个小计，这个问题当场就有答案。
   *
   * <p>没有 roomId 的点位归到「未分配空间」，不丢行（宁可难看也不能少算）。
   */
  const roomGroups = computed<RoomGroup[]>(() => {
    const buckets = new Map<string, any[]>()
    for (const it of planItems.value) {
      const key = it?.roomId == null ? '__none__' : String(it.roomId)
      const list = buckets.get(key)
      if (list) {
        list.push(it)
      } else {
        buckets.set(key, [it])
      }
    }
    const groups: RoomGroup[] = []
    for (const [key, items] of buckets) {
      const merged = mergeByProduct(items)
      groups.push({
        id: key,
        name: key === '__none__' ? '未分配空间' : roomNames.value[key] || '未命名空间',
        rows: merged,
        qty: merged.reduce((s, r) => s + r.qty, 0),
        amount: merged.reduce((s, r) => s + r.amount, 0)
      })
    }
    // 花得多的房间排前面
    return groups.sort((a, b) => b.amount - a.amount)
  })

  const totalCount = computed(() => quoteData.value?.itemCount || planItems.value.length)
  const sumOfRows = computed(() => rows.value.reduce((s, r) => s + r.amount, 0))

  const totalAmount = computed(() => Number(quoteData.value?.totalAmount) || sumOfRows.value)
  const installFee = computed(() => Number(quoteData.value?.installFee) || 0)
  const debugFee = computed(() => Number(quoteData.value?.debugFee) || 0)
  const discount = computed(() => Number(quoteData.value?.discount) || 1)
  const discountAmount = computed(() => Number(quoteData.value?.discountAmount) || 0)

  /** 应收：优先取后端，拿不到时按「设备 + 安装 + 调试」兜底 */
  const finalAmount = computed(() => {
    const v = Number(quoteData.value?.finalAmount)
    return Number.isFinite(v) && v > 0 ? v : totalAmount.value + installFee.value + debugFee.value
  })

  const installLabel = computed(() => quoteData.value?.installFeeLabel || '')
  const debugLabel = computed(() => quoteData.value?.debugFeeLabel || '')
  const note = computed(
    () =>
      quoteData.value?.note ||
      '设备 + 安装 + 调试；辅材与特殊工艺另计，最终以门店正式报价单为准'
  )

  return {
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
  }
}
