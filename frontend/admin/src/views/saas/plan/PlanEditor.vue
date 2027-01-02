<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="visible"
    :title="planId ? '编辑方案 · ' + (form.planNo || '') : '新建方案'"
    width="min(1280px, calc(100vw - 24px))"
    top="4vh"
    :close-on-click-modal="false"
    append-to-body
    class="plan-dialog"
  >
    <div class="plan-editor" v-loading="loading">
      <!-- ============ 顶部：方案信息 ============ -->
      <div class="head-row">
        <el-input v-model="form.name" placeholder="方案名称，例如：大锅小区三居全屋智能" class="grow" />
        <el-select
          v-model="form.customerId"
          placeholder="联系人 / 手机号 / 公司名"
          filterable
          remote
          :remote-method="searchCustomer"
          :loading="customerLoading"
          class="w-260px"
          @change="onCustomerChange"
        >
          <el-option
            v-for="c in customerOptions"
            :key="c.id"
            :label="`${c.name}${c.projectName ? ' · ' + c.projectName : ''}`"
            :value="c.id"
          />
        </el-select>
        <el-input v-model="form.projectName" placeholder="项目名称" class="w-220px" />
        <el-select v-model="form.status" class="w-120px">
          <el-option v-for="(v, k) in PLAN_STATUS" :key="k" :label="v.label" :value="Number(k)" />
        </el-select>
      </div>

      <!-- ============ 折扣条 ============ -->
      <div class="discount-row">
        <span class="lbl">整单折扣</span>
        <el-slider
          v-model="discountPercent"
          :min="50"
          :max="100"
          :step="0.5"
          :format-tooltip="(v: number) => (v / 10).toFixed(1) + ' 折'"
          class="grow-discount"
          @change="runPreview"
        />
        <span class="discount-val">{{ (discountPercent / 10).toFixed(1) }} 折</span>
        <el-tooltip content="不参与打折的产品会按原价计入，折扣对其无效">
          <el-icon class="tip-icon"><QuestionFilled /></el-icon>
        </el-tooltip>
      </div>

      <!-- ============ 主体：左选品 / 右清单 ============ -->
      <div class="body-row">
        <!-- 左：产品选择 -->
        <div class="picker">
          <div class="picker-head">
            <el-input
              v-model="productKeyword"
              placeholder="搜索产品名称 / 型号"
              clearable
              size="default"
            >
              <template #prefix><Icon icon="ep:search" /></template>
            </el-input>
            <el-select v-model="filterCategory" placeholder="全部类别" clearable class="w-140px">
              <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </div>

          <div class="room-tabs">
            <span class="lbl">加入房间：</span>
            <el-tag
              v-for="(r, i) in form.rooms"
              :key="i"
              :effect="activeRoomIndex === i ? 'dark' : 'plain'"
              :type="activeRoomIndex === i ? 'primary' : 'info'"
              class="room-tag"
              closable
              @click="activeRoomIndex = i"
              @close="removeRoom(i)"
            >
              {{ r.name }}
            </el-tag>
            <el-input
              v-model="newRoomName"
              size="small"
              placeholder="+ 新房间"
              class="new-room"
              @keyup.enter="addRoom"
            />
          </div>

          <div class="product-grid">
            <div
              v-for="p in filteredProducts"
              :key="p.id"
              class="product-card"
              @click="addProduct(p)"
            >
              <div class="p-name">{{ p.name }}</div>
              <div class="p-model">{{ p.model || '无型号' }}</div>
              <div class="p-price">
                <span class="p-market">{{ formatMoney(p.marketPrice) }}</span>
                <span v-if="p.allowDiscount === false" class="p-nodiscount">不打折</span>
              </div>
            </div>
            <el-empty v-if="filteredProducts.length === 0" description="没有匹配的产品" :image-size="60" />
            <div v-else-if="productsTruncated" class="picker-hint">
              只显示前 {{ PRODUCT_PAGE_LIMIT }} 个，输入名称 / 型号 / 条码缩小范围
            </div>
          </div>
        </div>

        <!-- 右：清单 -->
        <div class="cart">
          <div class="cart-head">
            <span>配置清单</span>
            <span class="cart-count">共 {{ form.items.length }} 行</span>
          </div>

          <div class="cart-body">
            <template v-for="(room, ri) in form.rooms" :key="ri">
              <div v-if="itemsOfRoom(ri).length" class="room-group">
                <div class="room-title">
                  {{ room.name }}
                  <span class="room-sub">{{ roomSubtotal(ri) }}</span>
                </div>
                <div v-for="(it, idx) in itemsOfRoom(ri)" :key="it.uid" class="cart-line">
                  <div class="line-main">
                    <div class="line-name">
                      {{ it.productName }}
                      <el-tag v-if="it.isGift" size="small" type="success" effect="plain">赠送</el-tag>
                    </div>
                    <div class="line-price">
                      <span v-if="it.finalPrice != null && it.finalPrice !== it.originPrice" class="strike">
                        {{ formatMoney(it.originPrice) }}
                      </span>
                      <span class="now">{{ formatMoney(it.finalPrice ?? it.originPrice) }}</span>
                      <span class="unit">/{{ it.unit || '个' }}</span>
                    </div>
                  </div>
                  <div class="line-ops">
                    <el-input-number
                      v-model="it.quantity"
                      :min="1"
                      :max="999"
                      size="small"
                      :controls="false"
                      class="qty-input"
                      @change="runPreview"
                    />
                    <el-checkbox v-model="it.isGift" size="small" @change="runPreview">赠</el-checkbox>
                    <span class="line-amount">{{ formatMoney(it.amount ?? 0) }}</span>
                    <el-button link type="danger" size="small" @click="removeItem(ri, idx)">
                      <Icon icon="ep:delete" />
                    </el-button>
                  </div>
                </div>
              </div>
            </template>

            <div v-if="unassignedItems.length" class="room-group">
              <div class="room-title">未分配房间</div>
              <div v-for="(it, idx) in unassignedItems" :key="it.uid" class="cart-line">
                <div class="line-main">
                  <div class="line-name">{{ it.productName }}</div>
                  <div class="line-price">
                    <span class="now">{{ formatMoney(it.finalPrice ?? it.originPrice) }}</span>
                  </div>
                </div>
                <div class="line-ops">
                  <el-input-number v-model="it.quantity" :min="1" size="small" :controls="false" class="qty-input" @change="runPreview" />
                  <span class="line-amount">{{ formatMoney(it.amount ?? 0) }}</span>
                  <el-button link type="danger" size="small" @click="removeItem(-1, idx)">
                    <Icon icon="ep:delete" />
                  </el-button>
                </div>
              </div>
            </div>

            <el-empty v-if="form.items.length === 0" description="从左侧点产品加入清单" :image-size="70" />
          </div>
        </div>
      </div>

      <!-- ============ 底部：金额汇总 ============ -->
      <div class="footer-sum">
        <div class="sum-item">
          <span class="k">折前总额</span>
          <span class="v">¥{{ fmt(preview.totalAmount) }}</span>
        </div>
        <div class="sum-item">
          <span class="k">优惠</span>
          <span class="v minus">-¥{{ fmt(preview.discountAmount) }}</span>
        </div>
        <div class="sum-item">
          <span class="k">附加费</span>
          <span class="v">¥{{ fmt(preview.surchargeAmount) }}</span>
        </div>
        <div class="sum-item final">
          <span class="k">应付合计</span>
          <span class="v">¥{{ fmt(preview.finalAmount) }}</span>
        </div>
      </div>

      <!-- 配单配置的毛利率预警：只提示，不阻断保存（后端算价时不改金额） -->
      <div v-if="preview.warn" class="gross-warn">
        <el-icon><WarningFilled /></el-icon>
        <span>{{ preview.warnMessage }}</span>
      </div>
    </div>

    <template #footer>
      <span v-if="errorMsg" class="err-tip">{{ errorMsg }}</span>
      <el-button @click="visible = false">再想想</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存方案</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, reactive, computed, nextTick, watch, onBeforeUnmount } from 'vue'
