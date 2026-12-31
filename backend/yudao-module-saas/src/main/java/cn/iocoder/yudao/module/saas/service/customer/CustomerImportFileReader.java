/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.hutool.core.text.csv.CsvData;
import cn.hutool.core.text.csv.CsvReadConfig;
import cn.hutool.core.text.csv.CsvRow;
import cn.hutool.core.text.csv.CsvUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.enums.CustomerImportErrorCode;
import org.apache.fesod.sheet.FesodSheet;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 客户导入的文件读取：字节 → 「表头 + 数据行」
 *
 * 逻辑照搬 ProductImportService 的读文件部分（同一个 hutool CSV / Fesod Excel 组合），
 * 但不复用那个类：它是产品域的实现，里面一半是产品的类别/品牌/图片逻辑，
 * 抽公共基类会牵连两个域一起改，改动面比复制这 200 行更大。
 *
 * 三件必须做对的事：
 *   1. 表头别名识别 —— 客户文件是原系统导出的，列名和我们字段名不一致，不能要求客户改表头；
 *   2. 表头行探测 —— 原系统导出常带「XX公司客户清单」这种标题行，硬认第 1 行会一行都识别不出来；
 *   3. 编码判定 —— Windows 上「另存为 CSV」默认 GBK，直接按 UTF-8 读出来是锟斤拷，还不报错。
 */
class CustomerImportFileReader {

    /** 表头探测只看前 10 行 */
    private static final int HEADER_SCAN_ROWS = 10;

    /**
     * 表头别名表
     *
     * key 是系统字段名（也是预检结果里展示的名字），value 是该字段能认的列名。
     * 匹配规则是「归一化后完全相等」而不是 contains：「客户名称」和「公司名称」在
     * 客户域是两个字段（name / companyName），用 contains 必然串。
     */
    private static final Map<String, String[]> COLUMN_ALIASES = new LinkedHashMap<>();

    static {
        COLUMN_ALIASES.put("name", new String[]{"客户姓名", "姓名", "联系人", "客户联系人", "name"});
        // 「客户名称」在表单里是公司主体，别抢成联系人姓名
        COLUMN_ALIASES.put("companyName", new String[]{"客户名称", "公司名称", "公司", "单位名称",
                "companyname", "company"});
        COLUMN_ALIASES.put("phone", new String[]{"联系电话", "手机", "手机号", "电话", "联系方式",
                "phone", "mobile", "tel"});
        COLUMN_ALIASES.put("deptName", new String[]{"所属门店", "门店", "门店名称", "所属部门", "部门",
                "dept", "deptname"});
        COLUMN_ALIASES.put("projectName", new String[]{"项目名称", "项目", "小区", "楼盘", "projectname"});
        COLUMN_ALIASES.put("status", new String[]{"客户状态", "状态", "status"});
        COLUMN_ALIASES.put("level", new String[]{"客户级别", "级别", "等级", "level"});
        COLUMN_ALIASES.put("areaSize", new String[]{"房屋面积", "面积", "建筑面积", "面积（㎡）",
                "面积(㎡)", "areasize", "area"});
        COLUMN_ALIASES.put("houseType", new String[]{"房屋户型", "户型", "housetype"});
        COLUMN_ALIASES.put("regionCode", new String[]{"省市区编码", "区域编码", "省市区", "regioncode"});
        COLUMN_ALIASES.put("address", new String[]{"详细地址", "地址", "address"});
        COLUMN_ALIASES.put("stage", new String[]{"施工阶段", "阶段", "stage"});
        COLUMN_ALIASES.put("demand", new String[]{"客户需求", "需求", "demand"});
        COLUMN_ALIASES.put("remark", new String[]{"备注", "remark", "memo"});
        COLUMN_ALIASES.put("nextFollowTime", new String[]{"下次跟进", "下次跟进时间", "跟进时间",
                "nextfollowtime"});
    }

    /** 别名 → 字段 的反查表，静态初始化一次 */
    private static final Map<String, String> HEADER_TO_FIELD = new HashMap<>();

    static {
        COLUMN_ALIASES.forEach((field, aliases) -> {
            for (String alias : aliases) {
                HEADER_TO_FIELD.put(normalizeHeader(alias), field);
            }
        });
    }

