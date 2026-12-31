/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 墙图求房间围合面单测（三室两卫真实数据）
 *
 * <p>数据来源：planId 2122966778399350785 的 plan_floorplan.designer_json 原文，
 * 落在 test/resources/plan/three-bed-two-bath.json（26 节点 / 33 墙 / 8 房间）。
 *
 * <p>锁死的是「旧算法错在哪」，每一条都对应一个已发生的数据事故：
 * <ol>
 *   <li>旧实现 8 间房合计 27.85 ㎡（墙包围盒 141.45 ㎡），客餐厅被夹成 2.64 ㎡；</li>
 *   <li>主卧与次卧的 rect 高度完全相同（同一个横墙格子），是「取最近两条平行线」的铁证；</li>
 *   <li>围合面数 < 房间数说明墙图没被正确求面（丢面 = 房间丢失）。</li>
 * </ol>
 */
class RoomFaceDeriverTest {

    private static final String RESOURCE = "/plan/three-bed-two-bath.json";

    private static List<double[]> walls;
    private static List<RoomFaceDeriver.Label> labels;
    private static RoomFaceDeriver.Result result;

    @BeforeAll
    static void loadAndDerive() throws Exception {
        JsonNode root;
        try (InputStream in = RoomFaceDeriverTest.class.getResourceAsStream(RESOURCE)) {
            assertNotNull(in, "测试数据缺失: " + RESOURCE);
            root = JsonUtils.parseTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }

        // 与 PlanDesignerServiceImpl.parseNodes / parseWalls 同一套解析口径
        Map<String, double[]> nodes = new HashMap<>();
        for (JsonNode node : root.get("nodes")) {
            nodes.put(node.get("id").asString(),
                    new double[]{node.get("x").asDouble(), node.get("y").asDouble()});
        }
        walls = new ArrayList<>();
        for (JsonNode wall : root.get("walls")) {
            double[] a = nodes.get(wall.get("a").asString());
            double[] b = nodes.get(wall.get("b").asString());
            if (a == null || b == null) {
                continue;
            }
            JsonNode t = wall.get("t");
            walls.add(new double[]{a[0], a[1], b[0], b[1],
                    t == null ? RoomFaceDeriver.DEFAULT_WALL_THICKNESS_MM : t.asDouble()});
        }
        labels = new ArrayList<>();
        for (JsonNode room : root.get("rooms")) {
            labels.add(new RoomFaceDeriver.Label(room.get("name").asString(),
                    room.get("x").asDouble(), room.get("y").asDouble()));
        }

        result = RoomFaceDeriver.derive(walls, labels);
        printTable(result);
    }

    @Test
    @DisplayName("整体推导没有失败，且每个标签点都落在某个围合面里（8/8）")
    void allRoomsMatched() {
        assertNull(result.getFailure(), "推导整体失败: " + result.getFailure());
        assertEquals(8, labels.size(), "测试数据应有 8 个房间标签点");

        int matched = 0;
        StringBuilder unmatched = new StringBuilder();
        for (RoomFaceDeriver.Room room : result.getRooms()) {
            if (room.isMatched()) {
                matched++;
            } else {
                unmatched.append(room.getName()).append('(').append(room.getReason()).append(") ");
            }
        }
        assertEquals(8, matched, "未匹配的房间: " + unmatched);
    }

    @Test
    @DisplayName("围合面数 ≥ 8（8 个房间至少各一面）")
    void facesAtLeastRooms() {
        assertTrue(result.getFaceCount() >= 8,
                "围合面只有 " + result.getFaceCount() + " 个，少于 8 间房；墙图求面丢面了");
    }

    @Test
    @DisplayName("8 间房面积合计落在 85~135 ㎡（旧实现只有 27.85 ㎡）")
    void totalAreaInRange() {
        double total = 0;
        for (RoomFaceDeriver.Room room : result.getRooms()) {
            total += room.getAreaSqm();
        }
        assertTrue(total >= 85 && total <= 135,
                String.format(Locale.ROOT, "8 间房合计 %.2f ㎡，不在 85~135 ㎡ 区间（旧实现 27.85 ㎡）", total));
    }

    @Test
    @DisplayName("客餐厅 ≥ 15 ㎡（旧实现 2.64 ㎡，被夹成 2.2m×1.2m）")
    void livingDiningNotSqueezed() {
        RoomFaceDeriver.Room living = findByName("客餐厅");
        assertTrue(living.getAreaSqm() >= 15,
                String.format(Locale.ROOT, "客餐厅只有 %.2f ㎡", living.getAreaSqm()));
    }

    @Test
    @DisplayName("主卧与次卧的 rect 高度不相等（旧实现完全相等，是错误特征）")
    void masterBedroomDiffersFromSecond() {
        RoomFaceDeriver.Room master = findByName("主卧");
        // 两个"次卧"取中间那间（标签点 y=8280，与主卧同排，正是旧实现里高度撞车的那个）
        RoomFaceDeriver.Room second = null;
        for (RoomFaceDeriver.Room room : result.getRooms()) {
            // 两个"次卧"：上边那间在 y≈140~3040，中间那间在 y≈6690~10130。
            // 与主卧同排、旧实现里高度撞车的正是中间那间。
            if ("次卧".equals(room.getName()) && room.getMinY() > 5000) {
                second = room;
                break;
            }
        }
        assertNotNull(second, "没有找到 y>5000 的次卧");
        double masterHeight = master.getMaxY() - master.getMinY();
        double secondHeight = second.getMaxY() - second.getMinY();
        assertNotEquals(masterHeight, secondHeight, 1e-6,
                String.format(Locale.ROOT, "主卧与次卧 rect 高度都是 %.0fmm，仍是旧算法的格子特征", masterHeight));
        assertTrue(masterHeight > 3000 && secondHeight > 3000,
                String.format(Locale.ROOT, "房间高度异常: 主卧 %.0fmm / 次卧 %.0fmm", masterHeight, secondHeight));
    }

