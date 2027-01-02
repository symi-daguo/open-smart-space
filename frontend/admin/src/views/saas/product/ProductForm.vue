<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <el-dialog
    v-model="dialogVisible"
    :title="formType === 'create' ? '新增产品' : '编辑产品'"
    width="980px"
    :close-on-click-modal="false"
    append-to-body
  >
    <el-form
      ref="formRef"
      :model="formData"
      :rules="rules"
      label-width="104px"
      v-loading="formLoading"
    >
      <!-- ============ 基本信息 ============ -->
      <div class="section-title"><span class="bar"></span>基本信息</div>
      <el-row :gutter="20">
        <el-col :span="12">
          <el-form-item label="产品名称" prop="name">
            <el-input v-model="formData.name" placeholder="例如：零火智能开关（单键）" maxlength="128" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="产品型号" prop="model">
            <el-input v-model="formData.model" placeholder="例如：SW-01" maxlength="64" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="条码" prop="barcode">
            <el-input v-model="formData.barcode" placeholder="唯一，用于扫码" maxlength="64" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="单位" prop="unit">
            <el-input v-model="formData.unit" placeholder="个 / 台 / 米 / 套" maxlength="16" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="类别" prop="categoryId">
            <el-select v-model="formData.categoryId" placeholder="请选择类别" clearable class="w-full">
              <el-option v-for="c in categoryList" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="品牌" prop="brandId">
            <el-select v-model="formData.brandId" placeholder="请选择品牌" clearable class="w-full">
              <el-option v-for="b in brandList" :key="b.id" :label="b.name" :value="b.id" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="产品系列" prop="seriesId">
            <el-select v-model="formData.seriesId" placeholder="请选择系列（可空）" clearable class="w-full">
              <el-option v-for="s in seriesList" :key="s.id" :label="s.name" :value="s.id" />
            </el-select>
          </el-form-item>
        </el-col>

        <!-- 点位图标：从图标库选，不是自己填 URL。
             设计器的点位按 icon_key 认图标，选库里的图标才能和方案对得上 -->
        <el-col :span="12">
          <el-form-item label="点位图标" prop="pointIconId">
            <el-select
              v-model="formData.pointIconId"
              placeholder="不选则设计器按点位类型兜底"
              clearable
              filterable
              class="w-full"
            >
              <el-option
                v-for="ic in iconOptions"
                :key="ic.id"
                :label="`${ic.name}（${ic.iconKey}）`"
                :value="ic.id"
              />
            </el-select>
          </el-form-item>
        </el-col>
      </el-row>

      <!-- ============ 照明默认参数（灯具类产品可选填；留空 = 产品未提供，设计器按兜底估算） ============ -->
      <div class="section-title">
        <span class="bar"></span>照明默认参数
        <span class="title-hint">灯具类产品填写，方案照度模拟按此取默认值；留空则按兜底估算</span>
      </div>
      <el-row :gutter="20">
        <el-col :span="12">
          <el-form-item label="光通量" prop="lightFluxLm">
            <el-input-number
              v-model="formData.lightFluxLm"
              data-testid="product-light-flux"
              :min="0"
              :step="50"
              :controls="false"
              placeholder="lm"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="功率" prop="powerW">
            <el-input-number
              v-model="formData.powerW"
              data-testid="product-power-w"
              :min="0"
              :step="1"
              :controls="false"
              placeholder="W"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="光束角" prop="beamAngleDeg">
            <el-input-number
              v-model="formData.beamAngleDeg"
              data-testid="product-beam-angle"
              :min="5"
              :max="180"
              :step="5"
              :controls="false"
              placeholder="°"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="色温" prop="colorTempK">
            <el-input-number
              v-model="formData.colorTempK"
              data-testid="product-color-temp"
              :min="2000"
              :max="10000"
              :step="100"
              :controls="false"
              placeholder="K"
              class="w-full"
            />
          </el-form-item>
        </el-col>
      </el-row>

      <!-- 可见范围：公开后产品会下发给所有代理商（公司产品库 / 客户产品库回落都用它）。
           只有平台租户有改范围的权限点，普通商户建的产品固定私有，前端不给他看这个开关 -->
      <el-row v-if="canSetScope" :gutter="20">
        <el-col :span="24">
          <el-form-item label="可见范围" prop="scope">
            <el-radio-group v-model="formData.scope">
              <el-radio :value="1">私有（仅本公司可见）</el-radio>
              <el-radio :value="2">公开（下发给所有代理商）</el-radio>
            </el-radio-group>
            <div class="form-tip">公开后，所有代理商在自己产品库里都能看到这个产品</div>
          </el-form-item>
        </el-col>
      </el-row>

      <!-- ============ 四层价格 ============ -->
      <div class="section-title">
        <span class="bar"></span>价格体系
        <span class="title-hint">最低零售价是报价的硬下限，不允许低于成本价</span>
      </div>
      <el-row :gutter="20">
        <el-col :span="12">
          <el-form-item label="市场价" prop="marketPrice">
            <el-input-number
              v-model="formData.marketPrice"
              :min="0"
              :precision="2"
              :controls="false"
              placeholder="对客户标价"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12" v-if="canViewCost">
          <el-form-item label="成本价" prop="costPrice">
            <el-input-number
              v-model="formData.costPrice"
              :min="0"
              :precision="2"
              :controls="false"
              placeholder="进货价"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="最低零售价" prop="minRetailPrice">
            <el-input-number
              v-model="formData.minRetailPrice"
              :min="0"
              :precision="2"
              :controls="false"
              placeholder="报价不得低于此价"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12" v-if="canViewCost">
          <el-form-item label="等级基准价" prop="levelBasePrice">
            <el-input-number
              v-model="formData.levelBasePrice"
              :min="0"
              :precision="2"
              :controls="false"
              placeholder="按价格等级取价"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="安装费" prop="installFee">
            <el-input-number
              v-model="formData.installFee"
              :min="0"
              :precision="2"
              :controls="false"
              placeholder="单独收取"
              class="w-full"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="调试费" prop="debugFee">
            <el-input-number
              v-model="formData.debugFee"
              :min="0"
              :precision="2"
              :controls="false"
              placeholder="单独收取"
              class="w-full"
            />
          </el-form-item>
        </el-col>
      </el-row>

      <!-- 实时毛利提示：填完价格立刻看到，避免定价拍脑袋。
           无成本查看权限时这段没有意义（成本价根本不下发），整块不渲染 -->
      <div v-if="canViewCost && formData.marketPrice" class="price-preview">
        <span>毛利额 <b>¥{{ grossAmount }}</b></span>
        <span>毛利率 <b :class="grossColorClass">{{ grossRate }}</b></span>
        <span v-if="priceWarning" class="warn">{{ priceWarning }}</span>
      </div>

      <!-- ============ 等级价 ============ -->
      <!-- 每个价格等级一行：留空 = 按「折扣率 × 最低零售价」自动算，填了就是手工覆盖。
           改等级折扣率时，未覆盖的产品会自动跟着变，覆盖过的保持原样 -->
      <div class="section-title">
        <span class="bar"></span>等级价
        <span class="title-hint">留空的按等级折扣自动算；填了就是该等级的手工价</span>
      </div>
      <el-form-item label-width="0">
        <ProductLevelPriceEditor ref="levelPriceRef" :product-id="formData.id" />
      </el-form-item>

      <!-- ============ 业务开关 ============ -->
      <div class="section-title">
        <span class="bar"></span>业务开关
        <span class="title-hint">影响报价、点位图与库存核销方式</span>
      </div>
      <div class="switch-grid">
        <div class="switch-item">
          <el-switch v-model="formData.showOnMap" />
          <span class="sw-label">点位图显示</span>
          <span class="sw-desc">方案设计时可在户型图上布点</span>
        </div>
        <div class="switch-item">
          <el-switch v-model="formData.allowDiscount" />
          <span class="sw-label">参与打折</span>
          <span class="sw-desc">关闭后整单折扣不影响此产品</span>
        </div>
        <div class="switch-item">
          <el-switch v-model="formData.countSurcharge" />
          <span class="sw-label">统计附加费</span>
          <span class="sw-desc">安装/调试费计入报价合计</span>
        </div>
        <div class="switch-item">
          <el-switch v-model="formData.enableSn" />
          <span class="sw-label">序列号管理</span>
          <span class="sw-desc">出库需登记 SN，用于售后追溯</span>
        </div>
        <div class="switch-item">
          <el-switch v-model="formData.enableBatch" />
          <span class="sw-label">批次号管理</span>
          <span class="sw-desc">按批次核算成本，用于加权平均</span>
        </div>
        <div class="switch-item">
          <el-switch v-model="formData.isCommon" />
          <span class="sw-label">常用产品</span>
          <span class="sw-desc">选品列表置顶显示</span>
        </div>
        <div class="switch-item">
          <el-switch v-model="formData.isPackage" />
          <span class="sw-label">套餐产品</span>
          <span class="sw-desc">由多个子品组合计价，下方维护套餐明细</span>
        </div>
      </div>

      <!-- ============ 规格参数 ============ -->
      <div class="section-title">
        <span class="bar"></span>规格参数
        <span class="title-hint">结构化参数行，支持按参数对比与后续检索</span>
        <el-button link type="primary" class="ml-12px" @click="addSpec">+ 添加规格</el-button>
      </div>
      <div v-if="formData.specs?.length" class="spec-list">
        <div v-for="(spec, idx) in formData.specs" :key="idx" class="spec-row">
          <el-input v-model="spec.specName" placeholder="参数名，如 额定功率" maxlength="64" class="spec-name" />
          <el-input v-model="spec.specValue" placeholder="参数值，如 12" maxlength="255" class="spec-value" />
          <el-input v-model="spec.unit" placeholder="单位，如 W" maxlength="16" class="spec-unit" />
          <el-button link type="danger" @click="formData.specs.splice(idx, 1)">删除</el-button>
        </div>
      </div>
      <div v-else class="form-tip" style="margin-bottom: 20px">
        暂无规格参数；可添加「额定功率 / 尺寸 / 协议」等结构化参数
      </div>

      <!-- ============ 套餐组合 ============ -->
      <template v-if="formData.isPackage">
        <div class="section-title">
          <span class="bar"></span>套餐组合
          <span class="title-hint">子项合计价 = Σ(子项市场价 × 数量 × 折扣率 / 100)</span>
          <el-button link type="primary" class="ml-12px" @click="addBundleItem">+ 添加子项</el-button>
        </div>
        <div v-if="formData.bundleItems?.length" class="bundle-list">
          <div v-for="(item, idx) in formData.bundleItems" :key="idx" class="bundle-row">
            <el-select
              v-model="item.itemProductId"
              filterable
              placeholder="选择子产品"
              class="bundle-product"
            >
              <el-option
                v-for="p in bundleProductOptions"
                :key="p.id"
                :label="`${p.name}${p.model ? ' · ' + p.model : ''}（¥${fmtPrice(p.marketPrice)}）`"
                :value="p.id"
              />
            </el-select>
            <el-input-number v-model="item.quantity" :min="0.01" :precision="2" :step="1" controls-position="right" class="bundle-qty" />
            <el-input-number v-model="item.discountRate" :min="0.01" :max="100" :precision="2" :step="5" controls-position="right" class="bundle-rate" />
            <span class="bundle-sub">¥{{ fmtPrice(bundleSubtotal(item)) }}</span>
            <el-button link type="danger" @click="formData.bundleItems.splice(idx, 1)">删除</el-button>
          </div>
          <div class="bundle-total">套餐子项合计：<b>¥{{ fmtPrice(bundleTotal) }}</b></div>
        </div>
        <div v-else class="form-tip" style="margin-bottom: 20px">暂无套餐子项；添加后保存即可按明细计价</div>
      </template>

      <!-- ============ 资料 ============ -->
      <div class="section-title"><span class="bar"></span>产品资料</div>
      <el-form-item label="产品介绍" prop="intro">
        <el-input v-model="formData.intro" type="textarea" :rows="2" placeholder="卖点、适用场景" />
      </el-form-item>
      <el-form-item label="基础参数" prop="baseParam">
        <el-input v-model="formData.baseParam" type="textarea" :rows="2" placeholder="尺寸、功率、协议等" />
      </el-form-item>
      <el-form-item label="布线方案" prop="wiringPlan">
        <el-input v-model="formData.wiringPlan" type="textarea" :rows="2" placeholder="接线说明，施工交底用" />
      </el-form-item>

      <!-- ============ 产品图片 ============ -->
      <div class="section-title">
        <span class="bar"></span>产品图片
        <span class="title-hint">一个产品可以挂多张：主图 / 场景图 / 参数图 / 安装图</span>
      </div>
      <el-form-item label-width="0">
        <ImageManager ref="imageManagerRef" :product-id="formData.id" @main-changed="onMainImageChanged" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-radio-group v-model="formData.status">
          <el-radio :value="0">有效</el-radio>
          <el-radio :value="1">失效</el-radio>
        </el-radio-group>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="dialogVisible = false">再想想</el-button>
      <el-button type="primary" :loading="formLoading" @click="submitForm">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed, unref, nextTick, onMounted } from 'vue'
