/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchivePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveSaveReqVO;

import java.util.List;

/**
 * 客户问答归档 Service
 *
 * <p>站内 AI 助手 / 外部 Agent（MCP）/ 手工登记的问答统一沉淀到客户或项目下，
 * 供客户旅程时间线、接待详情与项目负责人长期追溯。
 */
public interface QaArchiveService {

    String SOURCE_CHAT = "chat";
    String SOURCE_MCP = "mcp";
    String SOURCE_MANUAL = "manual";

    /**
     * 新增归档；source 由调用通道传入（手工登记传 manual），不信任请求体里的 source
     *
     * @return 归档编号
     */
    Long create(QaArchiveSaveReqVO reqVO, String source, Long operatorUserId);

    /** 分页查询（按当前账号数据范围收束） */
    PageResult<QaArchiveRespVO> page(QaArchivePageReqVO reqVO);

    /** 某客户最近的问答归档（旅程时间线用） */
    List<QaArchiveRespVO> listByCustomer(Long customerId, int limit);

    /** 某项目最近的问答归档（项目负责人视角） */
    List<QaArchiveRespVO> listByProject(Long projectId, int limit);

    void delete(Long id);

    /** 生成一条归档记录并落库（不做鉴权，调用方已完成身份校验）；失败返回 null 由调用方决定是否忽略 */
    Long archiveQa(Long customerId, Long projectId, Long receptionId, String source,
                   Long sessionId, String question, String answer, String refsJson,
                   Long operatorUserId, Long deptId);

    /** 来源标签：chat 站内助手 / mcp MCP / manual 手工登记 */
    static String sourceLabel(String source) {
        if (SOURCE_CHAT.equals(source)) return "站内助手";
        if (SOURCE_MCP.equals(source)) return "MCP";
        if (SOURCE_MANUAL.equals(source)) return "手工登记";
        return source == null ? "未知" : source;
    }
}