    /**
     * 读成「表头 + 行 + 行号」
     *
     * 行号按文件真实行号给（含表头行、含被跳过的空行），这样用户在 Excel 里
     * 看到第 15 行有问题，报错就是第 15 行。
     */
    Sheet read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw fileError("请选择要导入的文件");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw fileError("读取上传文件失败：" + e.getMessage());
        }
        if (!isCsv(file.getOriginalFilename(), bytes) && !isExcel(bytes)) {
            throw fileError("只支持 .xlsx / .xls / .csv。如果是 .xlsm 或 WPS 的 .et，请另存为 xlsx 再上传");
        }
        List<Map<Integer, String>> raw = isExcel(bytes) ? readExcel(bytes) : readCsv(bytes);
        if (raw.isEmpty()) {
            throw fileError("文件里没有任何内容");
        }
        int headerIndex = detectHeaderRow(raw);
        if (headerIndex < 0) {
            throw fileError("没找到表头行。请确认前 10 行里有一行是列名（至少要有一列叫「客户姓名」），"
                    + "或先下载导入模板对照一下");
        }
        List<String> headers = new ArrayList<>();
        Map<Integer, String> headerRow = raw.get(headerIndex);
        int maxIndex = -1;
        for (Integer idx : headerRow.keySet()) {
            maxIndex = Math.max(maxIndex, idx);
        }
        for (int i = 0; i <= maxIndex; i++) {
            headers.add(headerRow.getOrDefault(i, ""));
        }
        Sheet sheet = new Sheet();
        sheet.headers = headers;
        sheet.rows = new ArrayList<>(raw.size());
        sheet.rowNos = new ArrayList<>(raw.size());
        for (int i = headerIndex + 1; i < raw.size(); i++) {
            Map<Integer, String> row = raw.get(i);
            if (isEmptyRow(row)) {
                continue;
            }
            sheet.rows.add(row);
            sheet.rowNos.add(i + 1);
        }
        return sheet;
    }

    /**
     * 表头 → 字段下标
     *
     * 必需列缺一个就直接报错：缺「客户姓名」是这份文件不是客户表；
     * 缺「所属门店」则每行都会因为 deptId 必填而失败（表单创建也是必填），
     * 与其让用户看 500 行一样的错误，不如在文件级说清楚。
     */
    Map<String, Integer> mapColumns(Sheet sheet) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < sheet.headers.size(); i++) {
            String field = HEADER_TO_FIELD.get(normalizeHeader(sheet.headers.get(i)));
            if (field != null) {
                columns.putIfAbsent(field, i);
            }
        }
        requireColumn(columns, "name");
        requireColumn(columns, "deptName");
        return columns;
    }

    /** 已识别的列，格式「表格里的列名: 系统字段」，预检页原样展示 */
    List<String> recognizedColumns(Sheet sheet, Map<String, Integer> columns) {
        List<String> list = new ArrayList<>();
        for (String header : sheet.headers) {
            if (!notBlank(header)) {
                continue;
            }
            String field = HEADER_TO_FIELD.get(normalizeHeader(header));
            if (field != null) {
                list.add(header.trim() + ": " + field);
            }
        }
        return list;
    }

    /** 未识别的列：不报错，但要让用户知道这些列被忽略了 */
    List<String> unrecognizedColumns(Sheet sheet) {
        List<String> list = new ArrayList<>();
        for (String header : sheet.headers) {
            if (notBlank(header) && !HEADER_TO_FIELD.containsKey(normalizeHeader(header))) {
                list.add(header.trim());
            }
        }
        return list;
    }

    // ==================== 内部 ====================

    private void requireColumn(Map<String, Integer> columns, String field) {
        if (columns.containsKey(field)) {
            return;
        }
        String[] aliases = COLUMN_ALIASES.get(field);
        String label = "name".equals(field) ? "客户姓名" : "所属门店";
        String hint = aliases == null ? "" : String.join("/", java.util.Arrays.copyOf(aliases,
                Math.min(3, aliases.length)));
        throw new ServiceException(CustomerImportErrorCode.IMPORT_HEADER_MISSING.getCode(),
                String.format(CustomerImportErrorCode.IMPORT_HEADER_MISSING.getMsg(), label, hint));
    }

    private List<Map<Integer, String>> readExcel(byte[] bytes) {
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes)) {
            // headRowNumber(0)：不要把第 1 行当表头吞掉，表头行由 detectHeaderRow 自己找
            List<Map<Integer, String>> rows = FesodSheet.read(in)
                    .headRowNumber(0)
                    .autoCloseStream(false)
                    .sheet()
                    .doReadSync();
            return rows == null ? new ArrayList<>() : rows;
        } catch (Exception e) {
            throw fileError("解析 Excel 失败：" + e.getMessage()
                    + "。建议用 Excel 打开后「另存为 xlsx」再试一次");
        }
    }

    private List<Map<Integer, String>> readCsv(byte[] bytes) {
        String text = decode(bytes);
        // skipEmptyRows=false / disableComment()：默认配置会吞掉空行和 # 开头的行，
        // 吞掉之后行号就和用户在 Excel 里看到的对不上，报错指错行比不报还糟
        CsvReadConfig config = CsvReadConfig.defaultConfig();
        config.setSkipEmptyRows(false);
        config.disableComment();
        CsvData data = CsvUtil.getReader(new StringReader(text), config).read();
        List<CsvRow> rows = data.getRows();
        List<Map<Integer, String>> result = new ArrayList<>(rows.size());
        for (CsvRow row : rows) {
            Map<Integer, String> map = new LinkedHashMap<>();
            for (int i = 0; i < row.size(); i++) {
                map.put(i, row.get(i));
            }
            result.add(map);
        }
        return result;
    }

    /** BOM → UTF-8；否则严格试 UTF-8，失败退 GBK（Windows「另存为 CSV」的默认编码） */
    private static String decode(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            try {
                return new String(bytes, Charset.forName("GBK"));
            } catch (Exception ignored) {
                return new String(bytes, StandardCharsets.UTF_8);
            }
        }
    }

    private static boolean isCsv(String filename, byte[] bytes) {
        if (filename != null) {
            String lower = filename.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".csv") || lower.endsWith(".txt")) {
                return true;
            }
        }
        return !isExcel(bytes);
    }

    /** xlsx 是 zip（PK），xls 是 OLE（D0CF11E0） */
    private static boolean isExcel(byte[] bytes) {
        if (bytes.length >= 4 && (bytes[0] & 0xFF) == 0x50 && (bytes[1] & 0xFF) == 0x4B) {
            return true;
        }
        return bytes.length >= 4 && (bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF
                && (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0;
    }

    /**
     * 表头探测：前 10 行里「能对上别名的列数」最多的那一行
     *
     * 必须有「客户姓名」这一列，否则宁可报错也不猜 —— 猜错的代价是整份文件按错的列导入。
     */
    private int detectHeaderRow(List<Map<Integer, String>> rows) {
        int best = -1;
        int bestHits = 0;
        int limit = Math.min(rows.size(), HEADER_SCAN_ROWS);
        for (int i = 0; i < limit; i++) {
            int hits = 0;
            boolean hasName = false;
            for (String cell : rows.get(i).values()) {
                String field = HEADER_TO_FIELD.get(normalizeHeader(cell));
                if (field != null) {
                    hits++;
                    if ("name".equals(field)) {
                        hasName = true;
                    }
                }
            }
            if (hasName && hits > bestHits) {
                bestHits = hits;
                best = i;
            }
        }
        return best;
    }

    /**
     * 表头归一化：去 BOM、去全角空格、去所有空白、去星号、去纯单位括号、转小写
     *
     * 只剥纯计量单位的括号（如「面积（㎡）」），「金额（含税）」这种括号里有语义的
     * 故意不剥：猜错了比不认更糟，它会落进未识别列让用户自己判断。
     */
    static String normalizeHeader(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace("\uFEFF", "").replace("\u3000", " ").replace("\u00A0", " ");
        t = t.replaceAll("\\s+", "").replace("*", "").replace("＊", "");
        t = t.replaceAll("[（(]\\s*(元|圆|块|人民币|rmb|cny|¥|\\$|㎡|m2|平米|平方米)\\s*[)）]", "");
        return t.toLowerCase(Locale.ROOT);
    }

    static String cell(Map<Integer, String> raw, Map<String, Integer> columns, String field) {
        Integer idx = columns.get(field);
        if (idx == null) {
            return null;
        }
        String v = raw.get(idx);
        if (v == null) {
            return null;
        }
        String trimmed = v.replace("\u3000", " ").trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isEmptyRow(Map<Integer, String> row) {
        for (String v : row.values()) {
            if (notBlank(v)) {
                return false;
            }
        }
        return true;
    }

    static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    static ServiceException fileError(String message) {
        return new ServiceException(CustomerImportErrorCode.IMPORT_FILE_INVALID.getCode(), message);
    }

    /** 从文件读出来的「表头 + 数据行」，rowNos 与 rows 一一对应 */
    static class Sheet {
        List<String> headers;
        List<Map<Integer, String>> rows;
        List<Integer> rowNos;
    }
}
