<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <ContentWrap class="detail-panel" v-loading="loading">
    <template v-if="detail">
      <el-breadcrumb separator="/" class="breadcrumb">
        <el-breadcrumb-item v-for="(name, index) in detail.ancestorPath || []" :key="index">
          {{ name }}
        </el-breadcrumb-item>
      </el-breadcrumb>

      <div class="detail-head">
        <div class="detail-title">
          <span class="name">{{ detail.name }}</span>
          <el-tag size="small" :type="detail.status === 0 ? 'success' : 'info'">
            {{ detail.status === 0 ? '启用' : '停用' }}
          </el-tag>
        </div>
        <div class="detail-ops" v-if="canWrite">
          <el-button size="small" v-hasPermi="['saas:system:dept:update']" @click="emit('edit', detail.id)">
            <Icon icon="ep:edit" class="mr-4px" /> 编辑
          </el-button>
          <el-button size="small" v-hasPermi="['saas:system:dept:update']" @click="emit('move', detail.id)">
            <Icon icon="ep:sort" class="mr-4px" /> 调整上级
          </el-button>
          <el-button
            size="small"
            type="danger"
            plain
            v-hasPermi="['saas:system:dept:delete']"
            @click="emit('delete', detail)"
          >
            <Icon icon="ep:delete" class="mr-4px" /> 删除
          </el-button>
        </div>
      </div>

      <el-descriptions :column="3" border size="small" class="detail-desc">
        <el-descriptions-item label="上级部门">{{ detail.parentName || '顶层部门' }}</el-descriptions-item>
        <el-descriptions-item label="负责人">{{ detail.leaderName || '未设置' }}</el-descriptions-item>
        <el-descriptions-item label="联系电话">{{ detail.phone || '—' }}</el-descriptions-item>
        <el-descriptions-item label="邮箱">{{ detail.email || '—' }}</el-descriptions-item>
        <el-descriptions-item label="直属员工">{{ detail.userCount ?? 0 }} 人</el-descriptions-item>
        <el-descriptions-item label="下级部门">
          {{ detail.childCount ?? 0 }} 个（递归 {{ detail.descendantCount ?? 0 }} 个）
        </el-descriptions-item>
        <el-descriptions-item label="关联业务数据">{{ detail.businessRefCount ?? 0 }} 条</el-descriptions-item>
        <el-descriptions-item label="创建时间" :span="2">
          {{ detail.createTime ? formatDate(detail.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
        </el-descriptions-item>
      </el-descriptions>

      <el-alert
        v-if="(detail.businessRefCount ?? 0) > 0"
        class="ref-alert"
        type="warning"
        :closable="false"
        show-icon
        title="该部门下仍有业务数据，删除前需要先把客户 / 方案 / 项目 / 单据转到其他部门"
      />

      <div class="user-head">
        下属员工（{{ users.length }}）
        <span class="user-hint">只读；调岗请到「系统管理 - 用户管理」操作</span>
      </div>
      <el-table :data="users" size="small" class="saas-table" empty-text="该部门还没有员工">
        <el-table-column prop="nickname" label="姓名" min-width="110">
          <template #default="{ row }">{{ row.nickname || row.username || '—' }}</template>
        </el-table-column>
        <el-table-column prop="username" label="登录账号" min-width="110" />
        <el-table-column prop="mobile" label="手机号" min-width="130">
          <template #default="{ row }">{{ row.mobile || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 0 ? 'success' : 'info'">
              {{ row.status === 0 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="150">
          <template #default="{ row }">
            {{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '—' }}
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
    </template>
    <!--
      空状态原来只有一行灰字「从左侧选择一个部门查看详情」，
      占着 2/3 屏幕却不说这里能干什么。改成把能力列出来，
      用户不点也知道点进去会发生什么。
    -->
    <el-empty v-else description="还没有选择部门">
      <template #description>
        <div class="empty-title">还没有选择部门</div>
        <div class="empty-tip">
          从左侧组织架构里点一个部门，可以：查看详情 · 编辑 · 调整上级 · 查看下属员工
        </div>
      </template>
    </el-empty>
  </ContentWrap>
</template>

<script setup lang="ts">
import { formatDate } from '@/utils/formatTime'
import type { DeptDetailVO, DeptUserVO } from '@/api/saas/system/dept'

defineOptions({ name: 'SaasSystemDeptDetail' })

/**
 * 右侧详情面板：纯展示 + 事件上抛。
 *
 * 单独拆文件的原因：index.vue 里已经有「指标 + 树 + 表单 + 调上级弹窗」，
 * 详情面板再放进去会超过单文件 400 行的约定。
 */
defineProps<{
  detail: DeptDetailVO | null
  users: DeptUserVO[]
  loading: boolean
  /** 只有数据范围是「全部」（超管）时才显示编辑/删除按钮 */
  canWrite: boolean
}>()

const emit = defineEmits<{
  (e: 'edit', id: number): void
  (e: 'move', id: number): void
  (e: 'delete', row: DeptDetailVO): void
}>()
</script>

<style lang="scss" scoped>
.detail-panel {
  flex: 1;
  min-width: 0;
}

/* 空状态文字块：标题清楚、说明带能力清单，不要再是一行灰字 */
.empty-title {
  margin-bottom: 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary, var(--color-palette-303133));
}

.empty-tip {
  max-width: 380px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-secondary, var(--color-palette-909399));
}

.breadcrumb {
  margin-bottom: 12px;
}

.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.detail-title {
  display: flex;
  align-items: center;
  gap: 8px;

  .name {
    font-size: 18px;
    font-weight: 600;
    color: var(--text-primary, var(--color-palette-17407f));
  }
}

.detail-ops {
  display: flex;
  gap: 8px;
}

.detail-desc {
  margin-bottom: 12px;
}

.ref-alert {
  margin-bottom: 12px;
}

.user-head {
  margin-bottom: 8px;
  font-weight: 600;
  color: var(--text-primary, var(--color-palette-17407f));
}

.user-hint {
  margin-left: 12px;
  font-size: 12px;
  font-weight: 400;
  color: var(--text-secondary, var(--color-palette-8a8a9e));
}
</style>
