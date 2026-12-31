/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 客户导入的「一行」——文件里的一行解析 + 校验后的结果
 *
 * 为什么不直接拼 CustomerDO：
 *   1. 表格里写的是「所属门店」的名字，落库要换成 deptId，DO 装不下这个中间态；
 *   2. 一行可能有多个错（姓名空 + 手机号 10 位 + 门店不存在），
 *      错误要攒在行上一起返回，不能遇到第一个就抛异常中断整份文件；
 *   3. 行号必须保留文件里的真实行号（含表头），用户拿着行号能直接定位。
 */
@Data
public class CustomerImportRow {

    /** 文件里的真实行号（从 1 开始，含表头行与空行），报错时给用户看的就是这个数 */
    private int rowNo;

    // ==================== 原始文本 ====================
    private String name;
    private String companyName;
    private String projectName;
    private String phone;
    /** 「所属门店」列的原值，落库前换成 deptId */
    private String deptName;

    // ==================== 解析后的业务字段 ====================
    private Long deptId;
    private Integer status;
    private Integer level;
    private BigDecimal areaSize;
    private String houseType;
    private String regionCode;
    private String address;
    private String stage;
    private String demand;
    private String remark;
    private LocalDateTime nextFollowTime;

    /** 落库时才分配的客户编号（KH + yyyyMMdd + 4 位序号） */
    private String customerNo;

    /**
     * 手机号重复标记（文件内重复 / 库里已存在）
     *
     * 和「错误」分开记：预检要单独回答「其中重复多少行」，
     * 靠解析「原因文案里有没有『重复』」来判断太脆，改一个字就统计错。
     */
    private boolean duplicatePhone;

    /** 本行的字段级错误；非空表示这一行不会落库 */
    private final List<FieldError> errors = new ArrayList<>();

    public void addError(String field, String value, String reason) {
        errors.add(new FieldError(field, value, reason));
    }

    public boolean hasError() {
        return !errors.isEmpty();
    }

    /** 多行错误拼成一句话，失败明细里一行显示完（用「；」分隔，和产品导入同一口径） */
    public String joinReasons() {
        StringBuilder sb = new StringBuilder();
        for (FieldError e : errors) {
            if (sb.length() > 0) {
                sb.append("；");
            }
            sb.append(e.getReason());
        }
        return sb.toString();
    }

    /** 字段级错误。value 保留原始文本，用户才知道是哪个值写错了 */
    @Data
    public static class FieldError {
        private final String field;
        private final String value;
        private final String reason;
    }
}
