/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignSummaryRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignSyncRespVO;

import java.util.List;

/**
 * 项目签约 Service
 *
 * 签约横跨两个域：项目（prj_project）与电子合同（ele_contract）。
 * 合同一侧的写入全部通过 {@code EleContractService} 的既有方法完成，
 * 本项目**不复制**任何合同逻辑（模板校验、取号、撞号重试都在那边，
 * 复制一份的结果是两边取号规则慢慢走偏）。
 *
 * 项目侧只负责三件事：
 *   1. 什么时候允许发起签约（状态机 + 是否已签）
 *   2. 并发占位（contract_id IS NULL 的条件更新）
 *   3. 把合同结果同步回 sign_status / sign_time
 */
public interface ProjectSignService {

    /**
     * 发起项目签约：占位 → 建合同（草稿）→ 回写合同号，项目进入「签约中」
     */
    ProjectSignRespVO signProject(ProjectSignReqVO reqVO);

    /**
     * 取消签约：解绑合同，项目回到未签约
     *
     * 仅在「签约中」且合同未签署（1 草稿 / 2 待签署）时允许；
     * 已签署的合同解绑等于让客户手里的签字件凭空消失。
     */
    void cancelSign(Long projectId);

    /**
     * 确认签约：合同签署完成后由前端调用，把项目置为已签约并写签约时间
     */
    void confirmSign(Long projectId);

    /**
     * 同步签约状态：扫「签约中」的项目，逐条查合同状态，已签署的置为已签约
     *
     * confirm 依赖前端在签署成功后记得调一次 —— 用户关掉标签页、网络断了都会漏。
     * sync 是那种情况下的补救手段（手动触发，也可挂定时任务）。
     */
    ProjectSignSyncRespVO syncSignStatus();

    /**
     * 签约看板：已签约 / 未签约 / 签约中 / 本月签约数 / 签约总金额
     */
    ProjectSignSummaryRespVO getSignSummary();

    /**
     * 可用的合同模板（启用中），签约弹窗第一步的下拉
     *
     * 为什么不直接让前端调 /saas/contract/template/page：
     * 那个端点的权限点是 {@code saas:contract:template:query}，而发起签约的人
     * 往往只有 {@code saas:project:sign}（业务员不该看到全部合同模板的维护入口）。
     * 让弹窗依赖另一个域的权限，结果就是「有签约权限却选不到模板」。
     * 这里只回 id / 名称 / 页数 / 字段定义，够渲染表单，不暴露模板维护面。
     */
    List<EleContractTemplateRespVO> getSignTemplates();

}
