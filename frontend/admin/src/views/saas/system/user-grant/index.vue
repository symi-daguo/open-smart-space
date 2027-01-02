<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="grant-page">
    <ContentWrap>
      <div class="head-row">
        <div class="head-text">
          <div class="head-title">员工个体授权</div>
          <div class="head-tip">
            在角色之外单独给某个员工开通（或明确拒绝）按钮权限；<b>显式拒绝优先于角色</b>，
            不用为了一个人去改整个角色。
          </div>
        </div>
        <div class="head-ops">
          <el-button :disabled="!userId" :loading="effectiveLoading" @click="openEffective">
            <Icon icon="ep:view" class="mr-4px" />最终生效权限
          </el-button>
          <el-button :disabled="!userId" @click="loadDetail">
            <Icon icon="ep:refresh" />
          </el-button>
        </div>
      </div>
    </ContentWrap>

    <div class="grant-body">
      <UserPicker :initial-id="initialUserId" @select="handleSelect" />

      <ContentWrap class="detail-panel">
        <el-empty v-if="!currentUser" description="左侧选择一名员工，查看他的权限来源" />
        <template v-else>
          <div class="detail-head">
            <span class="detail-name">{{ currentUser.nickname || currentUser.username }}</span>
            <span class="detail-sub">账号 {{ currentUser.username }}</span>
            <span class="detail-sub">ID {{ currentUser.id }}</span>
          </div>

          <el-tabs v-model="activeTab">
            <el-tab-pane :label="`来自角色 (${rolePermissions.length})`" name="role">
              <div class="tab-tip">
                角色带来的权限是只读的。要收窄某一条，走「显式拒绝」；要整体调整，去「角色管理」。
              </div>
              <el-table :data="rolePermissions" size="small" max-height="420">
                <el-table-column label="权限名称" prop="name" min-width="140" show-overflow-tooltip />
                <el-table-column
                  label="权限串"
                  prop="permission"
                  min-width="220"
                  show-overflow-tooltip
                />
                <el-table-column
                  label="来自角色"
                  prop="roleNames"
                  min-width="140"
                  show-overflow-tooltip
                />

                <template #empty>
                  <TableEmptyState />
                </template>
              </el-table>
            </el-tab-pane>

            <el-tab-pane :label="`额外授予 (${grantedList.length})`" name="grant">
              <div class="tab-tip">
                角色没有、单独给这个人开的权限。<b>到期后自动失效</b>，记录会保留以便追溯。
              </div>
              <div class="tab-ops">
                <el-button
                  type="primary"
                  plain
                  size="small"
                  :disabled="buttonCount === 0"
                  v-hasPermi="['saas:system:user-grant:grant']"
                  @click="openForm(1)"
                >
                  <Icon icon="ep:plus" class="mr-4px" />额外授予
                </el-button>
              </div>
              <GrantTable :rows="grantedList" :loading="detailLoading" @revoke="handleRevoke" />
            </el-tab-pane>

            <el-tab-pane :label="`显式拒绝 (${deniedList.length})`" name="deny">
              <div class="tab-tip">
                角色给了、但这个人<b>不能有</b>的权限（例如店长不该看成本）。拒绝优先于角色。
              </div>
              <div class="tab-ops">
                <el-button
                  type="danger"
                  plain
                  size="small"
                  :disabled="rolePermissions.length === 0"
                  v-hasPermi="['saas:system:user-grant:grant']"
                  @click="openForm(2)"
                >
                  <Icon icon="ep:minus" class="mr-4px" />新增拒绝
                </el-button>
              </div>
              <GrantTable :rows="deniedList" :loading="detailLoading" @revoke="handleRevoke" />
            </el-tab-pane>
          </el-tabs>
        </template>
      </ContentWrap>
    </div>

    <UserGrantForm
      ref="formRef"
      :grant-type="formGrantType"
      :user-id="userId"
      :user-name="currentUser ? currentUser.nickname || currentUser.username : ''"
      :tree="candidates"
      @success="loadDetail"
    />
    <EffectivePermissionsDialog ref="effectiveRef" :data="effective" :loading="effectiveLoading" />
  </div>
</template>

