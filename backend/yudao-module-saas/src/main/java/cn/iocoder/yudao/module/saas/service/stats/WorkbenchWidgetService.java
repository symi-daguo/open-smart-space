/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchWidgetRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchWidgetSaveReqVO;

import java.util.List;

/**
 * 首页工作台卡片配置
 *
 * 只做「哪些卡片显示、什么顺序」，不碰卡片内容 ——
 * 内容由 /saas/stats/workbench 一次算好，前端按 widget_key 取对应字段渲染。
 */
public interface WorkbenchWidgetService {

    /** 全部卡片（含已关闭的，后台配置页要能看到全部） */
    List<WorkbenchWidgetRespVO> getWidgetList();

    /** 整体覆盖保存：提交的就是保存后生效的全部 */
    void saveWidgets(WorkbenchWidgetSaveReqVO reqVO);
}
