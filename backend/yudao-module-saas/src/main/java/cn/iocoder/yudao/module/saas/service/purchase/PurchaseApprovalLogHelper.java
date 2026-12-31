/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseApprovalLogRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseApprovalLogDO;
import cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseApprovalLogMapper;
import cn.iocoder.yudao.module.saas.enums.PurchaseApprovalActionEnum;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 审批留痕读写助手
 *
 * 要货单与合同都要「写一条日志、读一串日志并补操作人姓名」，
 * 这段逻辑放两份就会出现两种文案与两种排序 —— 日志页上一眼就能看出来。
 * 抽成一个组件而不是各 Service 复制，是因为它没有任何业务判断，纯粹是存取 + 翻译。
 *
 * 写日志必须与业务动作在同一事务里：日志失败则业务回滚。
 * 反过来（吞异常）会出现「单子已通过但查不到谁批的」，而留痕的意义正是事后追责。
 */
@Component
public class PurchaseApprovalLogHelper {

    private static final int REMARK_MAX_LENGTH = 255;

    @Resource
    private PurchaseApprovalLogMapper logMapper;
    @Resource
    private AdminUserApi adminUserApi;

    public void write(int docType, Long docId, String docNo,
                      PurchaseApprovalActionEnum action, String opinion) {
        PurchaseApprovalLogDO row = new PurchaseApprovalLogDO();
        row.setDocType(docType);
        row.setDocId(docId);
        row.setDocNo(docNo);
        row.setAction(action.getCode());
        row.setOperatorId(SecurityFrameworkUtils.getLoginUserId());
        row.setOpinion(clip(opinion));
        logMapper.insert(row);
    }

    /** 金额变更留痕：改动前后额度都记，事后能复盘「当时批的是多少」 */
    public void writeAmount(int docType, Long docId, String docNo,
                            BigDecimal before, BigDecimal after, String reason) {
        PurchaseApprovalLogDO row = new PurchaseApprovalLogDO();
        row.setDocType(docType);
        row.setDocId(docId);
        row.setDocNo(docNo);
        row.setAction(PurchaseApprovalActionEnum.AMOUNT_CHANGE.getCode());
        row.setOperatorId(SecurityFrameworkUtils.getLoginUserId());
        row.setOpinion(clip(reason));
        row.setAmountBefore(before);
        row.setAmountAfter(after);
        logMapper.insert(row);
    }

    /** 一张单据的留痕时间轴（含操作人姓名与动作文案） */
    public List<PurchaseApprovalLogRespVO> listByDoc(int docType, Long docId) {
        List<PurchaseApprovalLogDO> logs = logMapper.selectListByDoc(docType, docId);
        if (logs.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = logs.stream().map(PurchaseApprovalLogDO::getOperatorId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Map.of() : adminUserApi.getUserMap(userIds);

        List<PurchaseApprovalLogRespVO> vos = new ArrayList<>(logs.size());
        for (PurchaseApprovalLogDO row : logs) {
            PurchaseApprovalLogRespVO vo = BeanUtils.toBean(row, PurchaseApprovalLogRespVO.class);
            vo.setActionLabel(PurchaseApprovalActionEnum.labelOf(row.getAction()));
            AdminUserRespDTO operator = row.getOperatorId() == null ? null : users.get(row.getOperatorId());
            if (operator != null) {
                vo.setOperatorName(operator.getNickname());
            }
            vos.add(vo);
        }
        return vos;
    }

    private static String clip(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= REMARK_MAX_LENGTH ? text : text.substring(0, REMARK_MAX_LENGTH);
    }

}