<script lang="ts" setup>
import type {
  EffectivePermissionVO,
  GrantCandidateVO,
  UserGrantVO,
  UserOptionVO
} from '@/api/saas/system/user-grant'
import {
  getEffectivePermissions,
  getGrantCandidates,
  getUserGrantList,
  revokeUserGrant
} from '@/api/saas/system/user-grant'
import UserPicker from './UserPicker.vue'
import UserGrantForm from './UserGrantForm.vue'
import GrantTable from './GrantTable.vue'
import EffectivePermissionsDialog from './EffectivePermissionsDialog.vue'

defineOptions({ name: 'SaasSystemUserGrant' })

const MENU_TYPE_BUTTON = 3

const message = useMessage()
const route = useRoute()

const detailLoading = ref(false)
const effectiveLoading = ref(false)
const activeTab = ref('role')
const currentUser = ref<UserOptionVO>()
const userId = computed(() => currentUser.value?.id)
const grants = ref<UserGrantVO[]>([])
const candidates = ref<GrantCandidateVO[]>([])
const effective = ref<EffectivePermissionVO>()

const formRef = ref()
const effectiveRef = ref()
const formGrantType = ref(1)

/** 从用户管理页的行操作跳过来时带 ?userId= */
const initialUserId = computed(() => {
  const value = route.query.userId
  // 雪花 id 是 19 位，超过 JS 安全整数，保留字符串透传，不能 Number()
  return value == null ? undefined : String(value)
})

/** 树拍平：只有按钮权限点（type=3）参与统计 */
const buttonNodes = computed(() => {
  const out: GrantCandidateVO[] = []
  const walk = (nodes: GrantCandidateVO[]) => {
    nodes.forEach((node) => {
      if (node.type === MENU_TYPE_BUTTON && node.permission) {
        out.push(node)
      }
      if (node.children) {
        walk(node.children)
      }
    })
  }
  walk(candidates.value)
  return out
})

const buttonCount = computed(() => buttonNodes.value.length)
const rolePermissions = computed(() => buttonNodes.value.filter((node) => node.fromRole))
const grantedList = computed(() => grants.value.filter((row) => row.grantType === 1))
const deniedList = computed(() => grants.value.filter((row) => row.grantType === 2))

const handleSelect = async (user: UserOptionVO) => {
  if (user.id === currentUser.value?.id) {
    return
  }
  currentUser.value = user
  grants.value = []
  candidates.value = []
  await loadDetail()
}

/** 该员工的个体授权列表 + 候选权限树（一次并行取） */
const loadDetail = async () => {
  if (!userId.value) {
    return
  }
  detailLoading.value = true
  try {
    const [list, tree] = await Promise.all([
      getUserGrantList(userId.value),
      getGrantCandidates(userId.value)
    ])
    grants.value = list || []
    candidates.value = tree || []
  } finally {
    detailLoading.value = false
  }
}

const openForm = (grantType: number) => {
  if (!userId.value) {
    message.warning('请先选择员工')
    return
  }
  formGrantType.value = grantType
  formRef.value?.open()
}

const handleRevoke = async (row: UserGrantVO) => {
  try {
    await message.delConfirm(
      `确定撤销「${row.menuName || row.permission || row.menuId}」吗？撤销后该权限立即失效`
    )
    await revokeUserGrant(userId.value!, row.menuId)
    message.success('已撤销')
    await loadDetail()
  } catch {}
}

const openEffective = async () => {
  if (!userId.value) {
    return
  }
  effectiveLoading.value = true
  try {
    effective.value = await getEffectivePermissions(userId.value)
    effectiveRef.value?.open()
  } finally {
    effectiveLoading.value = false
  }
}
</script>

<style lang="scss" scoped>
.grant-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.head-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.head-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.head-tip {
  margin-top: 4px;
  font-size: 13px;
  line-height: 20px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.head-ops {
  display: flex;
  align-items: center;
  gap: 8px;
}

.grant-body {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.detail-panel {
  flex: 1 1 auto;
  min-width: 0;
}

.detail-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 8px;
}

.detail-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.detail-sub {
  font-size: 12px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.tab-tip {
  margin-bottom: 8px;
  font-size: 12px;
  line-height: 18px;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}

.tab-ops {
  margin-bottom: 8px;
}
</style>
