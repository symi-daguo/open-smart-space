/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 员工个体授权错误码（号段 1_110_015_xxx）
 *
 * 号段来源：写入前 grep 过全仓库（java + sql + ts），1_110_015 未占用；
 * 相邻段位已用：…013（库存/采购）、014（点位图图标）。
 */
public interface UserGrantErrorCode {

    /** 前端传的 userId 为空 / <= 0 */
    ErrorCode USER_GRANT_USER_ID_INVALID = new ErrorCode(1_110_015_000, "员工编号不合法");

    ErrorCode USER_GRANT_MENU_EMPTY = new ErrorCode(1_110_015_001, "请至少选择一个权限点");

    /** grant_type 只允许 1 / 2，传别的值直接拒绝，不猜意图 */
    ErrorCode USER_GRANT_TYPE_INVALID = new ErrorCode(1_110_015_002, "授权类型只能是 1（额外授予）或 2（显式拒绝）");

    /** 到期时间不能是过去：授完就过期会让人以为「给了但没生效」，排查成本极高 */
    ErrorCode USER_GRANT_EXPIRE_INVALID = new ErrorCode(1_110_015_003, "到期时间必须晚于当前时间");

    /** 只能授 system_menu 里 type=3 的按钮：页面级拒绝会让前端路由整片消失，不属于个体授权范畴 */
    ErrorCode USER_GRANT_MENU_NOT_BUTTON = new ErrorCode(1_110_015_004,
            "只能对「按钮」级权限做个体授权，菜单/目录请改用角色授权（不合法 {} 个）");

    ErrorCode USER_GRANT_MENU_NOT_EXISTS = new ErrorCode(1_110_015_005, "权限点不存在或已停用，请刷新后重试");

    /** 撤销一个本来就没有的授权：明确报错，避免「删了但没删掉」被当成成功 */
    ErrorCode USER_GRANT_NOT_EXISTS = new ErrorCode(1_110_015_006, "该员工没有这条个体授权，可能已被撤销");

    /** 原因必填，Service 兜底（VO 上有 @NotBlank，这里是给内部调用留的） */
    ErrorCode USER_GRANT_REASON_EMPTY = new ErrorCode(1_110_015_007, "请填写授权原因（审计要求）");

}