import { QuestionFilled, WarningFilled } from '@element-plus/icons-vue'
import { PLAN_STATUS, getPlan, createPlan, updatePlan, previewPlan } from '@/api/saas/plan'
import { getCustomerPage } from '@/api/saas/customer'
import { getProductSimpleList, getCategoryList } from '@/api/saas/product'
import { useUserStore } from '@/store/modules/user'
import { formatMoney, formatAmount } from '@/utils/format'

defineOptions({ name: 'PlanEditor' })

const emit = defineEmits(['success'])
const message = useMessage()
const userStore = useUserStore()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const planId = ref<string>()
const errorMsg = ref('')

const products = ref<any[]>([])
const categories = ref<any[]>([])
const customerOptions = ref<any[]>([])
const customerLoading = ref(false)

const productKeyword = ref('')
const filterCategory = ref<string>()
const activeRoomIndex = ref(0)
const newRoomName = ref('')
const discountPercent = ref(100)

let uidSeed = 1

const emptyForm = () => ({
  id: undefined as string | undefined,
  // 归属门店不再写死 101：后端缺省会按登录用户的部门落库，
  // 写死会让所有方案堆在同一个 dept 下，按门店筛选互相看不见
  deptId: userStore.user?.deptId || undefined,
  customerId: undefined as string | undefined,
  projectName: '',
  planNo: '',
  name: '',
  description: '',
  status: 1,
  rooms: [{ name: '客厅', sort: 1 }] as any[],
  items: [] as any[]
})

