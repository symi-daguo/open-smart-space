/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanExportSummaryRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.PlanDocErrorCode.*;

/**
 * 现场调试文件下发：设备点位表 / 调试清单 / HA 配置片段
 *
 * <h3>为什么这块是护城河（产品判断，写在代码里防以后被「简化」掉）</h3>
 * 报价单是「卖了什么」，这三份文件是「现场怎么装、怎么调」。
 * 同行把方案导成 Excel 就结束了，现场师傅还得自己抄点位、对型号、编实体名；
 * 我们把「房间 + 点位类型 + 型号 + 数量」直接给成师傅能打印、能签字的东西，
 * 装完还能拿 HA 配置片段回填。省下来的是施工队每天两小时的对单时间。
 *
 * <h3>字段来源全部可核对（没有一个是猜的）</h3>
 * <ul>
 *   <li>房间：plan_room.name</li>
 *   <li>点位类型：prd_category.name（prd_product 没有「点位类型」列，用类别名代替，见报告）</li>
 *   <li>品牌：prd_brand.name（经 prd_product.brand_id）</li>
 *   <li>型号：prd_product.model；设备名称：prd_product.name</li>
 *   <li>安装位置：plan_item.remark，缺失时退回房间名</li>
 * </ul>
 *
 * <p>点位图纸坐标（pos_x / pos_y）由另一路改动在加，本类<b>刻意不读</b>：
 * 依赖一个正在被同时修改的字段，等于让编译结果取决于别人什么时候提交；
 * 而且现场纸质清单上「二楼次卧」比「(312.5, 480.0)」有用。
 */
@Service
@Validated
public class PlanExportService {

    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 现场文档上限：超过这个量，纸质清单已经不可用，应该拆方案而不是继续导 */
    private static final int MAX_ROWS = 20_000;

    private static final String[] DEVICE_HEADERS = {
            "房间", "点位类型", "产品名称", "品牌", "型号", "数量", "备注"};
    private static final String[] COMMISSIONING_HEADERS = {
            "序号", "房间", "设备名称", "安装位置", "点位类型", "产品型号", "数量", "调试状态", "备注"};

    @Resource
    private PlanSnapshotLoader planExportSnapshotLoader;

    // ==================== B1 设备点位表 ====================

    public PlanExportFile exportDeviceList(Long planId, String format) {
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(planId);
        List<PlanItemDO> rows = orderedItems(snapshot);
        String typeLabel = "设备点位表";
        String ext = normalizeFormat(format);

        if ("json".equals(ext)) {
            List<Map<String, Object>> list = new ArrayList<>(rows.size());
            for (PlanItemDO item : rows) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("room", snapshot.roomName(item.getRoomId()));
                row.put("pointType", snapshot.pointType(item.getProductId()));
                row.put("productName", snapshot.productName(item.getProductId()));
                row.put("brand", snapshot.brandName(item.getProductId()));
                row.put("model", snapshot.productModel(item.getProductId()));
                row.put("quantity", nvl(item.getQuantity()));
                row.put("remark", item.getRemark());
                list.add(row);
            }
            return new PlanExportFile(fileName(snapshot, typeLabel, "json"),
                    PlanExportFile.JSON_CONTENT_TYPE, JsonUtils.toJsonString(list));
        }

