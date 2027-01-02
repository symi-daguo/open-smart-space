<!--
  Copyright (c) 2026 安徽肆米智能科技有限公司
  SPDX-License-Identifier: AGPL-3.0-only
-->

<template>
  <div class="reception-page">
    <div class="stat-grid">
      <div v-for="card in statCards" :key="card.key" class="stat-card" :class="card.tone">
        <div class="stat-label">{{ card.label }}</div>
        <div class="stat-value">{{ stats[card.key as keyof ReceptionStatsVO] ?? 0 }}</div>
      </div>
    </div>

    <ContentWrap>
      <el-form class="-mb-15px" :model="queryParams" ref="queryFormRef" :inline="true" label-width="76px">
        <el-form-item label="关键词" prop="keyword">
          <el-input
            v-model="queryParams.keyword"
            placeholder="客户 / 电话 / 接待单号 / 需求"
            clearable
            class="!w-240px"
            @keyup.enter="handleQuery"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-select v-model="queryParams.status" placeholder="全部" clearable class="!w-150px">
            <el-option v-for="(item, key) in STATUS_MAP" :key="key" :label="item.label" :value="Number(key)" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源" prop="source">
          <el-select v-model="queryParams.source" placeholder="全部" clearable class="!w-150px">
            <el-option v-for="s in SOURCE_OPTIONS" :key="s" :label="s" :value="s" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
          <el-button type="primary" plain @click="openForm('create')" v-hasPermi="['saas:customer:create']">
            <Icon icon="ep:plus" class="mr-5px" /> 新增接待
          </el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="list" class="mt-15px" row-key="id">
        <el-table-column label="接待单号" prop="receptionNo" min-width="170" />
        <el-table-column label="客户" min-width="140">
          <template #default="{ row }">
            <el-link type="primary" :underline="false" @click="openDetail(row)">{{ row.customerName }}</el-link>
            <div class="sub-text">{{ row.mobile || '-' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="来源" prop="source" width="90" />
        <el-table-column label="关联项目" min-width="130">
          <template #default="{ row }">{{ row.projectName || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">{{ row.statusLabel || STATUS_MAP[row.status]?.label || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="预算（元）" min-width="130">
          <template #default="{ row }">
            {{ budgetText(row.budgetMin, row.budgetMax) }}
          </template>
        </el-table-column>
        <el-table-column label="户型 / 面积" min-width="130">
          <template #default="{ row }">
            {{ row.houseType || '-' }}<span v-if="row.areaSqm"> · {{ row.areaSqm }}㎡</span>
          </template>
        </el-table-column>
        <el-table-column label="需求确认" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.requirement" :type="reqTagType(row.requirement.confirmStatus)" size="small">
              {{ row.requirement.confirmStatusLabel }}
            </el-tag>
            <span v-else class="sub-text">未建立</span>
          </template>
        </el-table-column>
        <el-table-column label="转写" width="76" align="center">
          <template #default="{ row }">{{ row.transcriptCount || 0 }}</template>
        </el-table-column>
        <el-table-column label="下一步" prop="nextAction" min-width="150" show-overflow-tooltip />
        <el-table-column label="创建时间" width="150">
          <template #default="{ row }">{{ row.createTime ? formatDate(row.createTime, 'YYYY-MM-DD HH:mm') : '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">工作台</el-button>
            <el-button link type="primary" @click="openForm('update', row)" v-hasPermi="['saas:customer:update']">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(row)" v-hasPermi="['saas:customer:delete']">删除</el-button>
          </template>
        </el-table-column>

        <template #empty>
          <TableEmptyState />
        </template>
      </el-table>
      <Pagination
        :total="total"
        v-model:page="queryParams.pageNo"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </ContentWrap>

    <el-dialog v-model="formVisible" :title="formMode === 'create' ? '新增接待登记' : '编辑接待登记'" width="760px" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="formRules" label-width="92px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="客户姓名" prop="customerName">
              <el-input v-model="formData.customerName" placeholder="请输入客户姓名" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="联系电话" prop="mobile">
              <el-input v-model="formData.mobile" placeholder="手机号或座机" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="关联客户" prop="customerId">
              <el-select
                v-model="formData.customerId"
                filterable
                clearable
                placeholder="可选：关联已建档客户，串联客户旅程"
                class="w-full"
                @change="handleCustomerChange"
              >
                <el-option
                  v-for="c in customerOptions"
                  :key="c.id"
                  :label="`${c.name}${c.phone ? ' · ' + c.phone : ''}`"
                  :value="String(c.id)"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="关联项目" prop="projectId">
              <el-select
                v-model="formData.projectId"
                filterable
                remote
                clearable
                :remote-method="loadProjects"
                :loading="projectLoading"
                placeholder="可选：关联项目"
                class="w-full"
              >
                <el-option
                  v-for="p in projectOptions"
                  :key="p.id"
                  :label="`${p.name}${p.projectNo ? ' · ' + p.projectNo : ''}`"
                  :value="String(p.id)"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="接待来源" prop="source">
              <el-select v-model="formData.source" class="w-full">
                <el-option v-for="s in SOURCE_OPTIONS" :key="s" :label="s" :value="s" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-select v-model="formData.status" class="w-full">
                <el-option v-for="(item, key) in STATUS_MAP" :key="key" :label="item.label" :value="Number(key)" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="预算下限" prop="budgetMin">
              <el-input-number v-model="formData.budgetMin" :min="0" :precision="2" :controls="false" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="预算上限" prop="budgetMax">
              <el-input-number v-model="formData.budgetMax" :min="0" :precision="2" :controls="false" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="户型" prop="houseType">
              <el-input v-model="formData.houseType" placeholder="如 三室两厅" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="面积（㎡）" prop="areaSqm">
              <el-input-number v-model="formData.areaSqm" :min="0" :precision="2" :controls="false" class="w-full" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="决策人" prop="decisionMaker">
              <el-input v-model="formData.decisionMaker" placeholder="业主 / 设计师 / 项目经理" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="优先级" prop="priority">
              <el-select v-model="formData.priority" class="w-full">
                <el-option label="普通" :value="1" />
                <el-option label="重要" :value="2" />
                <el-option label="紧急" :value="3" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="初步需求" prop="demand">
              <el-input v-model="formData.demand" type="textarea" :rows="2" placeholder="客户初步需求与关注点" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="下一步动作" prop="nextAction">
              <el-input v-model="formData.nextAction" placeholder="如 安排量房 / 发送方案报价" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注" prop="remark">
              <el-input v-model="formData.remark" type="textarea" :rows="2" placeholder="备注" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="formLoading" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" :title="`接待工作台 · ${detail.customerName || ''}`" size="72%">
      <div v-loading="detailLoading" class="detail-body">
        <el-descriptions :column="3" border size="small">
          <el-descriptions-item label="接待单号">{{ detail.receptionNo }}</el-descriptions-item>
          <el-descriptions-item label="联系电话">{{ detail.mobile || '-' }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusType(detail.status)">{{ detail.statusLabel }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="来源">{{ detail.source || '-' }}</el-descriptions-item>
          <el-descriptions-item label="预算">{{ budgetText(detail.budgetMin, detail.budgetMax) }}</el-descriptions-item>
          <el-descriptions-item label="户型 / 面积">
            {{ detail.houseType || '-' }} {{ detail.areaSqm ? `· ${detail.areaSqm}㎡` : '' }}
          </el-descriptions-item>
          <el-descriptions-item label="决策人">{{ detail.decisionMaker || '-' }}</el-descriptions-item>
          <el-descriptions-item label="下一步" :span="2">{{ detail.nextAction || '-' }}</el-descriptions-item>
          <el-descriptions-item label="初步需求" :span="3">{{ detail.demand || '-' }}</el-descriptions-item>
          <el-descriptions-item label="关联客户" :span="3">
            <span v-if="detail.customerId">客户编号 {{ detail.customerId }}</span>
            <span v-else class="sub-text">未关联已建档客户（在编辑中可关联客户编号）</span>
          </el-descriptions-item>
          <el-descriptions-item label="关联项目">{{ detail.projectName || '-' }}</el-descriptions-item>
        </el-descriptions>

        <el-divider content-position="left">接待复盘与跟进任务</el-divider>
        <el-form :model="reviewForm" label-width="96px" size="small">
          <el-row :gutter="16">
            <el-col :span="8">
              <el-form-item label="成单结果">
                <el-select v-model="reviewForm.outcome" class="w-full">
                  <el-option label="未成单" :value="0" />
                  <el-option label="已成单" :value="1" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="竞品信息">
                <el-input v-model="reviewForm.competitor" placeholder="可选" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="任务状态">
                <el-tag :type="reviewForm.taskStatus === 1 ? 'success' : 'warning'">
                  {{ reviewForm.taskStatus === 1 ? '已完成' : '待执行' }}
                </el-tag>
                <el-button
                  v-if="reviewId && reviewForm.taskStatus === 0"
                  link
                  type="success"
                  class="ml-8px"
                  @click="handleCompleteReviewTask"
                >完成跟进</el-button>
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="未成单原因">
                <el-input v-model="reviewForm.reason" placeholder="价格 / 竞品 / 预算 / 决策周期等" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="跟进任务">
                <el-input v-model="reviewForm.nextTask" placeholder="下一步跟进动作" />
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="任务截止">
                <el-date-picker v-model="reviewForm.nextTaskDue" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" class="w-full" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="改进措施">
                <el-input v-model="reviewForm.improvement" placeholder="下次接待如何改进" />
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="复盘总结">
            <el-input v-model="reviewForm.summary" type="textarea" :rows="2" />
          </el-form-item>
          <div class="section-actions">
            <el-button type="primary" size="small" @click="handleSaveReview" v-hasPermi="['saas:customer:update']">保存复盘</el-button>
          </div>
        </el-form>

        <el-divider content-position="left">需求确认单</el-divider>
        <el-form :model="reqForm" label-width="96px" size="small">
          <el-row :gutter="16">
            <el-col :span="8">
              <el-form-item label="预算下限">
                <el-input-number v-model="reqForm.budgetMin" :min="0" :precision="2" :controls="false" class="w-full" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="预算上限">
                <el-input-number v-model="reqForm.budgetMax" :min="0" :precision="2" :controls="false" class="w-full" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="确认状态">
                <el-tag :type="reqTagType(reqForm.confirmStatus)">{{ reqForm.confirmStatusLabel || '未建立' }}</el-tag>
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="户型">
                <el-input v-model="reqForm.houseType" placeholder="三室两厅" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="面积（㎡）">
                <el-input-number v-model="reqForm.areaSqm" :min="0" :precision="2" :controls="false" class="w-full" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="风格偏好">
                <el-input v-model="reqForm.stylePref" placeholder="现代 / 极简 / 原木" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="房间清单">
                <el-input v-model="reqForm.rooms" placeholder="客厅 / 主卧 / 次卧 / 厨房" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="智能重点">
                <el-input v-model="reqForm.smartFocus" placeholder="灯光 / 遮阳 / 安防 / 影音 / 暖通" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="决策人 / 角色">
                <el-input v-model="reqForm.decisionMaker" placeholder="决策人">
                  <template #append>
                    <el-input v-model="reqForm.decisionRole" placeholder="角色" class="!w-90px" />
                  </template>
                </el-input>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="时间计划">
                <el-input v-model="reqForm.timeline" placeholder="入住前完成联调" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="客户痛点">
                <el-input v-model="reqForm.painPoints" type="textarea" :rows="2" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="必备项 / 排除项">
                <el-input v-model="reqForm.mustHave" type="textarea" :rows="1" placeholder="必备项" />
                <el-input v-model="reqForm.excludeItems" type="textarea" :rows="1" placeholder="排除项" class="mt-5px" />
              </el-form-item>
            </el-col>
          </el-row>
          <div class="section-actions">
            <el-button @click="submitRequirement(0)" v-hasPermi="['saas:customer:update']">保存草稿</el-button>
            <el-button type="primary" @click="submitRequirement(1)" v-hasPermi="['saas:customer:update']">
              确认需求
            </el-button>
            <el-button
              v-if="reqForm.confirmStatus === 1 && canGeneratePlanDraft"
              type="success"
              :loading="generatingPlanDraft"
              @click="handleGeneratePlanDraft()"
            >
              生成方案草稿
            </el-button>
            <span v-if="reqForm.confirmStatus === 1 && reqForm.planId" class="sub-text ml-10px">
              已关联方案草稿，重复点击将复用
            </span>
            <span v-if="reqForm.confirmedTime" class="sub-text ml-10px">
              确认时间：{{ formatDate(reqForm.confirmedTime, 'YYYY-MM-DD HH:mm') }}
            </span>
          </div>
        </el-form>

        <el-divider content-position="left">接待转写</el-divider>
        <div class="transcript-bar">
          <el-input v-model="transcriptForm.audioName" placeholder="录音名称（可选）" class="!w-220px" />
          <el-input v-model="transcriptForm.audioUrl" placeholder="录音地址 http(s)://...（可留空，先建手工记录）" class="flex-1" />
          <el-button type="primary" :loading="transcribing" @click="handleTranscribe" v-hasPermi="['saas:customer:update']">
            提交转写
          </el-button>
        </div>
        <div class="transcript-bar">
          <el-button :loading="uploadingAudio" @click="triggerPickAudio" v-hasPermi="['saas:customer:update']">
            <Icon icon="ep:upload" class="mr-5px" />{{ pickedAudioName || '选择音频文件' }}
          </el-button>
          <el-button
            type="primary"
            plain
            :disabled="!pickedAudioFile"
            :loading="uploadingAudio"
            @click="handleUploadAudio"
            v-hasPermi="['saas:customer:update']"
          >
            上传并转写
          </el-button>
          <span class="sub-text">支持 webm / m4a / wav / mp3</span>
          <input ref="audioFileRef" type="file" accept="audio/*" class="hidden" @change="onAudioPicked" />
        </div>
        <el-alert
          v-if="!transcriptList.length"
          type="info"
          :closable="false"
          title="还没有转写记录：可配置 ASR 后提交录音地址自动转写，也可以不填地址直接创建手工记录后录入内容。"
        />
        <div v-for="t in transcriptList" :key="t.id" class="transcript-card">
          <div class="transcript-head">
            <div>
              <el-tag :type="transcriptTagType(t.status)" size="small">{{ t.statusLabel }}</el-tag>
              <span class="ml-10px">{{ t.audioName || '手工记录' }}</span>
              <span class="sub-text ml-10px">{{ t.createTime ? formatDate(t.createTime, 'YYYY-MM-DD HH:mm') : '' }}</span>
            </div>
            <el-button link type="danger" @click="handleDeleteTranscript(t)" v-hasPermi="['saas:customer:delete']">删除</el-button>
          </div>
          <el-alert v-if="t.errorMsg" :title="t.errorMsg" type="warning" :closable="false" class="mb-8px" />
          <el-form label-width="76px" size="small">
            <el-form-item label="原始转写">
              <div class="transcript-text">{{ t.transcript || '（无，可手工录入）' }}</div>
            </el-form-item>
            <el-form-item label="校对内容">
              <el-input v-model="t.editedTranscript" type="textarea" :rows="3" placeholder="校对后的转写内容" />
            </el-form-item>
            <el-form-item label="摘要">
              <el-input v-model="t.summary" placeholder="一句话摘要" />
            </el-form-item>
            <div class="section-actions">
              <el-button type="primary" size="small" @click="handleSaveTranscript(t)" v-hasPermi="['saas:customer:update']">
                保存校对
              </el-button>
            </div>
          </el-form>
        </div>

        <el-divider content-position="left">客户旅程</el-divider>
        <div v-if="!detail.customerId" class="sub-text">关联客户后可查看接待、需求、方案、合同、项目、售后与设备统一时间线。</div>
        <div v-else>
          <el-button size="small" :loading="journeyLoading" @click="loadJourney(detail.customerId!)">
            加载客户旅程
          </el-button>
          <div v-if="journey" class="mt-12px">
            <div class="sub-text mb-8px">
              {{ journey.customerName }} · {{ journey.phoneMasked || '未留电话' }} · 共 {{ journey.itemCount }} 个节点
            </div>
            <el-timeline v-if="journey.items.length">
              <el-timeline-item
                v-for="(item, idx) in journey.items"
                :key="`${item.type}-${item.id}-${idx}`"
                :timestamp="item.time ? formatDate(item.time, 'YYYY-MM-DD HH:mm') : '-'"
                placement="top"
              >
                <div class="journey-item">
                  <el-tag v-if="item.type === 'qa'" size="small" type="success" effect="dark">
                    <Icon icon="ep:chat-dot-round" class="mr-4px" />{{ item.typeLabel }}
                  </el-tag>
                  <el-tag v-else size="small" effect="plain">{{ item.typeLabel }}</el-tag>
                  <span class="journey-title">{{ item.title || item.no || '-' }}</span>
                  <el-tag size="small" type="info" v-if="item.statusLabel">{{ item.statusLabel }}</el-tag>
                  <span v-if="item.amount !== null && item.amount !== undefined" class="journey-amount">
                    ¥{{ Number(item.amount).toFixed(2) }}
                  </span>
                  <div v-if="item.extra" class="sub-text">{{ item.extra }}</div>
                </div>
              </el-timeline-item>
            </el-timeline>
            <el-empty v-else description="暂无旅程记录" :image-size="60" />
          </div>
        </div>

        <el-divider content-position="left">问答归档</el-divider>
        <div v-if="!detail.customerId" class="sub-text">未关联客户，无法归档问答。</div>
        <template v-else>
          <div class="section-actions mb-8px">
            <el-button size="small" :loading="qaLoading" @click="loadQaArchive">
              <Icon icon="ep:refresh" class="mr-5px" />刷新
            </el-button>
          </div>
          <div v-loading="qaLoading">
            <el-empty v-if="!qaList.length" description="暂无归档问答" :image-size="50" />
            <div v-for="q in qaList" :key="q.id" class="qa-card">
              <div class="qa-q">{{ q.question || '-' }}</div>
              <div class="qa-a">{{ (q.answer || '').slice(0, 120) }}{{ (q.answer || '').length > 120 ? '…' : '' }}</div>
              <div class="qa-meta">
                <el-tag size="small" type="info">{{ q.sourceLabel || q.source || '-' }}</el-tag>
                <span>{{ q.createTime ? formatDate(q.createTime, 'YYYY-MM-DD HH:mm') : '' }}</span>
                <span v-if="q.projectName">项目：{{ q.projectName }}</span>
              </div>
            </div>
          </div>
          <el-collapse class="qa-manual">
            <el-collapse-item title="手工归档一条问答" name="manual">
              <el-form label-width="76px" size="small">
                <el-form-item label="问题">
                  <el-input v-model="qaForm.question" type="textarea" :rows="2" placeholder="客户问了什么" />
                </el-form-item>
                <el-form-item label="答案">
                  <el-input v-model="qaForm.answer" type="textarea" :rows="3" placeholder="答复内容" />
                </el-form-item>
                <div class="section-actions">
                  <el-button type="primary" size="small" :loading="qaSaving" @click="submitQaArchive">归档</el-button>
                </div>
              </el-form>
            </el-collapse-item>
          </el-collapse>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { formatDate } from '@/utils/formatTime'
import { useUserStore } from '@/store/modules/user'
import {
  completeReceptionReviewTask,
  createQaArchive,
  createReception,
  deleteReception,
  deleteTranscript,
  generateRequirementPlanDraft,
  getCustomerJourney,
  getQaArchivePage,
  getReception,
  getReceptionPage,
  getReceptionReview,
  getReceptionStats,
  saveReceptionReview,
  saveRequirement,
  transcribeReception,
  updateReception,
  updateTranscript,
  uploadReceptionAudio,
  type CustomerJourneyVO,
  type QaArchiveVO,
  type ReceptionStatsVO,
  type ReceptionVO,
  type RequirementPlanDraftVO,
  type RequirementVO,
  type TranscriptVO
} from '@/api/saas/reception'
import { getCustomerPage } from '@/api/saas/customer'
import { getProjectPage } from '@/api/saas/project'

defineOptions({ name: 'SaasReception' })

const router = useRouter()
const message = useMessage()
const userStore = useUserStore()
const REQUIREMENT_PLAN_DRAFT_DELETED_CODE = 1100003014

// 生成方案草稿同时要求客户更新 + 方案创建权限（后端接口与服务层同样校验）
const canGeneratePlanDraft = computed(() => {
  const perms = userStore.permissions
  if (!perms || !perms.has) return false
  return (
    perms.has('*:*:*') ||
    (perms.has('saas:customer:update') && perms.has('saas:plan:create'))
  )
})

const STATUS_MAP: Record<number, { label: string; type: 'info' | 'primary' | 'warning' | 'success' | 'danger' }> = {
  0: { label: '待跟进', type: 'info' },
  1: { label: '跟进中', type: 'primary' },
  2: { label: '已转方案', type: 'warning' },
  3: { label: '已成交', type: 'success' },
  4: { label: '已流失', type: 'danger' }
}
const SOURCE_OPTIONS = ['到店', '来电', '线上咨询', '老客户转介绍', '其他']

const loading = ref(false)
const list = ref<ReceptionVO[]>([])
const total = ref(0)
const queryParams = reactive({ pageNo: 1, pageSize: 10, keyword: '', status: undefined as number | undefined, source: '' })
const queryFormRef = ref()
const stats = reactive<ReceptionStatsVO>({
  total: 0,
  pending: 0,
  following: 0,
  convertedToPlan: 0,
  won: 0,
  lost: 0,
  requirementDraft: 0,
  requirementConfirmed: 0
})
const statCards = [
  { key: 'total', label: '接待总数', tone: 'blue' },
  { key: 'pending', label: '待跟进', tone: 'gray' },
  { key: 'following', label: '跟进中', tone: 'cyan' },
  { key: 'convertedToPlan', label: '已转方案', tone: 'amber' },
  { key: 'won', label: '已成交', tone: 'green' },
  { key: 'lost', label: '已流失', tone: 'red' }
]

const statusType = (s?: number) => STATUS_MAP[s ?? 0]?.type || 'info'
const reqTagType = (s?: number): 'info' | 'success' | 'danger' => (s === 1 ? 'success' : s === 2 ? 'danger' : 'info')
const transcriptTagType = (s?: number): 'info' | 'success' | 'danger' => (s === 1 ? 'success' : s === 2 ? 'danger' : 'info')
const budgetText = (min?: number, max?: number) => {
  if (min == null && max == null) return '-'
  const fmt = (n?: number) => (n == null ? '' : Number(n).toLocaleString('zh-CN'))
  if (min != null && max != null) return `${fmt(min)} ~ ${fmt(max)}`
  return min != null ? `≥ ${fmt(min)}` : `≤ ${fmt(max)}`
}

const getList = async () => {
  loading.value = true
  try {
    const data = await getReceptionPage(queryParams)
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}
const loadStats = async () => {
  const data = await getReceptionStats()
  Object.assign(stats, data || {})
}
const handleQuery = () => {
  queryParams.pageNo = 1
  getList()
}
const resetQuery = () => {
  queryFormRef.value?.resetFields()
  queryParams.keyword = ''
  queryParams.status = undefined
  queryParams.source = ''
  handleQuery()
}

// ========== 新增 / 编辑 ==========
const formVisible = ref(false)
const formMode = ref<'create' | 'update'>('create')
const formLoading = ref(false)
const formRef = ref()
const formData = reactive<ReceptionVO>({ customerName: '', source: '到店', status: 0, priority: 1 })
const customerOptions = ref<any[]>([])
const projectOptions = ref<any[]>([])
const projectLoading = ref(false)
const loadCustomers = async () => {
  try {
    const data = await getCustomerPage({ pageNo: 1, pageSize: 50 })
    customerOptions.value = data?.list || []
  } catch {
    customerOptions.value = []
  }
}
const loadProjects = async (name?: string) => {
  projectLoading.value = true
  try {
    const data = await getProjectPage({ pageNo: 1, pageSize: 50, name: name || undefined })
    projectOptions.value = data?.list || []
  } catch {
    projectOptions.value = []
  } finally {
    projectLoading.value = false
  }
}
const handleCustomerChange = (id?: string) => {
  if (!id) return
  const c = customerOptions.value.find((x) => String(x.id) === String(id))
  if (!c) return
  if (!formData.customerName) formData.customerName = c.name || ''
  if (!formData.mobile) formData.mobile = c.phone || ''
  if (!formData.houseType) formData.houseType = c.houseType || ''
  if (!formData.areaSqm && c.areaSize) formData.areaSqm = Number(c.areaSize)
}
const formRules = {
  customerName: [{ required: true, message: '请输入客户姓名', trigger: 'blur' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}
const resetForm = () => {
  Object.assign(formData, {
    id: undefined,
    customerId: undefined,
    projectId: undefined,
    projectName: undefined,
    customerName: '',
    mobile: '',
    source: '到店',
    status: 0,
    budgetMin: undefined,
    budgetMax: undefined,
    houseType: '',
    areaSqm: undefined,
    decisionMaker: '',
    demand: '',
    priority: 1,
    nextAction: '',
    remark: ''
  })
}
const openForm = (mode: 'create' | 'update', row?: ReceptionVO) => {
  formMode.value = mode
  resetForm()
  if (!customerOptions.value.length) loadCustomers()
  if (!projectOptions.value.length) loadProjects()
  if (mode === 'update' && row) {
    Object.assign(formData, {
      id: row.id,
      customerId: row.customerId,
      projectId: row.projectId,
      projectName: row.projectName,
      customerName: row.customerName,
      mobile: row.mobile,
      source: row.source,
      status: row.status,
      budgetMin: row.budgetMin,
      budgetMax: row.budgetMax,
      houseType: row.houseType,
      areaSqm: row.areaSqm,
      decisionMaker: row.decisionMaker,
      demand: row.demand,
      priority: row.priority,
      nextAction: row.nextAction,
      remark: row.remark
    })
  }
  formVisible.value = true
}
const submitForm = async () => {
  await formRef.value?.validate()
  formLoading.value = true
  try {
    if (formMode.value === 'create') {
      await createReception({ ...formData })
      message.success('接待登记已创建')
    } else {
      await updateReception({ ...formData })
      message.success('接待登记已更新')
    }
    formVisible.value = false
    await Promise.all([getList(), loadStats()])
  } finally {
    formLoading.value = false
  }
}
const handleDelete = async (row: ReceptionVO) => {
  await message.delConfirm(`确认删除接待记录「${row.customerName}」？`)
  await deleteReception(row.id!)
  message.success('已删除')
  await Promise.all([getList(), loadStats()])
}

// ========== 接待工作台 ==========
const detailVisible = ref(false)
const reviewId = ref<string>()
const reviewForm = reactive<any>({ outcome: 0, reason: '', competitor: '', summary: '', improvement: '', nextTask: '', nextTaskDue: undefined, taskStatus: 0 })
const detailLoading = ref(false)
const detail = ref<ReceptionVO>({ customerName: '' })
const reqForm = reactive<RequirementVO>({ confirmStatus: 0 })
const transcriptList = ref<TranscriptVO[]>([])
const transcriptForm = reactive({ audioName: '', audioUrl: '' })
const transcribing = ref(false)
const audioFileRef = ref<HTMLInputElement>()
const pickedAudioFile = ref<File | null>(null)
const pickedAudioName = ref('')
const uploadingAudio = ref(false)
const journey = ref<CustomerJourneyVO | null>(null)
const journeyLoading = ref(false)
const qaList = ref<QaArchiveVO[]>([])
const qaLoading = ref(false)
const qaSaving = ref(false)
const qaForm = reactive({ question: '', answer: '' })

const resetReqForm = () => {
  Object.keys(reqForm).forEach((k) => delete (reqForm as any)[k])
  Object.assign(reqForm, {
    receptionId: detail.value.id,
    customerId: detail.value.customerId,
    budgetMin: detail.value.budgetMin,
    budgetMax: detail.value.budgetMax,
    houseType: detail.value.houseType,
    areaSqm: detail.value.areaSqm,
    decisionMaker: detail.value.decisionMaker,
    confirmStatus: 0
  })
}
const openDetail = async (row: ReceptionVO) => {
  detailVisible.value = true
  detailLoading.value = true
  journey.value = null
  qaList.value = []
  transcriptForm.audioName = ''
  transcriptForm.audioUrl = ''
  pickedAudioFile.value = null
  pickedAudioName.value = ''
  try {
    const data = await getReception(row.id!)
    detail.value = data || row
    if (data?.customerId) loadQaArchive()
    transcriptList.value = (data?.transcripts || []).map((t: TranscriptVO) => ({
      ...t,
      editedTranscript: t.editedTranscript || t.transcript || ''
    }))
    resetReqForm()
    if (data?.requirement) Object.assign(reqForm, data.requirement)
    reviewId.value = undefined
    Object.assign(reviewForm, { outcome: 0, reason: '', competitor: '', summary: '', improvement: '', nextTask: '', nextTaskDue: undefined, taskStatus: 0 })
    const review = await getReceptionReview(row.id!)
    if (review) {
      reviewId.value = review.id
      Object.assign(reviewForm, review)
    }
  } finally {
    detailLoading.value = false
  }
}
const handleSaveReview = async () => {
  const id = await saveReceptionReview({ ...reviewForm, receptionId: detail.value.id })
  reviewId.value = String(id)
  message.success('接待复盘已保存')
  const fresh = await getReceptionReview(detail.value.id!)
  if (fresh) Object.assign(reviewForm, fresh)
}

const handleCompleteReviewTask = async () => {
  if (!reviewId.value) return
  await completeReceptionReviewTask(reviewId.value)
  message.success('跟进任务已完成')
  const fresh = await getReceptionReview(detail.value.id!)
  if (fresh) Object.assign(reviewForm, fresh)
}

const submitRequirement = async (confirmStatus: number) => {
  await saveRequirement({ ...reqForm, receptionId: detail.value.id, confirmStatus })
  message.success(confirmStatus === 1 ? '需求已确认' : '需求草稿已保存')
  const fresh = await getReception(detail.value.id!)
  detail.value = fresh
  transcriptList.value = (fresh?.transcripts || []).map((t: TranscriptVO) => ({
    ...t,
    editedTranscript: t.editedTranscript || t.transcript || ''
  }))
  Object.assign(reqForm, fresh.requirement || { receptionId: fresh.id, confirmStatus: 0 })
  await Promise.all([getList(), loadStats()])
}

const generatingPlanDraft = ref(false)
const handleGeneratePlanDraft = async (force = false) => {
  if (!reqForm.id) return
  generatingPlanDraft.value = true
  try {
    let res: RequirementPlanDraftVO
    try {
      res = await generateRequirementPlanDraft(reqForm.id, force)
    } catch (err: any) {
      if (!force && Number(err?.code) === REQUIREMENT_PLAN_DRAFT_DELETED_CODE) {
        try {
          await message.confirm('关联的方案草稿已删除，是否重新生成一份新的方案草稿？', '方案草稿已删除')
        } catch {
          return
        }
        try {
          res = await generateRequirementPlanDraft(reqForm.id, true)
        } catch (retryErr: any) {
          message.error(retryErr?.message || '重新生成方案草稿失败')
          return
        }
      } else {
        message.error(err?.message || '生成方案草稿失败')
        return
      }
    }
    message.success(res.reused ? '已复用关联的方案草稿，正在打开方案设计器' : '方案草稿已生成，正在打开方案设计器')
    const fresh = await getReception(detail.value.id!)
    detail.value = fresh
    transcriptList.value = (fresh?.transcripts || []).map((t: TranscriptVO) => ({
      ...t,
      editedTranscript: t.editedTranscript || t.transcript || ''
    }))
    if (fresh?.requirement) Object.assign(reqForm, fresh.requirement)
    else reqForm.planId = res.planId
    await Promise.all([getList(), loadStats()])
    detailVisible.value = false
    await router.push({ path: '/plan/designer', query: { id: String(res.planId) } })
  } finally {
    generatingPlanDraft.value = false
  }
}
const handleTranscribe = async () => {
  transcribing.value = true
  try {
    const res = await transcribeReception({
      receptionId: detail.value.id,
      audioName: transcriptForm.audioName || undefined,
      audioUrl: transcriptForm.audioUrl || undefined
    })
    if (res?.status === 2) {
      message.warning(res.errorMsg || '已创建手工记录，可手工录入并校对')
    } else {
      message.success('转写完成，请校对')
    }
    transcriptForm.audioName = ''
    transcriptForm.audioUrl = ''
    const fresh = await getReception(detail.value.id!)
    detail.value = fresh
    transcriptList.value = (fresh?.transcripts || []).map((t: TranscriptVO) => ({
      ...t,
      editedTranscript: t.editedTranscript || t.transcript || ''
    }))
  } finally {
    transcribing.value = false
  }
}
const reloadDetail = async () => {
  const fresh = await getReception(detail.value.id!)
  detail.value = fresh
  transcriptList.value = (fresh?.transcripts || []).map((t: TranscriptVO) => ({
    ...t,
    editedTranscript: t.editedTranscript || t.transcript || ''
  }))
}
const triggerPickAudio = () => audioFileRef.value?.click()
const onAudioPicked = (ev: Event) => {
  const file = (ev.target as HTMLInputElement).files?.[0]
  if (!file) return
  pickedAudioFile.value = file
  pickedAudioName.value = file.name
}
const handleUploadAudio = async () => {
  if (!detail.value.id || !pickedAudioFile.value) return
  uploadingAudio.value = true
  try {
    const form = new FormData()
    form.append('receptionId', String(detail.value.id))
    form.append('file', pickedAudioFile.value, pickedAudioFile.value.name)
    if (transcriptForm.audioName) form.append('audioName', transcriptForm.audioName)
    const res = await uploadReceptionAudio(form)
    if (res?.status === 2) {
      message.warning(res.errorMsg || '音频转写失败，请更换录音重试')
    } else {
      message.success('音频已上传，转写完成后请校对')
    }
    pickedAudioFile.value = null
    pickedAudioName.value = ''
    if (audioFileRef.value) audioFileRef.value.value = ''
    await reloadDetail()
  } finally {
    uploadingAudio.value = false
  }
}
const loadQaArchive = async () => {
  if (!detail.value.customerId) {
    qaList.value = []
    return
  }
  qaLoading.value = true
  try {
    const data = await getQaArchivePage({ pageNo: 1, pageSize: 20, customerId: detail.value.customerId })
    qaList.value = data?.list || []
  } finally {
    qaLoading.value = false
  }
}
const submitQaArchive = async () => {
  if (!detail.value.customerId) {
    message.warning('未关联客户，无法归档问答')
    return
  }
  if (!qaForm.question.trim() || !qaForm.answer.trim()) {
    message.warning('问题和答案均为必填项')
    return
  }
  qaSaving.value = true
  try {
    await createQaArchive({
      customerId: detail.value.customerId,
      projectId: detail.value.projectId || undefined,
      receptionId: detail.value.id,
      source: 'manual',
      question: qaForm.question.trim(),
      answer: qaForm.answer.trim()
    })
    message.success('问答已归档')
    qaForm.question = ''
    qaForm.answer = ''
    await Promise.all([
      loadQaArchive(),
      detail.value.customerId ? loadJourney(detail.value.customerId) : Promise.resolve()
    ])
  } finally {
    qaSaving.value = false
  }
}
const handleSaveTranscript = async (t: TranscriptVO) => {
  if (!t.editedTranscript || !t.editedTranscript.trim()) {
    message.warning('请先填写校对内容')
    return
  }
  await updateTranscript({ id: t.id, editedTranscript: t.editedTranscript, summary: t.summary })
  message.success('转写校对已保存')
  const fresh = await getReception(detail.value.id!)
  detail.value = fresh
  transcriptList.value = (fresh?.transcripts || []).map((x: TranscriptVO) => ({
    ...x,
    editedTranscript: x.editedTranscript || x.transcript || ''
  }))
}
const handleDeleteTranscript = async (t: TranscriptVO) => {
  await message.delConfirm('确认删除这条转写记录？')
  await deleteTranscript(t.id!)
  message.success('已删除')
  const fresh = await getReception(detail.value.id!)
  detail.value = fresh
  transcriptList.value = (fresh?.transcripts || []).map((x: TranscriptVO) => ({
    ...x,
    editedTranscript: x.editedTranscript || x.transcript || ''
  }))
}
const loadJourney = async (customerId: string) => {
  journeyLoading.value = true
  try {
    journey.value = await getCustomerJourney(customerId)
  } finally {
    journeyLoading.value = false
  }
}

const route = useRoute()

onMounted(() => {
  getList()
  loadStats()
  // 全局搜索直达：?id=<receptionId> 落地打开接待工作台抽屉
  const directId = route.query.id
  if (typeof directId === 'string' && directId) {
    openDetail({ id: directId, customerName: '' } as any)
  }
})
</script>

<style scoped>
.reception-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
}
.stat-card {
  padding: 14px 16px;
  border-radius: 10px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
}
.stat-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.stat-value {
  margin-top: 6px;
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
}
.stat-card.blue .stat-value { color: var(--color-palette-2563eb); }
.stat-card.gray .stat-value { color: var(--color-palette-64748b); }
.stat-card.cyan .stat-value { color: var(--color-palette-0891b2); }
.stat-card.amber .stat-value { color: var(--color-palette-d97706); }
.stat-card.green .stat-value { color: var(--color-palette-16a34a); }
.stat-card.red .stat-value { color: var(--color-palette-dc2626); }
.sub-text {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.detail-body {
  padding-right: 8px;
}
.section-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}
.transcript-bar {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
}
.transcript-card {
  padding: 12px;
  margin-bottom: 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-fill-color-lighter);
}
.transcript-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  font-size: 13px;
}
.transcript-text {
  white-space: pre-wrap;
  color: var(--el-text-color-regular);
  line-height: 1.6;
}
.journey-item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.journey-title {
  font-weight: 500;
}
.journey-amount {
  color: var(--color-palette-d97706);
  font-weight: 600;
}
.flex-1 {
  flex: 1;
}
.hidden { display: none !important; }
.qa-card {
  padding: 10px 12px;
  margin-bottom: 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-fill-color-lighter);
}
.qa-q { font-weight: 500; margin-bottom: 4px; }
.qa-a { color: var(--el-text-color-regular); line-height: 1.6; margin-bottom: 6px; white-space: pre-wrap; }
.qa-meta { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; font-size: 12px; color: var(--el-text-color-secondary); }
.qa-manual { margin-top: 12px; }
.mb-8px { margin-bottom: 8px; }
.mt-5px { margin-top: 5px; }
.mt-12px { margin-top: 12px; }
.ml-10px { margin-left: 10px; }
.w-full { width: 100%; }
@media (max-width: 1200px) {
  .stat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
</style>