const form = ref<any>(emptyForm())

const preview = reactive<any>({
  totalAmount: 0,
  productAmount: 0,
  surchargeAmount: 0,
  finalAmount: 0,
  discountAmount: 0,
  // 配单配置的最低毛利率预警：只作提示，保存不会被拦
  warn: false,
  warnMessage: '',
  grossRate: null
})

/**
 * 选品列表：**按关键字向服务端要**，不再一次性拉全量
 *
 * 产品库有 1.2 万条 SKU（原系统搬过来的），全量 JSON 首屏就能把浏览器打挂。
 * 服务端固定返回最多 200 条，所以这里只做类别筛选（类别少，前端筛没问题）。
 */
const PRODUCT_PAGE_LIMIT = 200
const productsTruncated = ref(false)
let searchTimer: ReturnType<typeof setTimeout> | undefined

const loadProducts = async () => {
  const kw = productKeyword.value.trim()
  const list = await getProductSimpleList({ keyword: kw || undefined, limit: PRODUCT_PAGE_LIMIT })
  products.value = list || []
  productsTruncated.value = (list || []).length >= PRODUCT_PAGE_LIMIT
}

/** 输入停顿 300ms 再发请求，避免每敲一个字都打一次接口 */
watch(productKeyword, () => {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(loadProducts, 300)
})

onBeforeUnmount(() => {
  if (searchTimer) clearTimeout(searchTimer)
})

const filteredProducts = computed(() => {
  if (!filterCategory.value) return products.value
  return products.value.filter((p) => p.categoryId === filterCategory.value)
})

const unassignedItems = computed(() => form.value.items.filter((it: any) => it.roomIndex < 0))

const itemsOfRoom = (ri: number) => form.value.items.filter((it: any) => it.roomIndex === ri)

const roomSubtotal = (ri: number) => {
  const sum = itemsOfRoom(ri).reduce((s: number, it: any) => s + Number(it.amount || 0), 0)
  return formatMoney(sum)
}

const fmt = (v: any) => formatAmount(v)