import {
  getProduct,
  createProduct,
  updateProduct,
  getProductSimpleList,
  getSeriesList
} from '@/api/saas/product'
import { getPointIconListAll, type PointIconVO } from '@/api/saas/product/pointIcon'
import { checkPermi } from '@/utils/permission'
import ImageManager from './ImageManager.vue'
import ProductLevelPriceEditor from './ProductLevelPriceEditor.vue'

defineOptions({ name: 'ProductForm' })

const props = defineProps<{
  brandList: any[]
  categoryList: any[]
}>()

const emit = defineEmits(['success'])
const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref('create')
const formRef = ref()
const imageManagerRef = ref()
const levelPriceRef = ref()

const emptyForm = () => ({
  id: undefined,
  name: '',
  model: '',
  barcode: '',
  categoryId: undefined,
  brandId: undefined,
  unit: '个',
  marketPrice: undefined,
  costPrice: undefined,
  minRetailPrice: undefined,
  levelBasePrice: undefined,
  installFee: undefined,
  debugFee: undefined,
  enableSn: false,
  enableBatch: false,
  showOnMap: true,
  allowDiscount: true,
  countSurcharge: true,
  imageUrl: '',
  cadIcon: '',
  pointIconId: undefined,
  intro: '',
  baseParam: '',
  wiringPlan: '',
  status: 0,
  isCommon: false,
  isPackage: false,
  multiAttr: false,
  // 照明默认参数：可空，空 = 产品未填
  lightFluxLm: undefined,
  powerW: undefined,
  beamAngleDeg: undefined,
  colorTempK: undefined,
  // 默认私有：和后端 normalizeScope 的兜底一致（平台租户传 null 也落 PRIVATE）
  scope: 1,
  seriesId: undefined,
  specs: [] as any[],
  bundleItems: [] as any[]
})

