<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="fp-page">
    <el-row :gutter="16">
      <el-col :xs="24" :lg="17">
        <ContentWrap>
          <div class="fp-head">
            <div>
              <h3 class="fp-head__title">按方案继续改点位</h3>
              <p class="fp-head__desc">
                一张户型图对应一个方案。改完点位回到方案演示或分享页，看到的就是最新的
                —— 不需要重建方案。
              </p>
            </div>
            <div class="fp-head__filters">
              <el-input
                v-model="keyword"
                placeholder="搜方案名 / 客户"
                clearable
                class="!w-200px"
                @keyup.enter="reload"
              >
                <template #prefix><Icon icon="ep:search" /></template>
              </el-input>
              <el-radio-group v-model="filter" size="small">
                <el-radio-button value="all">全部 {{ counts.all }}</el-radio-button>
                <el-radio-button value="noImage">缺图 {{ counts.noImage }}</el-radio-button>
                <el-radio-button value="unplaced">待布点 {{ counts.unplaced }}</el-radio-button>
              </el-radio-group>
            </div>
          </div>

          <div v-loading="loading" class="fp-list">
            <el-empty
              v-if="!loading && !shown.length"
              :description="list.length ? '没有符合筛选条件的方案' : '还没有方案。先到「方案列表」建一个，再回来传户型图'"
            >
              <el-button type="primary" @click="goPlanList">去方案列表</el-button>
            </el-empty>

            <div
              v-for="item in shown"
              :key="item.planId"
              class="fp-item"
              :class="{ 'is-missing': !item.floorplanUrl }"
            >
              <!-- 户型图是本板块的主体：给足尺寸，能看清墙线和已布的点 -->
              <div class="fp-item__thumb" @click="goDesigner(item.planId)">
                <img v-if="item.floorplanUrl" :src="item.floorplanUrl" alt="" loading="lazy" />
                <div v-else class="fp-item__thumb-empty">
                  <Icon icon="ep:picture-outline" :size="26" />
                  <span>还没有户型图</span>
                </div>
              </div>

              <div class="fp-item__main">
                <div class="fp-item__title">
                  <span class="fp-item__name" :title="item.planName">{{ item.planName }}</span>
                  <el-tag :type="stageType(item)" effect="light" size="small" round>
                    {{ stageLabel(item) }}
                  </el-tag>
                </div>

                <div class="fp-item__sub">
                  <span v-if="item.customerName">{{ item.customerName }}</span>
                  <span v-else class="is-warn">未关联客户</span>
                  <span v-if="item.floorplanName">{{ item.floorplanName }}</span>
                  <span v-if="item.updateTime">
                    更新于 {{ formatDate(item.updateTime, 'MM-DD HH:mm') }}
                  </span>
                </div>

                <div class="fp-item__stats">
                  <span :class="{ 'is-zero': !item.roomCount }">{{ item.roomCount || 0 }} 房间</span>
                  <span :class="{ 'is-zero': !item.placedCount }">{{ item.placedCount || 0 }} 已放点位</span>
                  <span v-if="unplaced(item)" class="is-warn">{{ unplaced(item) }} 未放置</span>
                  <span :class="{ 'is-zero': !item.boundCount }">{{ item.boundCount || 0 }} 绑设备</span>
                </div>

                <div v-if="item.todo" class="fp-item__todo">
                  <Icon icon="ep:info-filled" :size="12" />{{ item.todo }}
                </div>
              </div>

              <div class="fp-item__actions">
                <el-button type="primary" size="small" @click="goDesigner(item.planId)">
                  <Icon icon="ep:edit-pen" class="mr-3px" />
                  {{ item.floorplanUrl ? '继续布点' : '上传户型图' }}
                </el-button>
                <el-button size="small" @click="goViewer(item.planId)">看演示</el-button>
              </div>
            </div>

            <el-pagination
              v-if="total > pageSize"
              v-model:current-page="pageNo"
              class="fp-page__pager"
              :page-size="pageSize"
              :total="total"
              layout="total, prev, pager, next"
              background
              @current-change="getList"
            />
          </div>
        </ContentWrap>
      </el-col>

      <el-col :xs="24" :lg="7">
        <ContentWrap>
          <h4 class="fp-side__title">点位会怎么被用到</h4>
          <ul class="fp-side__list">
            <li>方案演示页按点位画设备，点一下就开关</li>
            <li>客户分享页的灯光晕、窗帘遮挡都依赖点位</li>
            <li>设备清单与报价按点位实时统计</li>
            <li>导出的 PDF 与点位表带的就是这份坐标</li>
          </ul>
          <el-alert
            type="info"
            :closable="false"
            show-icon
            title="改了点位不用重建方案"
            description="回到演示页或分享页刷新即可，链接不会失效。"
          />
        </ContentWrap>

        <ContentWrap class="mt-16px">
          <h4 class="fp-side__title">为什么单独一个板块</h4>
          <p class="fp-side__text">
            点位要反复改：传图 → 布点 → 换型号 → 挪位置 → 再改回去。
            藏在方案流程的某一步里，改一次就得重走整个流程。
          </p>
          <p class="fp-side__text">
            而且它是多个出口的共同数据源 —— 演示、分享页、PDF、点位表读的都是这一份坐标，
            所以它需要一个随时能进、只看图纸的工作台。
          </p>
        </ContentWrap>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { getPlanDeliveryPage, PLAN_STAGE_META, type PlanDeliveryVO } from '@/api/saas/plan/delivery'