/** 打开编辑器 */
const open = async (id?: string) => {
  visible.value = true
  errorMsg.value = ''
  loading.value = true
  form.value = emptyForm()
  form.value.items = []
  discountPercent.value = 100
  activeRoomIndex.value = 0
  try {
    // 类别只加载一次（数量少）；产品改成按需搜索，不再一次性拉全量
    if (categories.value.length === 0) {
      categories.value = await getCategoryList()
    }
    await loadProducts()
    // 客户默认拉一页
    if (customerOptions.value.length === 0) {
      await searchCustomer('')
    }
    if (id) {
      planId.value = id
      const d = await getPlan(id)
      form.value = {
        ...d,
        rooms: (d.rooms || []).map((r: any) => ({ name: r.name, sort: r.sort })),
        items: (d.items || []).map((it: any) => {
          // 后端返回的是 roomId，前端要转成 roomIndex
          const idx = (d.rooms || []).findIndex((r: any) => r.id === it.roomId)
          return {
            uid: uidSeed++,
            productId: it.productId,
            productName: it.productName,
            unit: it.unit,
            quantity: it.quantity,
            originPrice: it.originPrice,
            finalPrice: it.finalPrice,
            amount: it.amount,
            // is_gift 在库里是 smallint（0/1），JDBC 映射成 Boolean 时给的是 true/false，
            // 但历史数据/直接改库的情况可能拿到 1/0，统一归一化成布尔再绑 checkbox
            isGift: it.isGift === true || it.isGift === 1 || it.isGift === '1',
            remark: it.remark,
            roomIndex: idx >= 0 ? idx : -1
          }
        })
      }
      discountPercent.value = Number(d.discount || 1) * 100
    } else {
      planId.value = undefined
    }
    await nextTick()
    await runPreview()
  } finally {
    loading.value = false
  }
}
defineExpose({ open })

const searchCustomer = async (kw: string) => {
  customerLoading.value = true
  try {
    // 纯数字按手机号查：后端 name 走 LOWER(name) LIKE，输手机号永远查不到人
    const k = (kw || '').trim()
    const d = await getCustomerPage({
      pageNo: 1,
      pageSize: 20,
      ...(/^\d{6,}$/.test(k) ? { phone: k } : { name: k || undefined })
    })
    customerOptions.value = d.list || []
  } finally {
    customerLoading.value = false
  }
}

const onCustomerChange = (id: number) => {
  const c = customerOptions.value.find((x) => x.id === id)
  if (c && !form.value.projectName) {
    form.value.projectName = c.projectName || ''
  }
  if (c && !form.value.name) {
    form.value.name = (c.projectName || c.name) + ' 智能方案'
  }
}

const addRoom = () => {
  const n = newRoomName.value.trim()
  if (!n) return
  if (form.value.rooms.some((r: any) => r.name === n)) {
    message.warning('房间已存在')
    return
  }
  form.value.rooms.push({ name: n, sort: form.value.rooms.length + 1 })
  activeRoomIndex.value = form.value.rooms.length - 1
  newRoomName.value = ''
}

const removeRoom = (i: number) => {
  const removed = form.value.items.filter((it: any) => it.roomIndex === i)
  if (removed.length) {
    message.warning('该房间还有产品，请先移走')
    return
  }
  form.value.rooms.splice(i, 1)
  // 重新映射 roomIndex
  form.value.items.forEach((it: any) => {
    if (it.roomIndex > i) it.roomIndex--
  })
  if (activeRoomIndex.value >= form.value.rooms.length) {
    activeRoomIndex.value = Math.max(0, form.value.rooms.length - 1)
  }
}

const addProduct = async (p: any) => {
  const ri = activeRoomIndex.value
  form.value.items.push({
    uid: uidSeed++,
    productId: p.id,
    productName: p.name,
    unit: p.unit,
    quantity: 1,
    originPrice: p.marketPrice,
    finalPrice: p.marketPrice,
    amount: p.marketPrice,
    isGift: false,
    remark: '',
    roomIndex: form.value.rooms.length ? ri : -1
  })
  await runPreview()
}

const removeItem = async (ri: number, idx: number) => {
  const list = ri < 0 ? unassignedItems.value : itemsOfRoom(ri)
  const target = list[idx]
  const i = form.value.items.indexOf(target)
  if (i >= 0) form.value.items.splice(i, 1)
  await runPreview()
}