const seriesList = ref<any[]>([])
const productOptions = ref<any[]>([])

const loadOptions = async () => {
  try {
    const [series, products] = await Promise.all([
      getSeriesList(),
      getProductSimpleList({ limit: 500 })
    ])
    seriesList.value = series || []
    productOptions.value = products || []
  } catch (e) {
    seriesList.value = []
    productOptions.value = []
  }
}
onMounted(loadOptions)

const bundleProductOptions = computed(() =>
  productOptions.value.filter((p) => !p.isPackage && p.id !== formData.value.id)
)

const addSpec = () => {
  if (!formData.value.specs) formData.value.specs = []
  formData.value.specs.push({ specName: '', specValue: '', unit: '' })
}

const addBundleItem = () => {
  if (!formData.value.bundleItems) formData.value.bundleItems = []
  formData.value.bundleItems.push({ itemProductId: undefined, quantity: 1, discountRate: 100 })
}

const fmtPrice = (value: any) => {
  const n = Number(value || 0)
  return Number.isFinite(n) ? n.toFixed(2) : '0.00'
}

const findProductOption = (id: any) => productOptions.value.find((p) => p.id === id)

const bundleSubtotal = (item: any) => {
  const opt = findProductOption(item.itemProductId)
  const price = opt?.marketPrice ?? item.itemMarketPrice ?? 0
  const qty = Number(item.quantity || 0)
  const rate = Number(item.discountRate ?? 100)
  return (Number(price) * qty * rate) / 100
}