defineOptions({ name: 'SaasPlanFloorplan' })

const router = useRouter()

const loading = ref(false)
const list = ref<PlanDeliveryVO[]>([])
const total = ref(0)
const pageNo = ref(1)
const pageSize = ref(12)
const keyword = ref('')
const filter = ref<'all' | 'noImage' | 'unplaced'>('all')

/** 配了明细却没放到图上 —— 这类点位在演示、分享页、PDF 里都不会出现 */
const unplaced = (item: PlanDeliveryVO) =>
  Math.max(0, (item.itemCount || 0) - (item.placedCount || 0))

const counts = computed(() => ({
  all: list.value.length,
  noImage: list.value.filter((x) => !x.floorplanUrl).length,
  unplaced: list.value.filter((x) => !x.floorplanUrl || !x.placedCount || unplaced(x) > 0).length
}))

const shown = computed(() => {
  if (filter.value === 'noImage') {
    return list.value.filter((x) => !x.floorplanUrl)
  }
  if (filter.value === 'unplaced') {
    return list.value.filter((x) => !x.floorplanUrl || !x.placedCount || unplaced(x) > 0)
  }
  return list.value
})

/**
 * 阶段标签
 *
 * 本板块关心的是「图与点」，所以不直接用交付阶段的文案：
 * 一个方案已经分享了，图上却还有没绑设备的点，这里要照实说，
 * 不然来改图的人会以为没事可做。
 */
const stageType = (item: PlanDeliveryVO) => {
  if (!item.floorplanUrl) return 'warning'
  if (!item.placedCount) return 'info'
  if (unplaced(item) > 0 || (item.boundCount || 0) < (item.placedCount || 0)) return 'warning'
  return 'success'
}

const stageLabel = (item: PlanDeliveryVO) => {
  if (!item.floorplanUrl) return '缺户型图'
  if (!item.placedCount) return '尚未布点'
  if (unplaced(item) > 0) return `已布 ${item.placedCount} 点 · ${unplaced(item)} 未放置`
  const unbound = Math.max(0, (item.placedCount || 0) - (item.boundCount || 0))
  if (unbound > 0) return `已布 ${item.placedCount} 点 · ${unbound} 未绑设备`
  return `已布 ${item.placedCount} 点`
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getPlanDeliveryPage({
      pageNo: pageNo.value,
      pageSize: pageSize.value,
      name: keyword.value || undefined
    })
    list.value = data?.list || []
    total.value = data?.total || 0
  } finally {
    loading.value = false
  }
}

const reload = () => {
  pageNo.value = 1
  getList()
}

const goDesigner = (planId: number | string) => {
  router.push({ path: '/plan/designer', query: { id: String(planId) } })
}

const goViewer = (planId: number | string) => {
  router.push({ path: '/plan/viewer', query: { id: String(planId) } })
}

const goPlanList = () => {
  router.push({ path: '/plan/plan' })
}

onMounted(getList)
</script>

<style scoped>
.fp-head {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--border-light);
}

.fp-head__title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.fp-head__desc {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--text-secondary);
}

.fp-head__filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.fp-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 160px;
}

.fp-item {
  display: flex;
  gap: 14px;
  padding: 10px;
  background: var(--surface-card);
  border: 1px solid var(--border-light);
  border-radius: 10px;
  transition: border-color 0.18s ease;

  &:hover {
    border-color: var(--border-base);
  }

  /* 缺图的行给一条左侧提示线：这块是「等你补图」的待办区 */
  &.is-missing {
    border-left: 3px solid var(--el-color-warning);
  }
}

.fp-item__thumb {
  flex: none;
  width: 168px;
  height: 118px;
  overflow: hidden;
  cursor: pointer;
  background: var(--surface-subtle);
  border: 1px solid var(--border-light);
  border-radius: 8px;

  img {
    width: 100%;
    height: 100%;
    object-fit: contain;
  }
}

.fp-item__thumb-empty {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: center;
  justify-content: center;
  height: 100%;
  font-size: 11px;
  color: var(--text-placeholder);
}

.fp-item__main {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
}

.fp-item__title {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
}

.fp-item__name {
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fp-item__sub,
.fp-item__stats {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 12px;
  color: var(--text-secondary);
}

.fp-item__stats {
  color: var(--text-regular);

  .is-zero {
    color: var(--text-placeholder);
  }
}

.fp-item__todo {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  font-size: 12px;
  color: var(--el-color-warning);
}

.fp-item__actions {
  display: flex;
  flex: none;
  flex-direction: column;
  gap: 8px;
  justify-content: center;
}

.is-warn {
  color: var(--danger-text);
}

.fp-page__pager {
  justify-content: flex-end;
  margin-top: 6px;
}

.fp-side__title {
  margin: 0 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.fp-side__list {
  padding-left: 18px;
  margin: 0 0 12px;
  font-size: 12.5px;
  line-height: 1.9;
  color: var(--text-regular);
}

.fp-side__text {
  margin: 0 0 8px;
  font-size: 12.5px;
  line-height: 1.8;
  color: var(--text-secondary);
}

@media (width <= 720px) {
  .fp-head {
    flex-direction: column;
  }

  .fp-item {
    flex-wrap: wrap;
  }

  .fp-item__thumb {
    width: 100%;
    height: 160px;
  }

  .fp-item__actions {
    flex-direction: row;
    width: 100%;
  }
}
</style>
