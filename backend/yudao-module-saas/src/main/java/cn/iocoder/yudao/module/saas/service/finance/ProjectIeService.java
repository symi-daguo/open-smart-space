/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeDetailRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIePageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeRespVO;

import java.util.List;

/**
 * 项目收支（项目维度）Service
 *
 * 与 {@link VoucherService} 并存，视角完全不同：
 *   - VoucherService  → 「哪天收了/付了多少钱」，一笔一行，可改可删可冲正
 *   - ProjectIeService → 「这个项目收了多少钱、还差多少」，一行一个项目，只读
 */
public interface ProjectIeService {

    /**
     * 项目收支分页（含顶部汇总）
     *
     * @param reqVO 筛选条件；deptId 会被收束成当前登录人真正能看的范围
     */
    ProjectIePageRespVO getProjectIePage(ProjectIePageReqVO reqVO);

    /**
     * 单个项目的收支明细（汇总头 + 流水）
     *
     * @param projectId 项目编号；不在当前登录人数据范围内时直接报错，不返回空列表
     */
    ProjectIeDetailRespVO getProjectIeDetail(Long projectId);

    /**
     * 导出用：把筛选条件下的全部行取出来（不分页）
     *
     * 与分页共用同一段 SQL 与同一套筛选，导出结果和列表逐行一致。
     *
     * @param reqVO 筛选条件（pageNo / pageSize 会被忽略）
     * @param maxRows 行数上限，超过就报错让用户先筛选
     */
    List<ProjectIeRespVO> getProjectIeRowsForExport(ProjectIePageReqVO reqVO, int maxRows);
}