/** 调后端算价（前端不重复实现价格规则） */
const runPreview = async () => {
  if (!form.value.items.length) {
    preview.totalAmount = 0
    preview.productAmount = 0
    preview.surchargeAmount = 0
    preview.finalAmount = 0
    preview.discountAmount = 0
    preview.warn = false
    preview.warnMessage = ''
    errorMsg.value = ''
    return
  }
  try {
    const payload = buildPayload()
    const d = await previewPlan(payload)
    Object.assign(preview, {
      totalAmount: d.totalAmount,
      productAmount: d.productAmount,
      surchargeAmount: d.surchargeAmount,
      finalAmount: d.finalAmount,
      discountAmount: d.discountAmount,
      warn: d.warn === true,
      warnMessage: d.warnMessage || '',
      grossRate: d.grossRate ?? null
    })
    // 把后端算出的行金额回填，保证界面显示与保存一致
    const lines = d.items || []
    form.value.items.forEach((it: any, i: number) => {
      const l = lines[i]
      if (l) {
        it.finalPrice = l.finalPrice
        it.amount = l.amount
      }
    })
    errorMsg.value = ''
  } catch (e: any) {
    // 最低零售价被击穿时后端会拒绝，这里把原话显示出来
    errorMsg.value = e?.msg || '算价失败'
  }
}

const buildPayload = () => ({
  id: planId.value,
  deptId: form.value.deptId,
  customerId: form.value.customerId,
  projectName: form.value.projectName,
  name: form.value.name,
  description: form.value.description,
  status: form.value.status,
  discount: discountPercent.value / 100,
  rooms: form.value.rooms.map((r: any, i: number) => ({ name: r.name, sort: i + 1 })),
  items: form.value.items.map((it: any) => ({
    roomIndex: it.roomIndex,
    productId: it.productId,
    quantity: it.quantity,
    isGift: !!it.isGift,
    remark: it.remark
  }))
})

const submit = async () => {
  if (!form.value.name) {
    message.warning('请填方案名称')
    return
  }
  if (!form.value.customerId) {
    message.warning('请选择客户')
    return
  }
  if (!form.value.items.length) {
    message.warning('清单是空的')
    return
  }
  if (errorMsg.value) {
    message.warning('金额校验未通过，请先调整')
    return
  }
  saving.value = true
  try {
    const payload = buildPayload()
    if (planId.value) {
      await updatePlan(payload)
      message.success('方案已更新')
    } else {
      const id = await createPlan(payload)
      planId.value = id
      message.success('方案已保存')
    }
    emit('success')
    visible.value = false
  } finally {
    saving.value = false
  }
}
</script>

<style lang="scss" scoped>
.plan-editor {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* 顶部一行 */
.head-row {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;

  .grow {
    flex: 1;
    min-width: 240px;
  }
}

/* 折扣条 */
.discount-row {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px 16px;
  background: var(--surface-subtle);
  border: 1px solid var(--color-palette-eceafd);
  border-radius: 8px;

  .lbl {
    font-size: 13px;
    color: var(--text-regular, var(--color-palette-4a4a5c));
    white-space: nowrap;
  }

  .grow-discount {
    flex: 1;
    min-width: 160px;
  }

  .discount-val {
    font-size: 16px;
    font-weight: 600;
    color: var(--accent-text);
    font-variant-numeric: tabular-nums;
    min-width: 56px;
    text-align: right;
  }

  .tip-icon {
    color: var(--text-secondary);
    cursor: help;
  }
}

/* 主体两栏：宽屏左右、窄屏上下 */
.body-row {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;

  @media (max-width: 1100px) {
    grid-template-columns: 1fr;
  }
}

/* 左：选品 */
.picker {
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 420px;
}

.picker-head {
  display: flex;
  gap: 8px;
}

.room-tabs {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;

  .lbl {
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
    white-space: nowrap;
  }

  .room-tag {
    cursor: pointer;
    user-select: none;
  }

  .new-room {
    width: 92px;
  }
}

.picker-hint {
  grid-column: 1 / -1;
  font-size: 11px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
  text-align: center;
  padding: 4px 0 4px;
}

.product-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 8px;
  overflow-y: auto;
  max-height: 360px;
  padding-right: 4px;
}

