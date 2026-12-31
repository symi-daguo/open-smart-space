/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 组织架构（system_dept 组织树）错误码（号段 1_110_009_0xx）
 *
 * 号段来源：写入前 grep 过全仓库（java + sql + ts），1_110_009 未被占用；
 * 已占用的相邻段位：1_110_008（库存/单据类）、1_110_007（采购/项目类）。
 *
 * <h3>为什么删除要分三个错误码</h3>
 * 「部门删不掉」对运营来说最常见的追问是「为什么」。
 * 有下级、有员工、有业务单据是三件完全不同的事，处理人也不同：
 * 前者去改组织树，中者去调岗，后者要先归档单据。合成一句「部门正在使用中」
 * 会让人反复试点、最后找技术支持。
 */
public interface OrgTreeErrorCode {

    // ==================== 部门 1_110_009_0xx ====================
    ErrorCode DEPT_NOT_EXISTS = new ErrorCode(1_110_009_000, "部门不存在");

    ErrorCode DEPT_HAS_CHILDREN = new ErrorCode(1_110_009_001,
            "该部门下还有 {} 个下级部门，请先把下级部门移到别处或删除");

    ErrorCode DEPT_HAS_USERS = new ErrorCode(1_110_009_002,
            "该部门下还有 {} 名员工，请先把员工调到其他部门");

    /** 11 张带 dept_id 的业务表汇总后的引用数，只给总数，不逐表报（报文会太长） */
    ErrorCode DEPT_HAS_BUSINESS = new ErrorCode(1_110_009_003,
            "该部门下还有 {} 条业务数据（客户/方案/项目/采购/库存/财务），请先归档或转移，避免数据失去归属");

    ErrorCode DEPT_MOVE_TO_SELF = new ErrorCode(1_110_009_004,
            "不能把部门移到自己下面");

    /**
     * 防成环：A 的上级不能是 A 的下级，否则递归取下级会死循环，
     * 组织树上会出现一个飘在空中的环，前端 el-tree 直接渲染不出来。
     */
    ErrorCode DEPT_MOVE_TO_DESCENDANT = new ErrorCode(1_110_009_005,
            "不能把「{}」移到它自己的下级「{}」下面，这会让组织树成环");

    ErrorCode DEPT_PARENT_NOT_EXISTS = new ErrorCode(1_110_009_006, "上级部门不存在，可能已被删除，请刷新后重试");

    ErrorCode DEPT_NAME_DUPLICATE = new ErrorCode(1_110_009_007,
            "同一上级下已存在同名部门「{}」，请换一个名称");

    /** 前端传的 id 为空或 <= 0（含 path 参数被塞了非数字时的兜底） */
    ErrorCode DEPT_ID_INVALID = new ErrorCode(1_110_009_008, "部门编号不合法");

    /** v1.1.2：请求的部门不在当前登录人的数据范围内 */
    ErrorCode DEPT_NOT_IN_SCOPE = new ErrorCode(1_110_009_009,
            "无权查看其他门店的部门信息，请联系管理员在组织架构中调整");

}