const bundleTotal = computed(() =>
  (formData.value.bundleItems || []).reduce((sum: number, item: any) => sum + bundleSubtotal(item), 0)
)

const formData = ref<any>(emptyForm())

/**
 * 成本价 / 等级基准价只有拿到 saas:product:cost 的人能看到和填写
 *
 * 后端在没有这个权限时不会下发这两个字段（不是返回 null，是整个字段消失），
 * 所以无权限的人打开编辑表单时 costPrice 是 undefined —— 此时「成本价必填」
 * 这条规则必须一起去掉，否则他连产品名都改不了。
 * 保存时不带 costPrice，后端 updateById 会忽略 null，原成本价不会被清掉。
 */
const canViewCost = computed(() => checkPermi(['saas:product:cost']))

/**
 * 可见范围只有平台侧（拿到改范围权限点的人）能设
 *
 * 复用「公司产品库」的同一个权限点，不再造一个平行的判断：
 * 能在这里把产品设成公开，就必须也能在列表里把它设回私有，否则用户会卡在「能公开不能收回」。
 * 后端对非平台租户一律强制私有，所以没有权限的人即使提交了 scope=2 也不会真的公开。
 */
const canSetScope = computed(() => checkPermi(['saas:product:company-store:scope']))

/**
 * 点位图标下拉数据
 *
 * 进页面拉一次、之后不随弹窗重开再拉：图标库是低频主数据，
 * 每次开表单都请求一次只会让「编辑产品」变慢，不会更准。
 * 刚在图标库新建的图标下次进页面就能看到。
 */
