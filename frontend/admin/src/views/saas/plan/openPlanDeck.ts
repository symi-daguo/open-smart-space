/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { ElMessage } from 'element-plus'
import { createPlanShare, listPlanShares } from '@/api/saas/plan/share'

/**
 * 打开静态演示册（public/plan-deck/index.html）。
 *
 * 演示册页面凭 planId + token 走公开分享接口取数，所以入口要先保证手上有一条
 * 「未撤销」的分享链接：有就复用最新一条；没有就按默认参数（演示模式、7 天有效、
 * 允许点设备、展示报价）自动建一条，再新窗口打开演示册。
 *
 * 不新增后端接口；token 取不到时给明确 toast，不打开空页面。
 *
 * @param planId 方案编号（雪花 id，字符串透传，不要 Number）
 */
export const openPlanDeck = async (planId: string | number | undefined | null) => {
  if (planId == null || String(planId) === '') {
    ElMessage.warning('当前方案还没有编号，无法打开演示册')
    return
  }
  const planIdStr = String(planId)

  let token = ''
  try {
    const shares = await listPlanShares(planIdStr)
    const valid = (shares || []).filter((s) => s.status === 0 && s.token)
    // 取列表里最新一条有效链接（后端按创建时间倒序）
    token = valid[0]?.token || ''
  } catch (e: any) {
    ElMessage.error(e?.message || '读取分享链接失败，请稍后重试')
    return
  }

  if (!token) {
    try {
      const created = await createPlanShare({
        planId: planIdStr,
        mode: 1, // 演示（只播动画）
        allowDevice: true,
        allowPrice: true,
        expireDays: 7,
        remark: '演示册分享'
      })
      token = created?.token || ''
    } catch (e: any) {
      ElMessage.error(e?.message || '自动生成分享链接失败，请先在「分享给客户」里生成链接')
      return
    }
  }

  if (!token) {
    ElMessage.error('未取得可用的分享令牌，演示册打开失败')
    return
  }

  const url = `${window.location.origin}/plan-deck/?planId=${encodeURIComponent(planIdStr)}&token=${encodeURIComponent(token)}`
  window.open(url, '_blank', 'noopener')
}
