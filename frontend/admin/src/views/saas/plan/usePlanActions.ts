/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { ref } from 'vue'
import { ElLoading, ElMessageBox } from 'element-plus'
import { useRouter } from 'vue-router'
import { useMessage } from '@/hooks/web/useMessage'
import {
  copyPlan,
  deletePlan,
  generatePlanAiDraft,
  getPlanAiStatus,
  type PlanAiDraftVO
} from '@/api/saas/plan'
import { checkPermi } from '@/utils/permission'
import { openPlanDeck } from './openPlanDeck'

/**
 * 方案列表的动作集合
 *
 * 抽成 composable 是为了让 index.vue 只剩「选视图」这件事：
 * 9 个跳转 + 3 个弹窗塞在页面里，主逻辑会被淹掉，
 * 加一种视图就得在那堆动作里找插入点。
 */
export const usePlanActions = () => {
  const router = useRouter()
  const message = useMessage()

  /** 新建 / 编辑方案弹窗 */
  const editorRef = ref()
  /** 另存为模板弹窗 */
  const templateRef = ref()
  /** 成本核算弹窗：看单个方案的毛利明细 */
  const costVisible = ref(false)
  const costPlanId = ref('')

  const openEditor = (id?: string) => {
    editorRef.value?.open(id)
  }

  /**
   * 打开方案设计器（户型图 + 点位布置）
   *
   * 走独立路由而不是弹窗：画布需要整屏空间，且要保留浏览器的返回行为。
   * id 用 query 传，设计器刷新后仍能恢复同一个方案。
   */
  const openDesigner = (id: string) => {
    router.push({ path: '/plan/designer', query: { id } })
  }

  /**
   * 打开方案演示页
   *
   * @param share 直接拉起「分享给客户」弹窗。点「分享」的人就是要发链接，
   *              让他先看一遍演示再自己找按钮，等于白点一次。
   */
  const openViewer = (id: string, share = false) => {
    router.push({ path: '/plan/viewer', query: share ? { id, share: '1' } : { id } })
  }

  const goExport = (id: string) => {
    router.push({ name: 'SaasPlanExport', query: { planId: String(id) } })
  }

  /** 方案交付册：逐页改文案、选主题、导出 PDF */
  const goDoc = (id: string) => {
    router.push({ path: '/plan/doc', query: { id: String(id) } })
  }

  /** 一键下单：带 planId 进向导，新页面会自动加载预览与库存检查 */
  const goConvert = (id: string) => {
    router.push({ name: 'SaasPlanConvert', query: { planId: String(id) } })
  }

  /** 材料：进材料页并带上 planId，页面会自动切到「方案配材」并选中该方案 */
  const goMaterial = (id: string) => {
    router.push({ path: '/plan/material', query: { planId: String(id) } })
  }

  /**
   * 另存为模板
   *
   * 列表数据来自 /saas/plan/cost/page，方案名在 planName 上（不是 name），
   * 两者都兜一下，避免模板名默认值变成空串。
   */
  const openSaveAsTemplate = (row: any) => {
    templateRef.value?.open({ id: row.planId, name: row.planName || row.name || '' })
  }

  const openCost = (id: string) => {
    costPlanId.value = id
    costVisible.value = true
  }

  /**
   * 方案页「AI 生成（调 A）」对接位（v1.2.0 B-1）
   *
   * 默认关闭：只有后端配置了 AISERVICE_BASE_URL 与 AISERVICE_API_KEY 时状态接口才返回
   * enabled=true，方案列表的「更多」里才出现入口。点击后后端调 A 的 orders/intake →
   * draft-plan，把 A 方案 id / 封面图回填到 B 的 plan_main.ai_* 字段；
   * 配了 AISERVICE_WEB_BASE_URL 就新窗口打开 A 方案页（带 source=oss）。
   */
  const aiEnabled = ref(false)
  const loadAiStatus = async () => {
    if (!checkPermi(['saas:plan:query'])) {
      aiEnabled.value = false
      return
    }
    try {
      const status = await getPlanAiStatus()
      aiEnabled.value = !!status?.enabled
    } catch {
      aiEnabled.value = false
    }
  }

  /** 调用结果弹窗：展示 A 方案 id / 封面图 / 跳转链接（不自动 window.open，避免异步后被浏览器拦截） */
  const aiResultVisible = ref(false)
  const aiResult = ref<PlanAiDraftVO | null>(null)

  const handleAiDraft = async (row: any) => {
    const loadingInstance = ElLoading.service({
      text: '正在调用 AI 生成方案草稿（可能需要几十秒）…',
      background: 'rgba(0, 0, 0, 0.5)'
    })
    try {
      const res = await generatePlanAiDraft(String(row.planId ?? row.id))
      aiResult.value = res
      aiResultVisible.value = true
      message.success(res?.reused ? '已复用之前生成的 AI 方案' : 'AI 方案草稿已生成，已回填方案扩展字段')
    } finally {
      loadingInstance.close()
    }
  }

  /** 在 A 中查看方案：由用户点击触发，不会被浏览器弹窗拦截 */
  const openAiWebUrl = () => {
    const url = aiResult.value?.aiWebUrl
    if (url) {
      window.open(url, '_blank', 'noopener')
    }
  }

  /**
   * 删除方案
   *
   * @returns 真的删掉了才返回 true，调用方据此决定是否刷新
   */
  /**
   * 另存为新方案（历史方案复用）：可改副本名称，客户默认沿用源方案，
   * 明细按当前产品价重新算价，户型图与点位不继承。
   */
  const handleCopy = async (row: any): Promise<boolean> => {
    const planId = String(row.planId ?? row.id ?? '')
    const sourceName = row.name || row.planName || '方案'
    try {
      const { value } = await ElMessageBox.prompt('请输入新方案名称（客户默认沿用源方案，可进入编辑再改）', '另存为新方案', {
        inputValue: `${sourceName} 副本`,
        inputValidator: (v: string) => (v && v.trim().length > 0 ? true : '方案名称不能为空'),
        confirmButtonText: '确定',
        cancelButtonText: '取消'
      })
      await copyPlan({ planId, name: value.trim() })
      message.success('已另存为新方案（按当前产品价重新算价）')
      return true
    } catch {
      return false
    }
  }

  const handleDelete = async (id: string, name: string): Promise<boolean> => {
    await message.delConfirm(`确定删除方案「${name}」吗？方案里的房间与明细会一并删除。`)
    await deletePlan(id)
    message.success('删除成功')
    return true
  }

  /**
   * 「更多」下拉的动作分发
   *
   * 8 个操作平铺会把操作列撑到 420px 遮住数据列，所以收成下拉。
   * 权限判断在模板里做，这里只管分发。
   *
   * @returns true 表示数据变了，调用方需要刷新
   */
  const handleMoreAction = async (cmd: string, row: any): Promise<boolean> => {
    switch (cmd) {
      case 'template':
        openSaveAsTemplate(row)
        break
      case 'copy':
        return await handleCopy(row)
      case 'material':
        goMaterial(row.planId)
        break
      case 'cost':
        openCost(row.planId)
        break
      case 'convert':
        goConvert(row.planId)
        break
      case 'doc':
        goDoc(row.planId)
        break
      case 'export':
        goExport(row.planId)
        break
      case 'deck':
        openPlanDeck(row.planId)
        break
      case 'ai':
        await handleAiDraft(row)
        break
      case 'delete':
        return await handleDelete(row.planId, row.name || row.planName)
    }
    return false
  }

  return {
    editorRef,
    templateRef,
    costVisible,
    costPlanId,
    openEditor,
    openDesigner,
    openViewer,
    goExport,
    goDoc,
    goConvert,
    goMaterial,
    openSaveAsTemplate,
    openCost,
    handleDelete,
    handleMoreAction,
    aiEnabled,
    loadAiStatus,
    handleAiDraft,
    aiResultVisible,
    aiResult,
    openAiWebUrl
  }
}