const pointIcons = ref<PointIconVO[]>([])
const loadPointIcons = async () => {
  try {
    pointIcons.value = (await getPointIconListAll()) || []
  } catch (e) {
    // 图标下拉拉不到不该挡住产品编辑：留空时用户照样能改价格和名称，
    // 后端也不会因为 pointIconId 为空而拒绝保存。
    pointIcons.value = []
  }
}
onMounted(loadPointIcons)

/**
 * 下拉选项
 *
 * 产品可能引用了一个「已停用」的图标，而 list-all 只返回启用的 ——
 * 不补这一项的话，编辑时下拉框会显示一串雪花 id，看着像坏了。
 */
const iconOptions = computed(() => {
  const list = pointIcons.value
  const current = formData.value.pointIconId
  if (!current || list.some((ic) => ic.id === current)) return list
  return [
    ...list,
    {
      id: current,
      name: formData.value.pointIconKey || '已停用或已删除的图标',
      iconKey: formData.value.pointIconKey || ''
    } as PointIconVO
  ]
})

const rules = computed(() => ({
  name: [{ required: true, message: '产品名称不能为空', trigger: 'blur' }],
  marketPrice: [{ required: true, message: '市场价不能为空', trigger: 'blur' }],
  ...(canViewCost.value
    ? { costPrice: [{ required: true, message: '成本价不能为空', trigger: 'blur' }] }
    : {})
}))

/** 实时毛利，边填边看 */
const grossAmount = computed(() => {
  const { marketPrice, costPrice } = formData.value
  if (marketPrice == null || costPrice == null) return '0.00'
  return (marketPrice - costPrice).toFixed(2)
})

