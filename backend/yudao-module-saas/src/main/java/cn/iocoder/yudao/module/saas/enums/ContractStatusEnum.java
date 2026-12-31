/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

/**
 * 电子合同状态
 *
 * 1 草稿 →（generate-pdf）2 待签署 →（sign）3 已签署；1/2 → 4 已作废
 *
 * 为什么用枚举而不是散在各处的魔法数字：签署的条件更新
 * （{@code WHERE id = ? AND status = 2}）和「已签署不许再改」的判断必须用同一个 2，
 * 两处各写一个 2、日后有人把「待签署」改成 3 号位，就会出现「状态机看着对、并发却签两次」。
 */
public enum ContractStatusEnum {

    DRAFT(1, "草稿"),
    PENDING_SIGN(2, "待签署"),
    SIGNED(3, "已签署"),
    VOIDED(4, "已作废");

    private final int status;
    private final String label;

    ContractStatusEnum(int status, String label) {
        this.status = status;
        this.label = label;
    }

    public int getStatus() {
        return status;
    }

    public String getLabel() {
        return label;
    }

    /** 状态文案；未知值原样回 "未知(x)"，方便前端不需要额外维护一份映射 */
    public static String labelOf(Integer status) {
        if (status == null) {
            return "未知";
        }
        for (ContractStatusEnum item : values()) {
            if (item.status == status) {
                return item.label;
            }
        }
        return "未知(" + status + ")";
    }

    public static boolean isSigned(Integer status) {
        return status != null && status == SIGNED.status;
    }

    public static boolean isVoided(Integer status) {
        return status != null && status == VOIDED.status;
    }

    /** 可编辑（改标题 / 字段值）：只有草稿 */
    public static boolean isEditable(Integer status) {
        return status != null && status == DRAFT.status;
    }

    /** 可作废：草稿 / 待签署。已签署不可作废，作废会让「客户签过字的合同」凭空消失 */
    public static boolean isVoidable(Integer status) {
        return status != null && (status == DRAFT.status || status == PENDING_SIGN.status);
    }

}
