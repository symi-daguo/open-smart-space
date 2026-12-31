/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 客户导入的单行解析与字段校验
 *
 * 校验口径与 CustomerServiceImpl.validateCustomerForSave 保持一致（同一套规则的两处实现）：
 *   - 姓名必填；
 *   - 手机号可空，但有值必须是 11 位手机号（用的就是同一个正则 ^1[3-9]\d{9}$）；
 *   - 门店必填，且必须在库里存在（存在性由 Service 层批量查一次，这里只保证非空）。
 *
 * 为什么正则不换成「11 位数字」：表单新增客户时拦的就是 1[3-9] 开头，
 * 导入如果放宽，同一批数据「表单录不进、导入能进」，两边数据口径就分叉了。
 * 客户如果把座机写进「联系电话」列，会在预检里看到明确的行号与原因，改文件即可。
 */
class CustomerImportRowParser {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    private static final int NAME_MAX = 64;
    private static final int COMPANY_MAX = 128;
    private static final int PROJECT_MAX = 128;
    private static final int PHONE_MAX = 32;
    private static final int REGION_MAX = 32;
    private static final int ADDRESS_MAX = 255;
    private static final int HOUSE_MAX = 32;
    private static final int STAGE_MAX = 32;
    private static final int DEMAND_MAX = 1000;
    private static final int DEPT_NAME_MAX = 64;
    /** crm_customer.area_size 是 NUMERIC(8,2)，整数部分最多 6 位 */
    private static final BigDecimal AREA_MAX = new BigDecimal("999999.99");

    private static final DateTimeFormatter DT_MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DT_SECOND = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    List<CustomerImportRow> parseAll(CustomerImportFileReader.Sheet sheet, Map<String, Integer> columns) {
        List<CustomerImportRow> rows = new java.util.ArrayList<>(sheet.rows.size());
        for (int i = 0; i < sheet.rows.size(); i++) {
            rows.add(parseRow(sheet.rowNos.get(i), sheet.rows.get(i), columns));
        }
        return rows;
    }

    private CustomerImportRow parseRow(int rowNo, Map<Integer, String> raw, Map<String, Integer> columns) {
        CustomerImportRow row = new CustomerImportRow();
        row.setRowNo(rowNo);

        String name = cell(raw, columns, "name");
        if (!CustomerImportFileReader.notBlank(name)) {
            row.addError("name", "", "客户姓名不能为空");
        } else {
            checkLength(row, "name", "客户姓名", name, NAME_MAX);
        }
        row.setName(name);

        row.setCompanyName(cell(raw, columns, "companyName"));
        checkLength(row, "companyName", "客户名称", row.getCompanyName(), COMPANY_MAX);
        row.setProjectName(cell(raw, columns, "projectName"));
        checkLength(row, "projectName", "项目名称", row.getProjectName(), PROJECT_MAX);

        // 手机号可空；有值必须是 11 位手机号，且同一租户内不能重复（查库在 Service 层批量做）
        String phone = cell(raw, columns, "phone");
        if (CustomerImportFileReader.notBlank(phone)) {
            checkLength(row, "phone", "联系电话", phone, PHONE_MAX);
            if (!PHONE_PATTERN.matcher(phone).matches()) {
                row.addError("phone", phone, "联系电话必须是 11 位手机号（1 开头），座机请填到「备注」");
            }
        }
        row.setPhone(phone);

        String deptName = cell(raw, columns, "deptName");
        if (!CustomerImportFileReader.notBlank(deptName)) {
            row.addError("deptName", "", "所属门店不能为空");
        } else {
            checkLength(row, "deptName", "所属门店", deptName, DEPT_NAME_MAX);
        }
        row.setDeptName(deptName);

        row.setStatus(parseStatus(row, cell(raw, columns, "status")));
        row.setLevel(parseLevel(row, cell(raw, columns, "level")));
        row.setAreaSize(parseArea(row, cell(raw, columns, "areaSize")));

        row.setHouseType(cell(raw, columns, "houseType"));
        checkLength(row, "houseType", "房屋户型", row.getHouseType(), HOUSE_MAX);
        row.setRegionCode(cell(raw, columns, "regionCode"));
        checkLength(row, "regionCode", "省市区编码", row.getRegionCode(), REGION_MAX);
        row.setAddress(cell(raw, columns, "address"));
        checkLength(row, "address", "详细地址", row.getAddress(), ADDRESS_MAX);
        row.setStage(cell(raw, columns, "stage"));
        checkLength(row, "stage", "施工阶段", row.getStage(), STAGE_MAX);
        row.setDemand(cell(raw, columns, "demand"));
        checkLength(row, "demand", "客户需求", row.getDemand(), DEMAND_MAX);
        row.setRemark(cell(raw, columns, "remark"));
        row.setNextFollowTime(parseTime(row, cell(raw, columns, "nextFollowTime")));
        return row;
    }