const grossRate = computed(() => {
  const { marketPrice, costPrice } = formData.value
  if (!marketPrice || costPrice == null) return '—'
  return (((marketPrice - costPrice) / marketPrice) * 100).toFixed(1) + '%'
})

const grossColorClass = computed(() => {
  const { marketPrice, costPrice } = formData.value
  if (!marketPrice || costPrice == null) return ''
  const r = ((marketPrice - costPrice) / marketPrice) * 100
  if (r < 15) return 'text-danger'
  if (r < 30) return 'text-warning'
  return 'text-success'
})

/** 前端先提示，后端还会再校验一次（不信任前端） */
const priceWarning = computed(() => {
  const { marketPrice, costPrice, minRetailPrice } = formData.value
  if (costPrice != null && marketPrice != null && costPrice > marketPrice) {
    return '成本价高于市场价，请检查'
  }
  if (minRetailPrice != null && costPrice != null && minRetailPrice < costPrice) {
    return '最低零售价低于成本价，会被后端拒绝'
  }
  if (minRetailPrice != null && marketPrice != null && minRetailPrice > marketPrice) {
    return '最低零售价高于市场价，会被后端拒绝'
  }
  return ''
})

const open = async (type: string, id?: string) => {
  dialogVisible.value = true
  formType.value = type
  formData.value = emptyForm()
  formRef.value?.resetFields()
  if (id) {
    // 编辑时重新拉一次详情，不用列表行的快照：
    // 列表数据可能已经被别的操作（比如图片管理）改过，拿旧行来填表单会把旧值写回去
    formLoading.value = true
    try {
      const detail: any = await getProduct(id)
      // 老数据可能没有 scope（或后端裁剪掉了），补 1 兜底：
      // 否则单选框一个都不选中，用户会以为「没存上」
      formData.value = {
        ...emptyForm(),
        ...detail,
        scope: detail?.scope ?? 1,
        specs: Array.isArray(detail?.specs) ? detail.specs : [],
        bundleItems: Array.isArray(detail?.bundleItems) ? detail.bundleItems : []
      }
    } catch (e) {
      message.error('产品详情加载失败，请刷新列表后重试')
      dialogVisible.value = false
      return
    } finally {
      formLoading.value = false
    }
  }
  // 图片区独立拉数据：同一个产品反复打开弹窗时 productId 不变，靠这里主动刷新
  await nextTick()
  imageManagerRef.value?.refresh()
  // 等级价同样要主动刷新：新建时 productId 为空，组件自己会显示「先保存产品」的提示
  levelPriceRef.value?.refresh(formData.value.id)
}
defineExpose({ open })

/** 图片区的主图变了 → 同步到表单，避免「点确定」时把刚上传的主图覆盖回旧地址 */
const onMainImageChanged = (url: string | null) => {
  formData.value.imageUrl = url || ''
}