    @Test
    @DisplayName("净轮廓确实内缩了半墙厚，且面积小于围合面原始面积")
    void netAreaShrunkByWallThickness() {
        double total = 0;
        for (RoomFaceDeriver.Room room : result.getRooms()) {
            assertTrue(room.getWallThicknessMm() >= 100 && room.getWallThicknessMm() <= 240,
                    room.getName() + " 墙厚中位数异常: " + room.getWallThicknessMm());
            // 净面积一定小于该房间外接矩形面积（内缩后不可能填满外接框）
            double envelopeArea = (room.getMaxX() - room.getMinX()) * (room.getMaxY() - room.getMinY()) / 1_000_000.0;
            assertTrue(room.getAreaSqm() <= envelopeArea + 1e-6,
                    room.getName() + " 净面积大于外接矩形，内缩没生效");
            total += envelopeArea;
        }
        // 外接矩形合计应该大于净面积合计（差额就是墙厚）
        double netTotal = 0;
        for (RoomFaceDeriver.Room room : result.getRooms()) {
            netTotal += room.getAreaSqm();
        }
        assertTrue(netTotal < total, "净面积合计不小于外接矩形合计，内缩没生效");
    }

    @Test
    @DisplayName("执行时间 < 50ms（预热后取 5 次最快值）")
    void fastEnough() {
        // JTS 首次调用要加载几何类，冷启动那一次不算 —— 线上导入也只会为整份方案付一次
        for (int i = 0; i < 3; i++) {
            RoomFaceDeriver.derive(walls, labels);
        }
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            long start = System.nanoTime();
            RoomFaceDeriver.derive(walls, labels);
            best = Math.min(best, System.nanoTime() - start);
        }
        double bestMs = best / 1_000_000.0;
        System.out.printf(Locale.ROOT, "[RoomFaceDeriver] 最优耗时 %.2f ms（阈值 50ms）%n", bestMs);
        assertTrue(bestMs < 50, String.format(Locale.ROOT, "推导耗时 %.2f ms ≥ 50ms", bestMs));
    }

    @Test
    @DisplayName("墙段太少 / 标签点在图外时逐间降级，不抛异常")
    void degradesGracefully() {
        RoomFaceDeriver.Result empty = RoomFaceDeriver.derive(new ArrayList<>(), labels);
        assertNotNull(empty.getFailure(), "没有墙时应该给出失败原因");
        assertEquals(8, empty.getRooms().size(), "降级结果仍要与标签点一一对应");
        for (RoomFaceDeriver.Room room : empty.getRooms()) {
            assertFalse(room.isMatched());
        }

        // 标签点放在远离户型的位置（负坐标），不能命中任何面，也不能抛异常
        List<RoomFaceDeriver.Label> outside = List.of(new RoomFaceDeriver.Label("图外", -50_000, -50_000));
        RoomFaceDeriver.Result far = RoomFaceDeriver.derive(walls, outside);
        assertNull(far.getFailure(), "墙图本身能出面，整体不该失败: " + far.getFailure());
        assertEquals(1, far.getRooms().size());
        assertFalse(far.getRooms().get(0).isMatched(), "图外标签点不该匹配到任何房间");
    }

    // ==================== 辅助 ====================

    private static RoomFaceDeriver.Room findByName(String name) {
        for (RoomFaceDeriver.Room room : result.getRooms()) {
            if (name.equals(room.getName())) {
                return room;
            }
        }
        throw new AssertionError("没有这个房间: " + name);
    }

    /** 把真实面积表打进测试输出，方便对账 */
    private static void printTable(RoomFaceDeriver.Result result) {
        System.out.printf(Locale.ROOT,
                "[RoomFaceDeriver] 墙段=%d 围合面=%d 包围盒=%.2f ㎡ 失败=%s%n",
                result.getWallCount(), result.getFaceCount(), result.getBboxAreaSqm(), result.getFailure());
        System.out.println("[RoomFaceDeriver] 房间        净面积㎡  墙厚mm  外接矩形(m)         顶点数");
        double total = 0;
        for (RoomFaceDeriver.Room room : result.getRooms()) {
            double w = Math.abs(room.getMaxX() - room.getMinX()) / 1000.0;
            double h = Math.abs(room.getMaxY() - room.getMinY()) / 1000.0;
            System.out.printf(Locale.ROOT, "%14s %9.2f %7.1f  %.2f × %.2f      %3d%n",
                    room.getName(), room.getAreaSqm(), room.getWallThicknessMm(), w, h, room.getXs().length);
            total += room.getAreaSqm();
        }
        System.out.printf(Locale.ROOT, "%14s %9.2f%n", "合计", total);
    }
}
