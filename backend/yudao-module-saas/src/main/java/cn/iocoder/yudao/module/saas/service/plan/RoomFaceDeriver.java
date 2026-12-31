/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.operation.buffer.BufferOp;
import org.locationtech.jts.operation.buffer.BufferParameters;
import org.locationtech.jts.operation.polygonize.Polygonizer;
import org.locationtech.jts.operation.union.UnaryUnionOp;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 按墙图求房间围合面（平面图 → 房间多边形）
 *
 * <p>输入是设计器的「墙中线 + 房间标签点」，输出每个标签点所在的封闭面（净轮廓）。
 * 纯静态工具，不依赖 Spring，方便单测直接喂数据。
 *
 * <h3>为什么必须先把墙线段节点化（UnaryUnionOp）</h3>
 * 设计器里一面墙就是一条两端点的线段，T 形接头（隔墙顶到外墙）和十字接头
 * （隔墙与隔墙交叉）在数据里只是「端点坐标恰好重合」或「端点落在另一条线中段」，
 * 线段对象彼此并不知道对方存在。{@link Polygonizer} 要求输入是**已节点化**的平面图
 * （任何两条线要么不相交、要么只在顶点处相交），否则走环时会直接跳过那些
 * 「中间被打断」的边，出来的面缺角甚至整间房消失。
 * {@link UnaryUnionOp#union} 会做线段求交 + 打断 + 合并共线，正好是节点化那一步。
 * （实测三室两卫：33 条墙 → 节点化后仍是 33 段/66 个端点，说明这份图本身没有
 * 真正穿越的墙，但换成有十字隔墙的图就必须靠它。）
 *
 * <h3>为什么 Polygonizer 用 false 而不是 true</h3>
 * {@code new Polygonizer(true)} 会开启 extractOnlyPolygonal，只保留「最外层」的
 * 极大面，被其它面围住的小房间会被丢掉。三室两卫实测：
 * true → 4 个面 / 60.07 ㎡（次卧、卫生间、主卧、阳台全丢）；
 * false → 8 个面 / 102.30 ㎡（8 个标签点全部命中）。所以这里必须用 false，
 * "外轮廓" 靠下面的面积/角点两条规则自己判。
 *
 * <h3>为什么还要丢外环</h3>
 * 墙上如果画了闭合的外围圈（双线墙体、阳台栏板围一圈、或者设计器把外墙
 * 单独画成一整圈），Polygonizer 会把这个"圈内的整片区域"也当成一个面。
 * 它的面积接近墙包围盒、且包围盒角点落在它内部，会把所有房间吞掉。
 * 两条规则（面积 > 包围盒 85% / 含包围盒角点）同时用，是因为极端形状下
 * 只靠面积会漏判（例如 L 形户型的外圈面只有 70% 包围盒面积）。
 *
 * <h3>buffer(-t/2) 的物理含义</h3>
 * 墙坐标是**中线**，围合面的边界也在墙中线上。房间的**净**使用面积要从
 * 每个房间的每一面墙各退半个墙厚（相邻房间各退一半，正好把整面墙分掉）。
 * 所以内缩距离取「该面周边墙厚的中位数 / 2」：一个房间四边可能贴着 120/200/240
 * 三种墙，取中位数比取最大值温和（不会被一面 240 承重墙把整间房缩掉 12cm 的一圈），
 * 也比取最小值保守。
 */
public final class RoomFaceDeriver {

    /** 墙厚缺省值（mm）：设计器没写 t，或该面周边找不到墙时使用 */
    public static final double DEFAULT_WALL_THICKNESS_MM = 120.0;

    /** 墙线到面边界的距离在这个范围内，认为这面墙就是这个房间的边界（mm） */
    private static final double WALL_TOUCH_TOLERANCE_MM = 1.0;

    /** 面面积超过墙包围盒面积的这个比例，判定为「外轮廓面」丢弃 */
    private static final double OUTER_FACE_AREA_RATIO = 0.85;

    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory();

    private RoomFaceDeriver() {
    }

    // ==================== 输入 / 输出模型 ====================

    /** 房间标签点（设计器 rooms[] 里的 name + x + y，单位 mm） */
    public static final class Label {
        private final String name;
        private final double x;
        private final double y;

        public Label(String name, double x, double y) {
            this.name = name;
            this.x = x;
            this.y = y;
        }

        public String getName() {
            return name;
        }

        public double getX() {
            return x;
        }

        public double getY() {
            return y;
        }
    }

    /** 一个房间的推导结果；matched=false 时除 name/reason 外都不可用 */
    public static final class Room {
        private final String name;
        private final boolean matched;
        private final double[] xs;
        private final double[] ys;
        private final double areaSqm;
        private final double minX;
        private final double minY;
        private final double maxX;
        private final double maxY;
        private final double wallThicknessMm;
        private final String reason;

        private Room(String name, boolean matched, double[] xs, double[] ys, double areaSqm,
                     double minX, double minY, double maxX, double maxY,
                     double wallThicknessMm, String reason) {
            this.name = name;
            this.matched = matched;
            this.xs = xs;
            this.ys = ys;
            this.areaSqm = areaSqm;
            this.minX = minX;
            this.minY = minY;
            this.maxX = maxX;
            this.maxY = maxY;
            this.wallThicknessMm = wallThicknessMm;
            this.reason = reason;
        }

        static Room unmatched(String name, String reason) {
            return new Room(name, false, new double[0], new double[0], 0, 0, 0, 0, 0, 0, reason);
        }

        public String getName() {
            return name;
        }

        public boolean isMatched() {
            return matched;
        }

        /** 净轮廓外环顶点 x 坐标（mm，y 向下，与设计器同一坐标系） */
        public double[] getXs() {
            return xs;
        }

        public double[] getYs() {
            return ys;
        }

        /** 净面积（㎡） */
        public double getAreaSqm() {
            return areaSqm;
        }

        public double getMinX() {
            return minX;
        }

        public double getMinY() {
            return minY;
        }

        public double getMaxX() {
            return maxX;
        }

        public double getMaxY() {
            return maxY;
        }

        /** 该房间周边墙厚的中位数（mm），buffer 内缩量 = 它的一半 */
        public double getWallThicknessMm() {
            return wallThicknessMm;
        }

        /** 未匹配原因，直接写进日志 */
        public String getReason() {
            return reason;
        }
    }

    /** 一次推导的全部结果 */
    public static final class Result {
        private final int wallCount;
        private final int faceCount;
        private final double bboxAreaSqm;
        private final List<Room> rooms;
        private final String failure;

        private Result(int wallCount, int faceCount, double bboxAreaSqm, List<Room> rooms, String failure) {
            this.wallCount = wallCount;
            this.faceCount = faceCount;
            this.bboxAreaSqm = bboxAreaSqm;
            this.rooms = rooms;
            this.failure = failure;
        }

        /** 参与计算的墙段数 */
        public int getWallCount() {
            return wallCount;
        }

        /** 丢掉外环之后剩下的围合面数量 */
        public int getFaceCount() {
            return faceCount;
        }

        /** 墙线包围盒面积（㎡），用于判定外环和核对量级 */
        public double getBboxAreaSqm() {
            return bboxAreaSqm;
        }

        /** 与入参 labels 顺序一一对应 */
        public List<Room> getRooms() {
            return rooms;
        }

        /** 整体失败原因；null 表示算法跑完了（个别房间仍可能未匹配） */
        public String getFailure() {
            return failure;
        }
    }

    // ==================== 主流程 ====================

    /**
     * 按墙图推导房间净轮廓
     *
     * @param walls  每面墙 {x1, y1, x2, y2, t}（mm，墙中线；t 可省略，省略取 120）
     * @param labels 房间标签点，输出顺序与它一致
     * @return 永不返回 null；整体失败时所有 Room.matched=false 且 failure 非空
     */
    public static Result derive(List<double[]> walls, List<Label> labels) {
        List<Label> safeLabels = labels == null ? Collections.emptyList() : labels;
        try {
            return doDerive(walls == null ? Collections.emptyList() : walls, safeLabels);
        } catch (RuntimeException e) {
            // 几何库抛异常（退化图形、极端坐标）不该让整个方案导入回滚，
            // 调用方按 matched=false 逐间退回旧算法即可。
            return new Result(0, 0, 0, unmatchedAll(safeLabels, "推导异常: " + e.getMessage()),
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static Result doDerive(List<double[]> walls, List<Label> labels) {
        // ---------- 1. 墙线段 → 几何，并顺手做节点化准备 ----------
        List<Geometry> geometries = new ArrayList<>(walls.size());
        List<Geometry> wallLines = new ArrayList<>(walls.size());
        List<Double> wallThickness = new ArrayList<>(walls.size());
        for (double[] wall : walls) {
            if (wall == null || wall.length < 4) {
                continue;
            }
            if (Math.hypot(wall[2] - wall[0], wall[3] - wall[1]) < 1.0) {
                continue;
            }
            LineString line = GEOMETRY_FACTORY.createLineString(new Coordinate[]{
                    new Coordinate(wall[0], wall[1]), new Coordinate(wall[2], wall[3])});
            geometries.add(line);
            wallLines.add(line);
            wallThickness.add(wall.length >= 5 && wall[4] > 0 ? wall[4] : DEFAULT_WALL_THICKNESS_MM);
        }
        if (geometries.size() < 3) {
            // 少于 3 面墙不可能围出任何面，直接让调用方走兜底
            return new Result(geometries.size(), 0, 0, unmatchedAll(labels, "墙段太少"),
                    "有效墙段 " + geometries.size() + " 条");
        }

        // ---------- 2. 节点化：T 形/十字交叉处自动打断 ----------
        Geometry noded = UnaryUnionOp.union(geometries);
        Envelope env = noded.getEnvelopeInternal();
        double bboxArea = env.getWidth() * env.getHeight();
        double bboxAreaSqm = bboxArea / 1_000_000.0;

        // ---------- 3. 出面 ----------
        Polygonizer polygonizer = new Polygonizer(false);
        polygonizer.add(noded);
        Collection<Polygon> rawFaces = polygonizer.getPolygons();
        if (rawFaces.isEmpty()) {
            return new Result(geometries.size(), 0, bboxAreaSqm, unmatchedAll(labels, "墙图没有围出任何面"),
                    "polygonizer 未出任何面");
        }

        // ---------- 4. 丢外环 ----------
        // 角点判定必须用"略微缩进包围盒的探针点"：包围盒的四个角正好落在墙中线上，
        // 用角点本身 contains() 永远是 false（点在边界上不算包含），探针才判得准。
        double probeEps = Math.max(1.0, Math.max(env.getWidth(), env.getHeight()) * 1e-4);
        Point cornerProbe = GEOMETRY_FACTORY.createPoint(
                new Coordinate(env.getMinX() + probeEps, env.getMinY() + probeEps));
        List<Polygon> faces = new ArrayList<>();
        for (Polygon face : rawFaces) {
            if (bboxArea > 0 && face.getArea() > bboxArea * OUTER_FACE_AREA_RATIO) {
                continue;
            }
            if (face.contains(cornerProbe)) {
                continue;
            }
            faces.add(face);
        }
        if (faces.isEmpty()) {
            return new Result(geometries.size(), 0, bboxAreaSqm, unmatchedAll(labels, "丢外环后没有可用面"),
                    "丢外环后剩余 0 个面");
        }

        // ---------- 5. 标签点匹配 + 内缩 ----------
        List<Room> rooms = new ArrayList<>(labels.size());
        for (Label label : labels) {
            Polygon hit = matchFace(faces, label);
            if (hit == null) {
                rooms.add(Room.unmatched(label.getName(), "标签点不在任何围合面内"));
                continue;
            }
            double thickness = medianThickness(hit, wallLines, wallThickness);
            Geometry net = shrink(hit, thickness / 2.0);
            rooms.add(toRoom(label.getName(), net, thickness));
        }
        return new Result(geometries.size(), faces.size(), bboxAreaSqm, rooms, null);
    }

    /**
     * 标签点落在哪个面
     *
     * <p>先用 contains（严格在内部）取面积最小的面 —— 面之间共享墙中线，
     * 点恰好在公共边上时两个面都"沾边"，取小的那个更符合直觉。
     * 都不 contains 再退一步用 covers（允许落在边界上），避免标签点贴着墙中线时整间房丢掉。
     */
    private static Polygon matchFace(List<Polygon> faces, Label label) {
        Point point = GEOMETRY_FACTORY.createPoint(new Coordinate(label.getX(), label.getY()));
        Polygon best = smallestContaining(faces, point, true);
        return best != null ? best : smallestContaining(faces, point, false);
    }

    private static Polygon smallestContaining(List<Polygon> faces, Point point, boolean strict) {
        Polygon best = null;
        for (Polygon face : faces) {
            boolean hit = strict ? face.contains(point) : face.covers(point);
            if (!hit) {
                continue;
            }
            if (best == null || face.getArea() < best.getArea()) {
                best = face;
            }
        }
        return best;
    }

    /** 面边界上的墙厚中位数；一面墙都识别不到时用 120mm */
    private static double medianThickness(Polygon face, List<Geometry> wallLines, List<Double> wallThickness) {
        Geometry boundary = face.getBoundary();
        List<Double> hits = new ArrayList<>();
        for (int i = 0; i < wallLines.size(); i++) {
            Geometry line = wallLines.get(i);
            if (line.distance(boundary) < WALL_TOUCH_TOLERANCE_MM) {
                hits.add(wallThickness.get(i));
            }
        }
        if (hits.isEmpty()) {
            return DEFAULT_WALL_THICKNESS_MM;
        }
        Collections.sort(hits);
        int n = hits.size();
        return n % 2 == 1 ? hits.get(n / 2) : (hits.get(n / 2 - 1) + hits.get(n / 2)) / 2.0;
    }

    /**
     * 面 → 净轮廓：每边退半个墙厚
     *
     * <p>用 MITRE 斜接而不是默认的圆角：圆角会让每个内角多出 8 个顶点，
     * 一间房几十个顶点既浪费存储，前端画出来也是"圆角房间"。
     * 面太小（退完为空）时退回原面，宁可面积偏大也不要丢掉整间房。
     */
    private static Geometry shrink(Polygon face, double distance) {
        if (distance <= 0) {
            return face;
        }
        BufferParameters parameters = new BufferParameters();
        parameters.setJoinStyle(BufferParameters.JOIN_MITRE);
        parameters.setMitreLimit(5);
        Geometry net = BufferOp.bufferOp(face, -distance, parameters);
        if (net.isEmpty() || net.getArea() <= 0 || !(net instanceof Polygon)) {
            return face;
        }
        return net;
    }

    private static Room toRoom(String name, Geometry net, double thickness) {
        Polygon polygon = net instanceof Polygon ? (Polygon) net : null;
        if (polygon == null) {
            return Room.unmatched(name, "内缩结果不是简单多边形");
        }
        Coordinate[] ring = polygon.getExteriorRing().getCoordinates();
        // JTS 的环首尾点相同，去掉尾部重复点，前端按"不闭合顶点数组"渲染
        int size = ring.length;
        if (size > 1 && ring[0].equals2D(ring[size - 1])) {
            size--;
        }
        if (size < 3) {
            return Room.unmatched(name, "净轮廓顶点不足 3 个");
        }
        double[] xs = new double[size];
        double[] ys = new double[size];
        for (int i = 0; i < size; i++) {
            xs[i] = ring[i].x;
            ys[i] = ring[i].y;
        }
        Envelope envelope = polygon.getEnvelopeInternal();
        return new Room(name, true, xs, ys, polygon.getArea() / 1_000_000.0,
                envelope.getMinX(), envelope.getMinY(), envelope.getMaxX(), envelope.getMaxY(),
                thickness, null);
    }

    private static List<Room> unmatchedAll(List<Label> labels, String reason) {
        List<Room> rooms = new ArrayList<>(labels.size());
        for (Label label : labels) {
            rooms.add(Room.unmatched(label.getName(), reason));
        }
        return rooms;
    }
}
