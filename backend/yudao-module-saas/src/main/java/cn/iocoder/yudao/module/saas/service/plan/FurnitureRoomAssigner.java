/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 家具 → 房间的几何归属（每间房到底摆了几件）
 *
 * <h3>为什么按几何归属，而不是按 room_id 分组</h3>
 * {@code plan_floorplan.furniture_json} 是外部设计器导出的原样数组，每件家具只有
 * {@code x/y}（mm 中心点）和尺寸，<b>没有 room_id</b> —— 设计器里家具本来就不挂在房间上，
 * 房间只是画布上的一个标签点。按 room_id 分组的结果必然是「每间房 0 件、总数 37 件」
 * 这种自相矛盾的清单（实测就是这么错的）。
 *
 * <p>所以这里改成：把家具中心点投到房间多边形里，落在谁家算谁的。同一份结果同时喂给
 * PPTX 的空间清单和 HTML 演示册的分享响应，两个出口不会再各算一套。
 *
 * <h3>坐标系怎么对齐</h3>
 * 家具是 <b>mm</b>（设计器坐标），房间多边形是 <b>原图像素</b>（{@code plan_room.polygon}）。
 * 导入时 {@code PlanDesignerServiceImpl#importDesignerJson} 用的换算是
 * <pre>px = (mm - minX / minY) / 1000 * scaleRatio</pre>
 * 其中 {@code minX/minY} 是「全部墙端点包围盒的左上角」——导入时把整层楼平移到画布左上角，
 * 不是简单除以比例尺。这里的原点必须与它<b>一模一样</b>，否则整张图的家具会整体偏移。
 * 原点不落库，只能从 {@code designer_json} 的 walls/nodes 重新算：
 * 复用 {@link PlanDesignerServiceImpl#parseNodes} / {@link PlanDesignerServiceImpl#parseWalls}
 * 的同一套解析口径（同包静态方法），避免出现「这里 120mm、那里 240mm」的第二套解释。
 *
 * <h3>边界与归属不到</h3>
 * <ul>
 *   <li>严格在多边形内（{@code contains}）→ 计入该房间；</li>
 *   <li>只在边界上（{@code covers} 但 {@code !contains}）→ 也计入该房间，
 *       贴墙摆放的柜子/床中心点很容易正好压在净轮廓线上；</li>
 *   <li>所有房间都不沾边 → 计入「未归属」，<b>不硬塞给最近的房间</b>。
 *       净轮廓按半墙厚内缩过，少数贴着外墙的家具本来就会落在墙带里，
 *       如实报「未归属」比编一个房间更可信。</li>
 * </ul>
 *
 * <p>37 件 × 8 间 = 296 次 {@code contains}，JTS 亚毫秒级，不做缓存；
 * 但 JSON 只解析一次（家具数组 + walls 都从同一次 parse 里取）。
 */
public final class FurnitureRoomAssigner {

    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory();

    /** 比例尺缺省值，与 {@code PlanDesignerServiceImpl.DEFAULT_SCALE_RATIO} 一致 */
    private static final double DEFAULT_SCALE_RATIO = 119.0;

    private FurnitureRoomAssigner() {
    }

    /** 一次归属的统计结果（房间级明细直接读 {@link PlanDesignerRespVO.RoomVO#getFurnitureCount()}） */
    public static final class Summary {
        private int total;
        private int assigned;
        private int unassigned;

        /** 家具总数（furniture_json 的数组长度，含坐标非法的） */
        public int getTotal() {
            return total;
        }

        /** 已归属到房间的件数 */
        public int getAssigned() {
            return assigned;
        }

        /** 落在所有房间之外（或坐标非法）的件数 */
        public int getUnassigned() {
            return unassigned;
        }
    }

    /**
     * 给该户型图的每间房回填 {@code furnitureCount}，同时回填户型图级的总数/未归属数
     *
     * <p>幂等：先把所有房间的件数清零再算，重复调用不会累加。
     * 永不抛异常 —— 数据脏（JSON 坏、多边形退化）时退化成「未归属」，不能把册子/分享页打挂。
     *
     * @param floorplan 已装配好的户型图（含 furnitureJson / designerJson / rooms）
     * @return 总数、已归属、未归属；floorplan 为 null 时返回全零
     */
    public static Summary assign(PlanDesignerRespVO.FloorplanVO floorplan) {
        Summary summary = new Summary();
        if (floorplan == null) {
            return summary;
        }
        List<PlanDesignerRespVO.RoomVO> rooms = floorplan.getRooms();
        if (rooms == null) {
            rooms = new ArrayList<>();
        }
        for (PlanDesignerRespVO.RoomVO room : rooms) {
            if (room != null) {
                room.setFurnitureCount(0);
            }
        }
        floorplan.setFurnitureTotal(0);
        floorplan.setFurnitureUnassigned(0);

        try {
            // ---------- 1. 一次性解析：designer_json 里既有家具兜底数组，也有对齐要用的墙 ----------
            JsonNode designer = parseObject(floorplan.getDesignerJson());
            JsonNode furniture = furnitureArray(floorplan.getFurnitureJson(), designer);
            int total = furniture == null ? 0 : furniture.size();
            summary.total = total;
            floorplan.setFurnitureTotal(total);
            if (total == 0 || rooms.isEmpty()) {
                summary.unassigned = total;
                floorplan.setFurnitureUnassigned(total);
                return summary;
            }

            // ---------- 2. 原点 + 比例尺：与导入时完全一致 ----------
            double[] origin = originMm(designer);
            if (origin == null) {
                // 没有墙就算不出平移原点。宁可全报未归属，也不要按 0 原点乱指一间房。
                summary.unassigned = total;
                floorplan.setFurnitureUnassigned(total);
                return summary;
            }
            double scale = scaleOf(floorplan.getScaleRatio());

            // ---------- 3. 房间几何：多边形优先，老数据回退矩形，两者都空就跳过 ----------
            List<Geometry> shapes = new ArrayList<>(rooms.size());
            for (PlanDesignerRespVO.RoomVO room : rooms) {
                shapes.add(room == null ? null : toGeometry(room));
            }

            // ---------- 4. 逐件家具落房 ----------
            int unassigned = 0;
            for (JsonNode item : furniture) {
                Double x = numberOf(item, "x");
                Double y = numberOf(item, "y");
                if (x == null || y == null) {
                    unassigned++;
                    continue;
                }
                Point point = GEOMETRY_FACTORY.createPoint(
                        new Coordinate((x - origin[0]) / 1000.0 * scale, (y - origin[1]) / 1000.0 * scale));
                int index = locate(shapes, point);
                if (index < 0) {
                    unassigned++;
                    continue;
                }
                PlanDesignerRespVO.RoomVO room = rooms.get(index);
                room.setFurnitureCount((room.getFurnitureCount() == null ? 0 : room.getFurnitureCount()) + 1);
                summary.assigned++;
            }
            summary.unassigned = unassigned;
            floorplan.setFurnitureUnassigned(unassigned);
            return summary;
        } catch (RuntimeException e) {
            // 几何库/JSON 的脏数据不能让整本册子失败：保守地把没算完的件数都算作未归属
            summary.assigned = 0;
            for (PlanDesignerRespVO.RoomVO room : rooms) {
                if (room != null && room.getFurnitureCount() != null) {
                    summary.assigned += room.getFurnitureCount();
                }
            }
            summary.unassigned = Math.max(0, summary.total - summary.assigned);
            floorplan.setFurnitureTotal(summary.total);
            floorplan.setFurnitureUnassigned(summary.unassigned);
            return summary;
        }
    }

    // ==================== 几何 ====================

    /** 房间 VO → JTS 几何；多边形优先，没有多边形回退矩形，都没有返回 null（跳过该房间） */
    private static Geometry toGeometry(PlanDesignerRespVO.RoomVO room) {
        Geometry geometry = polygonOf(room);
        if (geometry == null) {
            geometry = rectOf(room);
        }
        if (geometry == null) {
            return null;
        }
        // 退化/自交的轮廓让 contains 结果不可信，用 buffer(0) 规范化；修不好就跳过
        if (!geometry.isValid()) {
            Geometry fixed = geometry.buffer(0);
            if (fixed == null || fixed.isEmpty()) {
                return null;
            }
            geometry = fixed;
        }
        return geometry;
    }

    private static Geometry polygonOf(PlanDesignerRespVO.RoomVO room) {
        List<PlanDesignerRespVO.PointVO> polygon = room.getPolygon();
        if (polygon == null || polygon.size() < 3) {
            return null;
        }
        List<Coordinate> coordinates = new ArrayList<>(polygon.size() + 1);
        for (PlanDesignerRespVO.PointVO point : polygon) {
            if (point == null || point.getX() == null || point.getY() == null) {
                return null;
            }
            coordinates.add(new Coordinate(point.getX().doubleValue(), point.getY().doubleValue()));
        }
        Coordinate first = coordinates.get(0);
        Coordinate last = coordinates.get(coordinates.size() - 1);
        if (!first.equals2D(last)) {
            coordinates.add(new Coordinate(first));
        }
        try {
            return GEOMETRY_FACTORY.createPolygon(coordinates.toArray(new Coordinate[0]));
        } catch (RuntimeException e) {
            // 顶点重复/共线导致退化：交给矩形回退
            return null;
        }
    }

    private static Geometry rectOf(PlanDesignerRespVO.RoomVO room) {
        BigDecimal x = room.getRectX();
        BigDecimal y = room.getRectY();
        BigDecimal w = room.getRectW();
        BigDecimal h = room.getRectH();
        if (x == null || y == null || w == null || h == null
                || w.signum() <= 0 || h.signum() <= 0) {
            return null;
        }
        double x1 = x.doubleValue();
        double y1 = y.doubleValue();
        double x2 = x1 + w.doubleValue();
        double y2 = y1 + h.doubleValue();
        try {
            return GEOMETRY_FACTORY.createPolygon(new Coordinate[]{
                    new Coordinate(x1, y1), new Coordinate(x2, y1),
                    new Coordinate(x2, y2), new Coordinate(x1, y2), new Coordinate(x1, y1)});
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 点落在哪个房间
     *
     * <p>两轮：先 contains（严格内部），都不中再用 covers（含边界）。
     * 多边形之间有重叠时取面积最小的那个（与 {@link RoomFaceDeriver} 匹配标签点的口径一致），
     * 保证同一份数据每次结果相同。
     */
    private static int locate(List<Geometry> shapes, Point point) {
        int best = smallestArea(shapes, point, true);
        return best >= 0 ? best : smallestArea(shapes, point, false);
    }

    private static int smallestArea(List<Geometry> shapes, Point point, boolean strict) {
        int best = -1;
        double bestArea = Double.MAX_VALUE;
        for (int i = 0; i < shapes.size(); i++) {
            Geometry shape = shapes.get(i);
            if (shape == null) {
                continue;
            }
            boolean hit = strict ? shape.contains(point) : shape.covers(point);
            if (!hit) {
                continue;
            }
            double area = shape.getArea();
            if (best < 0 || area < bestArea) {
                best = i;
                bestArea = area;
            }
        }
        return best;
    }

    // ==================== 坐标系 ====================

    /**
     * mm → px 的平移原点：全部墙端点包围盒的左上角
     *
     * <p>与 {@code PlanDesignerServiceImpl#importDesignerJson} 的 extent 计算逐字对齐：
     * 有墙就只用墙端点；没有墙时才退到房间标签点 + 点位的包围盒。
     */
    private static double[] originMm(JsonNode designer) {
        if (designer == null) {
            return null;
        }
        Map<String, double[]> nodes = PlanDesignerServiceImpl.parseNodes(designer);
        List<double[]> walls = PlanDesignerServiceImpl.parseWalls(designer, nodes);
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        boolean any = false;
        for (double[] wall : walls) {
            if (wall == null || wall.length < 4) {
                continue;
            }
            minX = Math.min(minX, Math.min(wall[0], wall[2]));
            minY = Math.min(minY, Math.min(wall[1], wall[3]));
            any = true;
        }
        if (!any) {
            // 导入时空墙图的兜底：rooms + elec 的坐标也参与包围盒
            for (String field : new String[]{"rooms", "elec"}) {
                JsonNode array = designer.get(field);
                if (array == null || !array.isArray()) {
                    continue;
                }
                for (JsonNode node : array) {
                    Double x = numberOf(node, "x");
                    Double y = numberOf(node, "y");
                    if (x == null || y == null) {
                        continue;
                    }
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    any = true;
                }
            }
        }
        return any ? new double[]{minX, minY} : null;
    }

    private static double scaleOf(BigDecimal scaleRatio) {
        if (scaleRatio == null || scaleRatio.signum() <= 0) {
            return DEFAULT_SCALE_RATIO;
        }
        return scaleRatio.doubleValue();
    }

    // ==================== JSON ====================

    /**
     * 家具数组：优先 furniture_json（导入时原样存档的那份），没有再退 designer_json.furniture
     *
     * <p>两条通道任意一条坏掉都不影响另一条，与 PPTX 原来的兜底顺序一致。
     */
    private static JsonNode furnitureArray(String furnitureJson, JsonNode designer) {
        JsonNode parsed = parse(furnitureJson);
        if (parsed != null && parsed.isArray()) {
            return parsed;
        }
        if (designer != null) {
            JsonNode furniture = designer.get("furniture");
            if (furniture != null && furniture.isArray()) {
                return furniture;
            }
        }
        return null;
    }

    private static JsonNode parseObject(String json) {
        JsonNode node = parse(json);
        return node != null && node.isObject() ? node : null;
    }

    private static JsonNode parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JsonUtils.parseTree(json);
        } catch (Exception e) {
            // 格式不标准按「没有数据」处理（调用方按未归属兜底），不打断册子生成
            return null;
        }
    }

    private static Double numberOf(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isNumber()) {
            return null;
        }
        return value.asDouble();
    }
}