    /**
     * 客户状态：1 资源 2 意向 3 签约 4 流失
     *
     * 中文和数字都认 —— 客户文件里写「意向客户」比写 2 常见得多。
     * 空值按 1（资源客户）处理，和表单默认值一致；写错的数字（比如 9）直接报错，
     * 猜成 1 会让「签约客户」悄悄变成「资源客户」，比导不进来更糟。
     */
    private Integer parseStatus(CustomerImportRow row, String raw) {
        if (!CustomerImportFileReader.notBlank(raw)) {
            return null;
        }
        String v = raw.trim();
        switch (v.toUpperCase(Locale.ROOT)) {
            case "1":
            case "资源":
            case "资源客户":
                return 1;
            case "2":
            case "意向":
            case "意向客户":
                return 2;
            case "3":
            case "签约":
            case "签约客户":
                return 3;
            case "4":
            case "流失":
            case "流失客户":
                return 4;
            default:
                row.addError("status", raw, "客户状态只能填 1/2/3/4，或 资源/意向/签约/流失");
                return null;
        }
    }

    /** 客户级别：正整数，空值不填（表单里也是选填） */
    private Integer parseLevel(CustomerImportRow row, String raw) {
        if (!CustomerImportFileReader.notBlank(raw)) {
            return null;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > 99) {
                row.addError("level", raw, "客户级别必须是 0-99 之间的整数");
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            row.addError("level", raw, "客户级别必须是数字");
            return null;
        }
    }

    /** 房屋面积：容忍「128.5㎡」「128.5 平方」，但不猜「暂无」→ 0（0 会让报价按 0 ㎡ 算） */
    private BigDecimal parseArea(CustomerImportRow row, String raw) {
        if (!CustomerImportFileReader.notBlank(raw)) {
            return null;
        }
        String original = raw.trim();
        String cleaned = original.replace("㎡", "").replace("m2", "").replace("M2", "")
                .replace("平方米", "").replace("平方", "").replace(",", "").replace("，", "")
                .replace("\u00A0", "").replace(" ", "").replace("\u3000", "").trim();
        if (cleaned.isEmpty()) {
            row.addError("areaSize", original, "房屋面积必须是数字");
            return null;
        }
        BigDecimal value;
        try {
            value = new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            row.addError("areaSize", original, "房屋面积必须是数字");
            return null;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            row.addError("areaSize", original, "房屋面积不能为负数");
            return null;
        }
        if (value.compareTo(AREA_MAX) > 0) {
            row.addError("areaSize", original, "房屋面积超过上限 " + AREA_MAX.toPlainString());
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 下次跟进时间
     *
     * 只认明确的日期写法（含 Excel 另存 CSV 时常见的 yyyy/MM/dd）：空着不报错，
     * 但写了看不懂的内容要报错 —— 静默丢掉会让「明天该跟的客户」从待跟进列表里消失。
     */
    private LocalDateTime parseTime(CustomerImportRow row, String raw) {
        if (!CustomerImportFileReader.notBlank(raw)) {
            return null;
        }
        String v = raw.trim().replace("/", "-");
        try {
            if (v.length() <= 10) {
                return LocalDate.parse(v, DateTimeFormatter.ISO_LOCAL_DATE).atStartOfDay();
            }
            if (v.length() == 16) {
                return LocalDateTime.parse(v, DT_MINUTE);
            }
            if (v.length() >= 19) {
                return LocalDateTime.parse(v.substring(0, 19), DT_SECOND);
            }
        } catch (DateTimeParseException ignored) {
            // 落到下面统一报错
        }
        row.addError("nextFollowTime", raw,
                "下次跟进时间格式应为 yyyy-MM-dd 或 yyyy-MM-dd HH:mm");
        return null;
    }

    private void checkLength(CustomerImportRow row, String field, String label, String value, int max) {
        if (value != null && value.length() > max) {
            row.addError(field, abbreviate(value),
                    label + "长度不能超过 " + max + " 个字符（当前 " + value.length() + "）");
        }
    }

    private static String cell(Map<Integer, String> raw, Map<String, Integer> columns, String field) {
        return CustomerImportFileReader.cell(raw, columns, field);
    }

    private static String abbreviate(String s) {
        return s.length() <= 60 ? s : s.substring(0, 60) + "…";
    }
}
