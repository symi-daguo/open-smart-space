/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 家具 → 房间几何归属单测（三室两卫真实数据）
 *
 * <p>数据来源：planId 2122966778399350785 的设计器 JSON 原文
 * （{@code test/resources/plan/three-bed-two-bath.json}，37 件家具 / 8 间房 / 33 面墙）。
 *
 * <p>锁死的是这次修复的核心事实：
 * <ol>
 *   <li>furniture_json 没有 room_id，按 room_id 分组永远是 0；</li>
 *   <li>按几何归属后，8 间房的件数合计（含未归属）必须等于 37；</li>
 *   <li>客餐厅 35 ㎡，里面必然有家具，件数不能是 0；</li>
 *   <li>单间件数不能为负、不能超过总数。</li>
 * </ol>
 */
class FurnitureRoomAssignTest {

    private static final String RESOURCE = "/plan/three-bed-two-bath.json";

    private static String rawJson;
    private static JsonNode root;
    private static List<double[]> walls;
    private static List<RoomFaceDeriver.Label> labels;
    private static RoomFaceDeriver.Result faces;

    @BeforeAll
    static void load() throws Exception {
        try (InputStream in = FurnitureRoomAssignTest.class.getResourceAsStream(RESOURCE)) {
            assertNotNull(in, "测试数据缺失: " + RESOURCE);
            rawJson = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        root = JsonUtils.parseTree(rawJson);

        // 与导入时同一套解析（PlanDesignerServiceImpl.parseNodes / parseWalls）
        Map<String, double[]> nodes = PlanDesignerServiceImpl.parseNodes(root);
        walls = PlanDesignerServiceImpl.parseWalls(root, nodes);
        labels = new ArrayList<>();
        for (JsonNode room : root.get("rooms")) {
            labels.add(new RoomFaceDeriver.Label(room.get("name").asString(),
                    room.get("x").asDouble(), room.get("y").asDouble()));
        }
        faces = RoomFaceDeriver.derive(walls, labels);
        assertNotNull(faces, "围合面推导结果不能为 null");
    }

    @Test
    @DisplayName("8 间房件数合计 + 未归属 = 37，且客餐厅 > 0")
    void assignsAllFurniture() {
        PlanDesignerRespVO.FloorplanVO floorplan = realFloorplan();
        FurnitureRoomAssigner.Summary summary = FurnitureRoomAssigner.assign(floorplan);

        int sum = 0;
        for (PlanDesignerRespVO.RoomVO room : floorplan.getRooms()) {
            int count = room.getFurnitureCount() == null ? -1 : room.getFurnitureCount();
            assertTrue(count >= 0, room.getName() + " 件数为负: " + count);
            assertTrue(count <= summary.getTotal(),
                    room.getName() + " 件数 " + count + " 超过总数 " + summary.getTotal());
            sum += count;
        }

        printTable(floorplan, summary);

        assertEquals(37, summary.getTotal(), "真实方案应有 37 件家具");
        assertEquals(summary.getTotal(), sum + summary.getUnassigned(),
                "Σ每间房 " + sum + " + 未归属 " + summary.getUnassigned() + " 必须等于总数");

        PlanDesignerRespVO.RoomVO living = findByName(floorplan.getRooms(), "客餐厅");
        assertNotNull(living, "没有找到客餐厅");
        assertTrue(living.getFurnitureCount() != null && living.getFurnitureCount() > 0,
                "客餐厅 35 ㎡，家具件数却是 " + living.getFurnitureCount());
    }

    @Test
    @DisplayName("重复调用幂等：第二次结果与第一次完全相同（不会累加）")
    void idempotent() {
        PlanDesignerRespVO.FloorplanVO floorplan = realFloorplan();
        FurnitureRoomAssigner.assign(floorplan);
        List<Integer> first = counts(floorplan);
        FurnitureRoomAssigner.Summary second = FurnitureRoomAssigner.assign(floorplan);
        assertEquals(first, counts(floorplan), "第二次归属把件数改变了");
        assertEquals(37, second.getTotal());
    }

    @Test
    @DisplayName("没有多边形时回退矩形；矩形也没有的房间跳过，不抛异常")
    void rectFallbackAndSkip() {
        PlanDesignerRespVO.FloorplanVO floorplan = new PlanDesignerRespVO.FloorplanVO();
        floorplan.setScaleRatio(new BigDecimal("1000")); // 1px = 1mm，方便心算
        floorplan.setDesignerJson("{\"nodes\":[{\"id\":\"a\",\"x\":0,\"y\":0},"
                + "{\"id\":\"b\",\"x\":10000,\"y\":0},{\"id\":\"c\",\"x\":10000,\"y\":10000}],"
                + "\"walls\":[{\"a\":\"a\",\"b\":\"b\",\"t\":120},{\"a\":\"b\",\"b\":\"c\",\"t\":120}]}");
        // 家具在 mm：原点 (0,0) → px 与 mm 同值
        floorplan.setFurnitureJson("[{\"x\":1000,\"y\":1000},{\"x\":9000,\"y\":9000}]");

        PlanDesignerRespVO.RoomVO rectRoom = new PlanDesignerRespVO.RoomVO();
        rectRoom.setName("矩形房");
        rectRoom.setShapeType(1);
        rectRoom.setRectX(BigDecimal.ZERO);
        rectRoom.setRectY(BigDecimal.ZERO);
        rectRoom.setRectW(new BigDecimal("5000"));
        rectRoom.setRectH(new BigDecimal("5000"));

        PlanDesignerRespVO.RoomVO emptyRoom = new PlanDesignerRespVO.RoomVO();
        emptyRoom.setName("没有几何");

        floorplan.setRooms(new ArrayList<>(List.of(rectRoom, emptyRoom)));

        FurnitureRoomAssigner.Summary summary = FurnitureRoomAssigner.assign(floorplan);
        assertEquals(2, summary.getTotal());
        assertEquals(1, rectRoom.getFurnitureCount(), "矩形内的那件应归属矩形房");
        assertEquals(1, summary.getUnassigned(), "矩形外的那件应计为未归属");
        assertEquals(0, emptyRoom.getFurnitureCount(), "没有几何的房间件数应为 0");
    }

    // ==================== 构造真实户型图 ====================

    /**
     * 把真实 JSON 组装成导入后的 VO 形态：designer_json 原文 + 家具数组 +
     * 由 RoomFaceDeriver 算出并按 {@code toPx} 转成像素的多边形。
     *
     * <p>像素换算与 {@code PlanDesignerServiceImpl#importDesignerJson} 逐字一致：
     * {@code px = (mm - 墙包围盒左上角) / 1000 * 119}。
     */
    private static PlanDesignerRespVO.FloorplanVO realFloorplan() {
        BigDecimal scaleRatio = new BigDecimal("119");
        double scale = scaleRatio.doubleValue();

        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        for (double[] wall : walls) {
            minX = Math.min(minX, Math.min(wall[0], wall[2]));
            minY = Math.min(minY, Math.min(wall[1], wall[3]));
        }

        PlanDesignerRespVO.FloorplanVO floorplan = new PlanDesignerRespVO.FloorplanVO();
        floorplan.setId(1L);
        floorplan.setName("户型图2 · 三室两卫");
        floorplan.setScaleRatio(scaleRatio);
        floorplan.setDesignerJson(rawJson);
        floorplan.setFurnitureJson(JsonUtils.toJsonString(root.get("furniture")));

        List<PlanDesignerRespVO.RoomVO> rooms = new ArrayList<>();
        for (RoomFaceDeriver.Room face : faces.getRooms()) {
            PlanDesignerRespVO.RoomVO room = new PlanDesignerRespVO.RoomVO();
            room.setName(face.getName());
            if (!face.isMatched()) {
                // 与导入一致：推不出围合面的房间落成矩形兜底，这里给一个远离家具的框
                room.setShapeType(1);
                room.setRectX(BigDecimal.valueOf(-1));
                room.setRectY(BigDecimal.valueOf(-1));
                room.setRectW(BigDecimal.ONE);
                room.setRectH(BigDecimal.ONE);
                rooms.add(room);
                continue;
            }
            List<PlanDesignerRespVO.PointVO> polygon = new ArrayList<>(face.getXs().length);
            for (int i = 0; i < face.getXs().length; i++) {
                PlanDesignerRespVO.PointVO point = new PlanDesignerRespVO.PointVO();
                point.setX(BigDecimal.valueOf(toPx(face.getXs()[i], minX, scale))
                        .setScale(2, RoundingMode.HALF_UP));
                point.setY(BigDecimal.valueOf(toPx(face.getYs()[i], minY, scale))
                        .setScale(2, RoundingMode.HALF_UP));
                polygon.add(point);
            }
            room.setShapeType(2);
            room.setPolygon(polygon);
            room.setRectX(BigDecimal.valueOf(toPx(face.getMinX(), minX, scale)));
            room.setRectY(BigDecimal.valueOf(toPx(face.getMinY(), minY, scale)));
            room.setRectW(BigDecimal.valueOf(toPx(face.getMaxX(), minX, scale)
                    - toPx(face.getMinX(), minX, scale)));
            room.setRectH(BigDecimal.valueOf(toPx(face.getMaxY(), minY, scale)
                    - toPx(face.getMinY(), minY, scale)));
            room.setAreaSqm(BigDecimal.valueOf(face.getAreaSqm()).setScale(2, RoundingMode.HALF_UP));
            rooms.add(room);
        }
        floorplan.setRooms(rooms);
        return floorplan;
    }

    private static double toPx(double mm, double originMm, double scale) {
        return (mm - originMm) / 1000.0 * scale;
    }

    // ==================== 辅助 ====================

    private static List<Integer> counts(PlanDesignerRespVO.FloorplanVO floorplan) {
        List<Integer> result = new ArrayList<>();
        for (PlanDesignerRespVO.RoomVO room : floorplan.getRooms()) {
            result.add(room.getFurnitureCount());
        }
        return result;
    }

    private static PlanDesignerRespVO.RoomVO findByName(List<PlanDesignerRespVO.RoomVO> rooms, String name) {
        for (PlanDesignerRespVO.RoomVO room : rooms) {
            if (name.equals(room.getName())) {
                return room;
            }
        }
        return null;
    }

    /** 把真实件数表打进测试输出，方便和 PPTX / 分享响应逐行对账 */
    private static void printTable(PlanDesignerRespVO.FloorplanVO floorplan,
                                   FurnitureRoomAssigner.Summary summary) {
        System.out.println("[FurnitureRoomAssign] 房间        面积㎡  家具件数");
        int sum = 0;
        for (PlanDesignerRespVO.RoomVO room : floorplan.getRooms()) {
            int count = room.getFurnitureCount() == null ? 0 : room.getFurnitureCount();
            System.out.printf(Locale.ROOT, "%16s %8s %8d%n", room.getName(),
                    room.getAreaSqm() == null ? "-" : room.getAreaSqm().setScale(2, RoundingMode.HALF_UP),
                    count);
            sum += count;
        }
        System.out.printf(Locale.ROOT, "%16s %8s %8d%n", "Σ每间房", "", sum);
        System.out.printf(Locale.ROOT, "%16s %8s %8d%n", "未归属", "", summary.getUnassigned());
        System.out.printf(Locale.ROOT, "%16s %8s %8d%n", "总数", "", summary.getTotal());
    }
}
