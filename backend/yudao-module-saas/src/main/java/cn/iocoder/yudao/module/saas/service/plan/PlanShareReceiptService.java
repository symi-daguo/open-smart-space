/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptHandleReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptStatsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptSubmitReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptSubmitRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareReceiptDO;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 方案分享页客户回执 Service
 *
 * <p>对应《开源配套项目迭代建议与 Agent 学习手册》里「方案工作台：分享页回执」口径：
 * 客户点开分享页 → 确认方案 / 有疑问 / 想调整方案 / 预约沟通 → 回执落库；
 * 管理端可查看 / 处理，外部 Agent（企业工作台 / Hermes）可通过 MCP 工具拉取回执与方案确认率。
 *
 * <p>两类入口的安全边界不同：
 * <ul>
 *   <li><b>公开端（凭 token）</b>：授权只认 URL 里的 token，与 {@code getPublicData} 同口径
 *       （未撤销 + 未过期）；提交有独立限流；响应不回传联系方式与 IP</li>
 *   <li><b>管理端</b>：读取 / 处理回执都要按方案做部门归属校验，与分享列表 / 撤销同一套口径</li>
 * </ul>
 */
public interface PlanShareReceiptService {

    /**
     * 客户凭分享 token 提交回执（免登录）
     */
    PlanShareReceiptSubmitRespVO submitByToken(String token, PlanShareReceiptSubmitReqVO reqVO);

    /** 某方案下的全部回执（管理端；含待处理与已处理） */
    List<PlanShareReceiptRespVO> listByPlanId(Long planId);

    /**
     * 最近的客户回执（供 MCP 工具 / 企业工作台 / Hermes 拉取；按当前账号数据范围收束）
     *
     * @param planId      方案编号，可空（空 = 数据范围内全部方案）
     * @param status      处理状态：0=待处理 1=已处理，可空
     * @param receiptType 回执类型 1–4，可空
     * @param limit       最多返回条数（1–50，空按 20）
     */
    List<PlanShareReceiptRespVO> listRecent(Long planId, Integer status, Integer receiptType, Integer limit);

    /** 处理一条回执（标记已处理 + 处理备注） */
    Boolean handle(PlanShareReceiptHandleReqVO reqVO);

    /**
     * 回执与方案确认率统计
     *
     * @param planId 方案编号；为空时按当前账号的数据范围统计全部方案
     */
    PlanShareReceiptStatsRespVO stats(Long planId);

    /**
     * 某条分享链接的确认状态与回执摘要（供分享列表 / 公开端复用，内部走一次查询）
     */
    ShareSummary summaryByShareId(Long shareId);

    /**
     * 多条分享链接的回执摘要（管理端分享列表批量汇总，避免 N+1）
     */
    Map<Long, ShareSummary> summaryByShareIds(Collection<Long> shareIds);

    /** 回执类型中文名（未知类型返回「回执」） */
    static String typeName(Integer type) {
        if (type == null) {
            return "回执";
        }
        return switch (type) {
            case PlanShareReceiptDO.TYPE_CONFIRM -> "确认方案";
            case PlanShareReceiptDO.TYPE_QUESTION -> "有疑问";
            case PlanShareReceiptDO.TYPE_ADJUST -> "想调整方案";
            case PlanShareReceiptDO.TYPE_APPOINT -> "预约沟通";
            default -> "回执";
        };
    }

    /**
     * 一条分享链接的回执摘要
     *
     * @param receiptCount    回执总数
     * @param pendingCount    待处理回执数
     * @param confirmed       是否已确认（存在「确认方案」回执）
     * @param confirmTime     最近一次确认时间
     * @param confirmName     最近一次确认时填写的联系人称呼（可能为空）
     * @param lastReceiptTime 最近一条回执时间
     */
    record ShareSummary(int receiptCount, int pendingCount, boolean confirmed,
                        LocalDateTime confirmTime, String confirmName, LocalDateTime lastReceiptTime) {

        public static final ShareSummary EMPTY = new ShareSummary(0, 0, false, null, null, null);
    }
}