const submitForm = async () => {
  const elForm = unref(formRef)
  if (!elForm) return
  const valid = await elForm.validate()
  if (!valid) return
  const specs = (formData.value.specs || [])
    .filter((s: any) => (s.specName && String(s.specName).trim()) || s.specValue || s.unit)
    .map((s: any) => ({
      specName: String(s.specName || '').trim(),
      specValue: s.specValue,
      unit: s.unit,
      sort: s.sort
    }))
  if (specs.some((s: any) => !s.specName)) {
    message.error('规格参数名不能为空')
    return
  }
  const bundleItems = formData.value.isPackage
    ? (formData.value.bundleItems || []).map((b: any) => ({
        itemProductId: b.itemProductId,
        quantity: b.quantity,
        discountRate: b.discountRate,
        sort: b.sort
      }))
    : []
  if (bundleItems.some((b: any) => !b.itemProductId)) {
    message.error('套餐子项必须选择子产品')
    return
  }
  formLoading.value = true
  try {
    // 主图（prd_product.image_url）的唯一写入方是图片管理接口，表单不参与回写。
    // 不回写就不会出现「刚设的主图被表单里的旧地址覆盖」，代价是这条路径改不了主图 ——
    // 本来就该在图片管理里改。
    const { imageUrl: _imageUrl, ...rest } = formData.value
    const payload = { ...rest, specs, bundleItems }
    let productId = formData.value.id
    if (formType.value === 'create') {
      productId = await createProduct(payload as any)
      // 产品已经落库，立刻把 id 写回表单并切成编辑态：
      // 否则等级价一失败，用户再点一次「确定」就会建出第二个同样的产品
      formData.value.id = productId
      formType.value = 'update'
      message.success('产品创建成功')
    } else {
      await updateProduct(payload as any)
      message.success('产品更新成功')
    }
    // 等级价依赖产品 id，所以放在产品保存之后。它失败不推翻产品本身，
    // 只提示重新打开编辑补价 —— 绝不把已经存好的产品再提交一遍
    const levelPriceResult = await levelPriceRef.value?.save(productId)
    if (levelPriceResult && !levelPriceResult.saved) {
      message.warning('产品已保存，等级价未保存，请重新打开编辑')
    }
    dialogVisible.value = false
    emit('success')
  } finally {
    formLoading.value = false
  }
}
</script>

<style lang="scss" scoped>
.section-title {
  display: flex;
  align-items: center;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
  margin: 8px 0 16px;

  .bar {
    display: inline-block;
    width: 3px;
    height: 14px;
    margin-right: 8px;
    border-radius: 4px;
    background: linear-gradient(180deg, var(--color-palette-2157ac), var(--color-palette-2e6bd6));
  }

  .title-hint {
    margin-left: 12px;
    font-size: 12px;
    font-weight: 400;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
  }
}

/* 表单项下方的补充说明 */
.form-tip {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

/* 毛利实时提示条 */.price-preview {
  display: flex;
  gap: 24px;
  align-items: center;
  margin: -4px 0 20px 104px;
  padding: 12px 16px;
  background: var(--surface-subtle);
  border: 1px dashed var(--color-palette-d8d6f5);
  border-radius: 8px;
  font-size: 13px;
  color: var(--text-regular, var(--color-palette-4a4a5c));

  b {
    font-variant-numeric: tabular-nums;
    color: var(--text-primary, var(--color-palette-17407f));
  }

  .warn {
    color: var(--danger-text);
    font-weight: 500;
  }
}

/* 开关网格：宽屏三列，窄屏自动折行 */
.switch-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  gap: 12px 20px;
  margin: 0 0 24px 4px;
}

.switch-item {
  display: grid;
  grid-template-columns: auto 1fr;
  grid-template-rows: auto auto;
  column-gap: 12px;
  align-items: center;
  padding: 12px 16px;
  border: 1px solid var(--border-light, var(--color-palette-f2f2f7));
  border-radius: 8px;

  .sw-label {
    font-size: 13px;
    font-weight: 500;
    color: var(--text-primary, var(--color-palette-17407f));
  }

  .sw-desc {
    grid-column: 2;
    font-size: 11px;
    color: var(--text-secondary, var(--color-palette-8a8a9e));
    line-height: 1.4;
  }
}

:deep(.el-dialog__body) {
  max-height: 70vh;
  overflow-y: auto;
}
.spec-list,
.bundle-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin: 0 0 20px 4px;
}

.spec-row,
.bundle-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.spec-name { flex: 1.2; }
.spec-value { flex: 1.6; }
.spec-unit { width: 110px; }
.bundle-product { flex: 1; }
.bundle-qty { width: 120px; }
.bundle-rate { width: 120px; }
.bundle-sub {
  width: 96px;
  text-align: right;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}
.bundle-total {
  text-align: right;
  font-size: 13px;
  color: var(--text-regular, var(--color-palette-4a4a5c));
  b { font-size: 15px; color: var(--text-primary, var(--color-palette-17407f)); }
}
.ml-12px { margin-left: 12px; }
</style>