.product-card {
  padding: 12px 12px;
  border: 1px solid var(--border-light, var(--color-palette-f2f2f7));
  border-radius: 8px;
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, transform 0.15s ease;

  &:hover {
    border-color: var(--accent-text);
    box-shadow: 0 2px 10px rgba(33, 87, 172, 0.12);
    transform: translateY(-1px);
  }

  .p-name {
    font-size: 13px;
    font-weight: 500;
    color: var(--text-primary, var(--color-palette-1c1b2e));
    line-height: 1.35;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }

  .p-model {
    font-size: 11px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
    margin-top: 4px;
  }

  .p-price {
    margin-top: 8px;
    display: flex;
    align-items: center;
    gap: 8px;

    .p-market {
      font-size: 13px;
      font-weight: 600;
      color: var(--accent-text);
      font-variant-numeric: tabular-nums;
    }

    .p-nodiscount {
      font-size: 10px;
      color: var(--warning-text);
      border: 1px solid var(--color-palette-fde3b0);
      background: var(--state-warning-bg);
      border-radius: 4px;
      padding: 0 4px;
    }
  }
}

/* 右：清单 */
.cart {
  border: 1px solid var(--border-base, var(--color-palette-e8e8ef));
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  min-height: 420px;
  max-height: 520px;
}

.cart-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-light, var(--color-palette-f2f2f7));
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-1c1b2e));

  .cart-count {
    font-weight: 400;
    font-size: 12px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

.cart-body {
  flex: 1;
  overflow-y: auto;
  padding: 8px 12px 12px;
}

.room-group {
  margin-bottom: 12px;

  .room-title {
    display: flex;
    justify-content: space-between;
    font-size: 12px;
    font-weight: 600;
    color: var(--accent-text);
    padding: 8px 0 4px;
    border-bottom: 1px dashed var(--color-palette-eceafd);
    margin-bottom: 8px;

    .room-sub {
      font-weight: 500;
      color: var(--text-secondary, var(--color-palette-8a8a9e));
      font-variant-numeric: tabular-nums;
    }
  }
}

.cart-line {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px 0;
  border-bottom: 1px solid var(--color-palette-fafafc);

  .line-main {
    display: flex;
    justify-content: space-between;
    align-items: baseline;
    gap: 8px;
  }

  .line-name {
    font-size: 13px;
    color: var(--text-primary, var(--color-palette-1c1b2e));
    display: flex;
    align-items: center;
    gap: 8px;
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .line-price {
    font-size: 12px;
    white-space: nowrap;
    font-variant-numeric: tabular-nums;

    .strike {
      text-decoration: line-through;
      color: var(--text-secondary);
      margin-right: 4px;
    }

    .now {
      color: var(--text-primary, var(--color-palette-1c1b2e));
      font-weight: 500;
    }

    .unit {
      color: var(--text-secondary, var(--color-palette-8a8a9e));
      font-size: 11px;
    }
  }

  .line-ops {
    display: flex;
    align-items: center;
    gap: 8px;

    .qty-input {
      width: 52px;
    }

    .line-amount {
      margin-left: auto;
      font-size: 13px;
      font-weight: 600;
      color: var(--text-primary, var(--color-palette-1c1b2e));
      font-variant-numeric: tabular-nums;
    }
  }
}

/* 毛利率预警（配单配置）：只提示，不阻断保存 */
.gross-warn {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  padding: 8px 12px;
  font-size: 12px;
  color: var(--color-palette-b45309);
  background: var(--state-warning-bg);
  border: 1px solid var(--color-palette-fde68a);
  border-radius: 8px;
}

/* 底部汇总 */
.footer-sum {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 24px;
  padding: 12px 16px;
  background: var(--surface-subtle);
  border: 1px solid var(--color-palette-eceafd);
  border-radius: 8px;

  .sum-item {
    display: flex;
    flex-direction: column;
    align-items: flex-end;
    gap: 4px;

    .k {
      font-size: 11px;
      color: var(--text-secondary, var(--color-palette-8a8a9e));
    }

    .v {
      font-size: 15px;
      font-weight: 500;
      color: var(--text-primary, var(--color-palette-1c1b2e));
      font-variant-numeric: tabular-nums;

      &.minus {
        color: var(--success-text);
      }
    }

    &.final .v {
      font-size: 20px;
      font-weight: 700;
      color: var(--accent-text);
    }
  }
}

.err-tip {
  color: var(--el-color-danger);
  font-size: 12px;
  margin-right: auto;
  padding-left: 4px;
}

:deep(.el-dialog__body) {
  padding-top: 8px;
  max-height: 78vh;
  overflow-y: auto;
}
</style>
