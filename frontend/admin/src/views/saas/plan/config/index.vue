<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="config-page">
    <ContentWrap>
      <el-alert type="warning" :closable="false" show-icon class="mb-16px">
        这里的配置<strong>直接决定算价结果</strong>：改完保存后，下一次「算价预览」和「保存方案」就会按新规则计算金额。
        <template v-if="form.usingDefault">
          <br />当前租户还没有保存过配置，展示的是系统默认值（与改造前的算法一致）。
        </template>
      </el-alert>

      <el-form v-loading="loading" :model="form" label-width="132px" class="config-form">
        <!-- 安装费 -->
        <div class="section-title">安装费</div>
        <el-form-item label="计算方式">
          <el-radio-group v-model="form.installFeeMode" @change="onModeChange('install')">
            <el-radio-button v-for="(v, k) in FEE_MODE" :key="k" :value="Number(k)">
              {{ v.label }}
            </el-radio-button>
          </el-radio-group>
          <div class="field-hint">{{ FEE_MODE[form.installFeeMode || 1].hint }}</div>
        </el-form-item>
        <el-form-item :label="feeValueLabel(form.installFeeMode)">
          <el-input-number
            v-model="form.installFeeValue"
            :min="0"
            :max="form.installFeeMode === 2 ? 100 : 999999"
            :precision="2"
            :step="form.installFeeMode === 2 ? 0.5 : 10"
            controls-position="right"
            class="!w-200px"
          />
          <span class="unit">{{ feeUnit(form.installFeeMode) }}</span>
        </el-form-item>

        <!-- 调试费 -->
        <div class="section-title">调试费</div>
        <el-form-item label="计算方式">
          <el-radio-group v-model="form.debugFeeMode" @change="onModeChange('debug')">
            <el-radio-button v-for="(v, k) in FEE_MODE" :key="k" :value="Number(k)">
              {{ v.label }}
            </el-radio-button>
          </el-radio-group>
          <div class="field-hint">{{ FEE_MODE[form.debugFeeMode || 1].hint }}</div>
        </el-form-item>
        <el-form-item :label="feeValueLabel(form.debugFeeMode)">
          <el-input-number
            v-model="form.debugFeeValue"
            :min="0"
            :max="form.debugFeeMode === 2 ? 100 : 999999"
            :precision="2"
            :step="form.debugFeeMode === 2 ? 0.5 : 10"
            controls-position="right"
            class="!w-200px"
          />
          <span class="unit">{{ feeUnit(form.debugFeeMode) }}</span>
        </el-form-item>

        <!-- 折扣与成本 -->
        <div class="section-title">折扣与成本</div>
        <el-form-item label="折扣开关">
          <el-switch v-model="form.discountEnabled" inline-prompt active-text="允许" inactive-text="禁用" />
          <div class="field-hint">
            禁用后算价一律按原价，方案里的折扣率会被忽略（已保存的历史金额不会自动重算）。
          </div>
        </el-form-item>
        <el-form-item label="业务员可见成本">
          <el-switch v-model="form.showCostToSalesman" inline-prompt active-text="可见" inactive-text="隐藏" />
          <div class="field-hint">
            隐藏后，非超管在「方案成本」弹窗里看不到成本、毛利与毛利率；超管始终可见。
          </div>
        </el-form-item>
        <el-form-item label="最低毛利率">
          <el-input-number
            v-model="form.minGrossRate"
            :min="0"
            :max="100"
            :precision="2"
            :step="1"
            controls-position="right"
            class="!w-160px"
          />
          <span class="unit">%</span>
          <div class="field-hint">
            算价结果的毛利率低于这个值时，预览会带一条提示（<strong>只提示，不阻断保存</strong>）。留空表示不预警。
          </div>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="handleSave" v-hasPermi="['saas:plan:update']">
            保存配置
          </el-button>
          <el-button @click="getInfo">重置</el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { FEE_MODE, getPlanConfig, updatePlanConfig, type PlanConfigVO } from '@/api/saas/plan/config'

defineOptions({ name: 'SaasPlanConfig' })

const message = useMessage()

const loading = ref(true)
const submitting = ref(false)
const form = reactive<PlanConfigVO>({
  installFeeMode: 1,
  installFeeValue: 0,
  debugFeeMode: 1,
  debugFeeValue: 0,
  discountEnabled: true,
  showCostToSalesman: true,
  minGrossRate: 15,
  usingDefault: false
})

const feeValueLabel = (mode?: number) => {
  if (mode === 2) return '比例'
  if (mode === 3) return '固定金额'
  return '每台金额'
}

const feeUnit = (mode?: number) => {
  if (mode === 2) return '%'
  return '元'
}

/**
 * 切换模式时把数值归零
 *
 * 不归零的话，「按比例 15」切到「固定金额」就变成整单固定 15 元，
 * 数字看着没变、含义完全变了，是最容易出事的一类改动。
 */
const onModeChange = (which: 'install' | 'debug') => {
  if (which === 'install') {
    form.installFeeValue = 0
  } else {
    form.debugFeeValue = 0
  }
}

const getInfo = async () => {
  loading.value = true
  try {
    const d = await getPlanConfig()
    form.installFeeMode = d.installFeeMode ?? 1
    form.installFeeValue = Number(d.installFeeValue ?? 0)
    form.debugFeeMode = d.debugFeeMode ?? 1
    form.debugFeeValue = Number(d.debugFeeValue ?? 0)
    form.discountEnabled = d.discountEnabled !== false
    form.showCostToSalesman = d.showCostToSalesman !== false
    form.minGrossRate = d.minGrossRate == null ? null : Number(d.minGrossRate)
    form.usingDefault = !!d.usingDefault
  } finally {
    loading.value = false
  }
}

const handleSave = async () => {
  if (form.installFeeMode === 2 && Number(form.installFeeValue) > 100) {
    message.warning('安装费比例必须 ≤ 100%')
    return
  }
  if (form.debugFeeMode === 2 && Number(form.debugFeeValue) > 100) {
    message.warning('调试费比例必须 ≤ 100%')
    return
  }
  submitting.value = true
  try {
    await updatePlanConfig(form)
    message.success('已保存，下一次算价立即生效')
    await getInfo()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  getInfo()
})
</script>

<style lang="scss" scoped>
.config-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.mb-16px {
  margin-bottom: 16px;
}

.config-form {
  max-width: 760px;
}

.section-title {
  margin: 8px 0 16px;
  padding-left: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-1c1b2e));
  border-left: 3px solid var(--accent-text);
}

.field-hint {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.unit {
  margin-left: 8px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
