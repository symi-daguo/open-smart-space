/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

/**
 * 采购审批动作 / 单据类型枚举
 *
 * 只做「码 → 文案」的翻译，不参与状态机判断（状态机在各 Service 里）。
 * 之所以单独一个枚举而不是每个 Service 里各写一份 Map：
 * 同一个 pur_approval_log 表被要货单、采购单、合同三处写入，
 * 文案各写一份的话，日志页上同一个 action=2 会显示成「通过」和「审核通过」两种。
 */
public enum PurchaseApprovalActionEnum {

    SUBMIT(1, "提交"),
    PASS(2, "通过"),
    REJECT(3, "驳回"),
    CONVERT(4, "转采购单"),
    INSTOCK(5, "入库"),
    CANCEL(6, "作废"),
    AMOUNT_CHANGE(7, "变更金额"),
    EFFECT(8, "生效"),
    FINISH(9, "完结"),
    TERMINATE(10, "终止"),
    LINK_ORDER(11, "关联采购单");

    /** 单据类型：要货单 */
    public static final int DOC_REQUISITION = 1;
    /** 单据类型：采购单 */
    public static final int DOC_PURCHASE_ORDER = 2;
    /** 单据类型：合同 */
    public static final int DOC_CONTRACT = 3;

    private final int code;
    private final String label;

    PurchaseApprovalActionEnum(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /** 动作文案；未知码回退成「未知(n)」而不是空串，前端至少能看出有个没见过的动作 */
    public static String labelOf(Integer code) {
        if (code == null) {
            return "未知";
        }
        for (PurchaseApprovalActionEnum value : values()) {
            if (value.code == code) {
                return value.label;
            }
        }
        return "未知(" + code + ")";
    }

}