        List<String[]> cells = new ArrayList<>(rows.size());
        for (PlanItemDO item : rows) {
            cells.add(new String[]{
                    snapshot.roomName(item.getRoomId()),
                    snapshot.pointType(item.getProductId()),
                    snapshot.productName(item.getProductId()),
                    snapshot.brandName(item.getProductId()),
                    snapshot.productModel(item.getProductId()),
                    String.valueOf(nvl(item.getQuantity())),
                    item.getRemark()});
        }
        return new PlanExportFile(fileName(snapshot, typeLabel, "csv"), PlanExportFile.CSV_CONTENT_TYPE,
                toCsv(DEVICE_HEADERS, cells));
    }

    // ==================== B2 调试清单 ====================

    /**
     * 给现场师傅的清单：多两列空栏（调试状态 / 备注），是给人手写签字的
     *
     * 这两列必须留空而不是填默认值：师傅在现场写「已通电」「缺一根网线」，
     * 预填成「待调试」会让整张表失去签字确认的意义。
     */
    public PlanExportFile exportCommissioning(Long planId, String format) {
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(planId);
        List<PlanItemDO> rows = orderedItems(snapshot);
        String typeLabel = "调试清单";
        String ext = normalizeFormat(format);

        if ("json".equals(ext)) {
            List<Map<String, Object>> list = new ArrayList<>(rows.size());
            for (int i = 0; i < rows.size(); i++) {
                PlanItemDO item = rows.get(i);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("seq", i + 1);
                row.put("room", snapshot.roomName(item.getRoomId()));
                row.put("deviceName", snapshot.productName(item.getProductId()));
                row.put("installLocation", installLocation(snapshot, item));
                row.put("pointType", snapshot.pointType(item.getProductId()));
                row.put("model", snapshot.productModel(item.getProductId()));
                row.put("quantity", nvl(item.getQuantity()));
                row.put("debugStatus", null);
                row.put("remark", null);
                list.add(row);
            }
            return new PlanExportFile(fileName(snapshot, typeLabel, "json"),
                    PlanExportFile.JSON_CONTENT_TYPE, JsonUtils.toJsonString(list));
        }

        List<String[]> cells = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            PlanItemDO item = rows.get(i);
            cells.add(new String[]{
                    String.valueOf(i + 1),
                    snapshot.roomName(item.getRoomId()),
                    snapshot.productName(item.getProductId()),
                    installLocation(snapshot, item),
                    snapshot.pointType(item.getProductId()),
                    snapshot.productModel(item.getProductId()),
                    String.valueOf(nvl(item.getQuantity())),
                    "",
                    ""});
        }
        return new PlanExportFile(fileName(snapshot, typeLabel, "csv"), PlanExportFile.CSV_CONTENT_TYPE,
                toCsv(COMMISSIONING_HEADERS, cells));
    }

    // ==================== B3 HA 配置片段 ====================

    /**
     * 生成 HA 的 group 骨架（纯字符串拼接，不引 YAML 库）
     *
     * <b>只生成骨架，不填 entities</b>：prd_product 里没有 entity_id（已核对 DDL），
     * iot_device.entity_id 是「本租户已接入的设备」，和产品库没有对应关系。
     * 硬凑一个 entity_id 出来，贴进 configuration.yaml 就是一堆 HA 启动失败。
     * 这里每个房间一个 group，entities 留空 [], 设备名写在注释里给现场对照填写。
     */
    public PlanExportFile exportHaConfig(Long planId) {
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(planId);
        PlanDO plan = snapshot.plan;
        String groupPrefix = toYamlKey(plan.getPlanNo() == null ? ("plan_" + plan.getId()) : plan.getPlanNo());
        String planName = plan.getName() == null ? "" : plan.getName();

        StringBuilder sb = new StringBuilder();
        sb.append("# 方案：").append(planName);
        if (plan.getPlanNo() != null) {
            sb.append("（").append(plan.getPlanNo()).append("）");
        }
        sb.append('\n');
        sb.append("# 客户：").append(snapshot.customerName() == null ? "-" : snapshot.customerName()).append('\n');
        sb.append("# 生成时间：").append(LocalDateTime.now().format(TIME_FMT)).append('\n');
        sb.append("# 用法：粘贴到 configuration.yaml 的对应分组，或作为 add-on 的 include\n");
        sb.append("# 注意：entities 需现场按实际实体填充 —— 产品库没有 entity_id 字段，\n");
        sb.append("#       实体名只有设备接入 HA 之后才存在，凭空生成会导致 HA 启动报错\n");
        sb.append("group:\n");

        Map<String, List<PlanItemDO>> byRoom = new LinkedHashMap<>();
        for (PlanItemDO item : orderedItems(snapshot)) {
            byRoom.computeIfAbsent(snapshot.roomName(item.getRoomId()), key -> new ArrayList<>()).add(item);
        }
        if (byRoom.isEmpty()) {
            sb.append("  ").append(groupPrefix).append("_all:\n");
            sb.append("    name: ").append(yamlQuote(planName)).append('\n');
            sb.append("    entities: []\n");
            return new PlanExportFile(fileName(snapshot, "HA配置", "yaml"),
                    PlanExportFile.YAML_CONTENT_TYPE, sb.toString());
        }
        for (Map.Entry<String, List<PlanItemDO>> entry : byRoom.entrySet()) {
            sb.append("  ").append(groupPrefix).append('_').append(toYamlKey(entry.getKey())).append(":\n");
            sb.append("    name: ").append(yamlQuote(entry.getKey())).append('\n');
            sb.append("    entities: []\n");
            for (PlanItemDO item : entry.getValue()) {
                sb.append("    # ")
                        .append(snapshot.productName(item.getProductId()))
                        .append(" × ").append(nvl(item.getQuantity()))
                        .append(item.getRemark() == null || item.getRemark().isBlank()
                                ? "" : "（" + item.getRemark() + "）")
                        .append('\n');
            }
        }
        return new PlanExportFile(fileName(snapshot, "HA配置", "yaml"),
                PlanExportFile.YAML_CONTENT_TYPE, sb.toString());
    }

    // ==================== 统计 ====================

    public PlanExportSummaryRespVO summary(Long planId) {
        // 统计接口允许「0 个点位」：导出中心要先告诉用户「导出 0 条」，
        // 而不是让他点了导出才发现方案是空的
        PlanSnapshotLoader.Snapshot snapshot = loadAuthorized(planId, false);
        Set<Long> productIds = new LinkedHashSet<>();
        snapshot.items.forEach(item -> {
            if (item.getProductId() != null) {
                productIds.add(item.getProductId());
            }
        });
        PlanExportSummaryRespVO vo = new PlanExportSummaryRespVO();
        vo.setPlanId(snapshot.plan.getId());
        vo.setPlanNo(snapshot.plan.getPlanNo());
        vo.setPlanName(snapshot.plan.getName());
        vo.setCustomerName(snapshot.customerName());
        vo.setItemCount(snapshot.items.size());
        vo.setRoomCount(roomCount(snapshot));
        vo.setProductCount(productIds.size());
        vo.setEntityFieldAvailable(Boolean.FALSE);
        return vo;
    }

    // ==================== 私有：加载与校验 ====================

    private PlanSnapshotLoader.Snapshot loadAuthorized(Long planId) {
        return loadAuthorized(planId, true);
    }

    /**
     * 加载 + 归属校验
     *
     * @param requireItems 导出类接口要求至少有一个点位（导空文件没有意义）；
     *                     统计接口传 false，它需要能把「0 条」如实告诉用户
     */
    private PlanSnapshotLoader.Snapshot loadAuthorized(Long planId, boolean requireItems) {
        PlanSnapshotLoader.Snapshot snapshot = planExportSnapshotLoader.load(planId);
        if (snapshot == null) {
            throw exception(PLAN_EXPORT_PLAN_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(snapshot.plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        if (requireItems && snapshot.items.isEmpty()) {
            throw exception(PLAN_EXPORT_EMPTY);
        }
        if (snapshot.items.size() > MAX_ROWS) {
            throw exception(PLAN_EXPORT_TOO_MANY, snapshot.items.size());
        }
        return snapshot;
    }

    private String normalizeFormat(String format) {
        if (format == null || format.isBlank() || "csv".equalsIgnoreCase(format)) {
            return "csv";
        }
        if ("json".equalsIgnoreCase(format)) {
            return "json";
        }
        throw exception(PLAN_EXPORT_FORMAT_INVALID);
    }

    /**
     * 按房间顺序拍平明细
     *
     * 现场是「一个房间一个房间装」的，所以导出必须按房间聚在一起，
     * 而不是按明细 id / 加入顺序 —— 后者会让同一个房间的设备散落在清单各处。
     */
    private List<PlanItemDO> orderedItems(PlanSnapshotLoader.Snapshot snapshot) {
        List<PlanItemDO> ordered = new ArrayList<>(snapshot.items.size());
        Set<Long> placed = new LinkedHashSet<>();
        for (PlanRoomDO room : snapshot.rooms) {
            for (PlanItemDO item : snapshot.items) {
                if (room.getId().equals(item.getRoomId())) {
                    ordered.add(item);
                    placed.add(item.getId());
                }
            }
        }
        for (PlanItemDO item : snapshot.items) {
            if (!placed.contains(item.getId())) {
                ordered.add(item);
            }
        }
        return ordered;
    }

    /** 安装位置：优先点位备注，没有就退回房间名（师傅至少知道去哪面墙） */
    private String installLocation(PlanSnapshotLoader.Snapshot snapshot, PlanItemDO item) {
        String remark = item.getRemark();
        return remark == null || remark.isBlank() ? snapshot.roomName(item.getRoomId()) : remark;
    }

    private int roomCount(PlanSnapshotLoader.Snapshot snapshot) {
        Set<String> rooms = new LinkedHashSet<>();
        snapshot.items.forEach(item -> rooms.add(snapshot.roomName(item.getRoomId())));
        return rooms.size();
    }

    // ==================== 私有：CSV / 文件名 ====================

    /** CSV：BOM 打头，逐行拼，含逗号/引号/换行的单元格整体加引号 */
    private static String toCsv(String[] headers, List<String[]> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append(PlanExportFile.BOM);
        appendCsvRow(sb, headers);
        for (String[] row : rows) {
            appendCsvRow(sb, row);
        }
        return sb.toString();
    }

    private static void appendCsvRow(StringBuilder sb, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(cells[i]));
        }
        sb.append("\r\n");
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needQuote = value.indexOf(',') >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        if (!needQuote) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    /** {planNo}_{客户名}_{类型}_{yyyyMMdd}.{ext}；非法字符替换成下划线，避免下载后名字残缺 */
    private static String fileName(PlanSnapshotLoader.Snapshot snapshot, String typeLabel, String ext) {
        String planNo = snapshot.plan.getPlanNo() == null ? ("PLAN" + snapshot.plan.getId()) : snapshot.plan.getPlanNo();
        String customer = snapshot.customerName() == null ? "未填客户" : snapshot.customerName();
        String date = LocalDate.now().format(FILE_DATE);
        return sanitize(planNo) + "_" + sanitize(customer) + "_" + sanitize(typeLabel) + "_" + date + "." + ext;
    }

    private static String sanitize(String text) {
        return text.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_").trim();
    }

    /** HA 的 group key 只允许小写字母 / 数字 / 下划线 */
    private static String toYamlKey(String text) {
        String key = text == null ? "" : text.toLowerCase().replaceAll("[^a-z0-9]+", "_");
        key = key.replaceAll("^_+|_+$", "");
        return key.isEmpty() ? "unnamed" : key;
    }

    /** YAML 双引号字符串：反斜杠和引号必须转义，否则 one-line 名字能把整段配置搞坏 */
    private static String yamlQuote(String text) {
        String value = text == null ? "" : text;
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static int nvl(Integer value) {
        return value == null ? 0 : value;
    }
}
