/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.linkage;

import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertEventDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectAcceptanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.aftersale.AftersaleMapper;
import cn.iocoder.yudao.module.saas.service.aftersale.AftersaleService;
import cn.iocoder.yudao.module.saas.service.aftersale.AftersaleServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 板块联动的落库执行器
 *
 * <p>为什么单独一个 Bean、且必须是 {@code REQUIRES_NEW}：
 * 调用方（确认验收 / 告警扫描）本身可能已经在事务里。联动失败不能把主流程一起拖回滚，
 * 但普通 REQUIRED 事务里抛出的 SQL 异常会把外层事务标成 rollback-only，即使 catch 住也会在提交时炸。
 * 用独立的新事务，失败只回滚联动自己的那一段，外层继续。
 */
@Service
public class LinkageTicketCreator {

    /** 工单来源：2 内部创建 3 项目转售后（见 crm_aftersale.source 注释） */
    private static final int SOURCE_INTERNAL = 2;
    private static final int SOURCE_PROJECT_AFTERSALE = 3;

    @Resource
    private AftersaleService aftersaleService;
    @Resource
    private AftersaleMapper aftersaleMapper;

    /**
     * 验收通过 → 回访工单
     *
     * @return 新工单的工单号
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public String createAcceptanceFollowupTicket(ProjectAcceptanceDO acceptance, ProjectDO project, Long typeId) {
        String stage = acceptance.getStageName() == null || acceptance.getStageName().isBlank()
                ? "" : "「" + acceptance.getStageName() + "」";
        AftersaleSaveReqVO req = new AftersaleSaveReqVO();
        req.setCustomerId(project.getCustomerId());
        req.setProjectId(project.getId());
        req.setTypeId(typeId);
        req.setUrgency(AftersaleServiceImpl.URGENCY_NORMAL);
        req.setSource(SOURCE_PROJECT_AFTERSALE);
        req.setProblemDesc(clip("项目「" + safe(project.getName()) + "」" + stage
                + "阶段验收通过，自动生成回访工单。请回访客户确认交付效果，如有问题及时安排处理。", 500));
        req.setRemark(clip("由板块联动「验收通过 → 回访工单」自动生成（验收单 "
                + safe(acceptance.getAcceptanceNo()) + "）", 250));
        return createAndReturnTicketNo(req);
    }

    /**
     * 设备严重告警 → 售后工单
     *
     * @return 新工单的工单号
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public String createAlertTicket(AlertEventDO event, DeviceDO device, ProjectDO project, Long typeId) {
        AftersaleSaveReqVO req = new AftersaleSaveReqVO();
        req.setCustomerId(project.getCustomerId());
        req.setProjectId(project.getId());
        req.setTypeId(typeId);
        req.setUrgency(AftersaleServiceImpl.URGENCY_URGENT);
        req.setSource(SOURCE_INTERNAL);
        req.setProblemDesc(clip("设备「" + safe(device.getFriendlyName()) + "」产生严重告警："
                + safe(event.getMessage()) + "。自动生成售后工单，请尽快排查处理。", 500));
        req.setRemark(clip("由板块联动「严重告警 → 售后工单」自动生成（告警规则 "
                + safe(event.getRuleName()) + "）", 250));
        return createAndReturnTicketNo(req);
    }

    // ==================== 私有 ====================

    private String createAndReturnTicketNo(AftersaleSaveReqVO req) {
        Long ticketId = aftersaleService.createAftersaleBySystem(req);
        AftersaleDO ticket = aftersaleMapper.selectById(ticketId);
        return ticket == null || ticket.getTicketNo() == null ? String.valueOf(ticketId) : ticket.getTicketNo();
    }

    private static String safe(String text) {
        return text == null ? "" : text;
    }

    private static String clip(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }
}