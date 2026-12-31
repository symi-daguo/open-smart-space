/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSharePublicRespVO;
import org.apache.poi.sl.usermodel.Shape;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTableCell;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 深色主题自检：把 7 页样张写到 target/pptx-selfcheck/，供转 PDF 后逐页目视
 *
 * <p>为什么要落盘而不是只断言：这次改的是**配色和版式**，颜色对不对、有没有出现
 * "深底白字看不见"、有没有退化成白页，只有渲染出来看才知道。断言只能锁住
 * "页面底色是哪个值""7 页都有文字"这类可以机器判定的部分，剩下的靠人眼。
 *
 * <p>同时锁住两个 P0 回归点：
 * <ol>
 *   <li>7 页都必须有文字（改配色时很容易把某个文本框颜色设成和底色一样而"看起来是白页"）；</li>
 *   <li>P4 / P6 的页面底色必须是浅色 —— POI 的 slide.getBackground() 在 slide 没有 bg 时
 *       会返回母版背景，误改母版会把浅色页一起染黑，这条断言就是防这个。</li>
 * </ol>
 */
class PlanSharePptxThemeSelfCheckTest {

    private static final Path OUT_DIR = Path.of("target", "pptx-selfcheck");

    private static final Color DARK = new Color(0x15, 0x14, 0x1A);
    private static final Color SURFACE = new Color(0xFB, 0xFB, 0xFE);

    @Test
    @DisplayName("深色主题 7 页样张：落盘 + 页面底色 + 无空页")
    void writeThemeSample() throws Exception {
        PlanSharePptxService service = new PlanSharePptxService();
        byte[] withImage = service.generate(vo(dataUri()));
        byte[] noImage = service.generate(vo(null));

        Files.createDirectories(OUT_DIR);
        Files.write(OUT_DIR.resolve("deck-theme.pptx"), withImage);
        Files.write(OUT_DIR.resolve("deck-theme-noimg.pptx"), noImage);

        assertEquals(7, slideCount(withImage), "页数必须仍是 7 页");
        assertEquals(7, slideCount(noImage), "无图版本也必须是 7 页");

        // 深色页：封面 / 户型 / 3D / 设备 / 封底
        for (int i : new int[]{0, 1, 2, 4, 6}) {
            assertEquals(DARK, background(withImage, i), "第 " + (i + 1) + " 页应为深底 #15141A");
        }
        // 浅色页：空间清单 / 场景演示
        for (int i : new int[]{3, 5}) {
            assertEquals(SURFACE, background(withImage, i), "第 " + (i + 1) + " 页应为浅底 #FBFBFE");
        }

        /*
         * 设备表按空间轮流取：这次唯一改了算法的部分。
         * 没有这条断言时，把 interleaved 退化成 sorted.subList(0,13)（也就是本次要修的
         * "整页全是客厅"）测试依然全绿 —— 第 5 页照样有字、有页码。
         */
        List<String> roomsOfDevices = deviceTableRooms(withImage);
        assertEquals(13, roomsOfDevices.size(), "设备表应为 13 行数据（不含表头），实际：" + roomsOfDevices);
        // 样例是 4 个真实房间 + 未分配空间；至少 4 个不同空间，才能证明不是「整页全是客厅」
        assertTrue(new HashSet<>(roomsOfDevices).size() >= 4,
                "设备表 13 行应覆盖至少 4 个空间，实际只覆盖 " + new HashSet<>(roomsOfDevices) + "，疑似退回按排序取前 13");
        assertTrue(deviceTableFooter(withImage).startsWith("……"),
                "设备多于 13 台时表格末尾应有一行「…… 其余 N 项」，不能静默丢数据，实际末行："
                        + deviceTableFooter(withImage));

        // 每一页都必须有可见文字：只有形状没有字 = 客户看到一张空页
        for (int i = 0; i < 7; i++) {
            String text = slideText(withImage, i);
            assertFalse(text.isBlank(), "第 " + (i + 1) + " 页没有文字，疑似空白页");
            assertTrue(text.contains("/ 07"), "第 " + (i + 1) + " 页缺少页码");
        }

        System.out.printf("[pptx-theme] 样张已写入 %s（含图 %d 字节 / 无图 %d 字节）%n",
                OUT_DIR.toAbsolutePath(), withImage.length, noImage.length);
    }

    // ==================== 样张数据 ====================

    /** 两种版本只差第 3 页/封面的渲染图，其余内容完全一致，方便对比 */
    private static PlanSharePublicRespVO vo(String renderImageLight) {
        PlanDesignerRespVO plan = new PlanDesignerRespVO();
        plan.setPlanId(9100L);
        plan.setPlanName("大锅小区 · 叠墅全屋智能方案");
        plan.setCustomerName("王女士");

        List<PlanDesignerRespVO.FloorplanVO> floors = new ArrayList<>();
        floors.add(floor("一层", renderImageLight, new Object[][]{
                {"客厅", "32.60", 9, 41L},
                {"餐厅", "14.20", 4, 42L},
                {"厨房", "9.80", 6, 43L},
                {"玄关", "5.40", 2, 44L},
        }));
        floors.add(floor("二层", null, new Object[][]{
                {"主卧", "22.40", 7, null},
                {"次卧", "15.60", 5, null},
                {"儿童房", "12.80", 6, null},
                {"书房", "10.20", 4, null},
        }));
        plan.setFloorplans(floors);

        PlanSharePublicRespVO vo = new PlanSharePublicRespVO();
        vo.setToken("selfcheck-token");
        vo.setPlan(plan);

        // 场景：4 个，动作数不同，域也不同（验证"域汇总"的排序与截断）
        vo.setScenes(List.of(
                scene("回家模式", new String[]{"light", "light", "cover", "climate", "switch"}),
                scene("观影模式", new String[]{"light", "light", "media_player", "cover"}),
                scene("睡眠模式", new String[]{"light", "climate", "cover"}),
                scene("离家模式", new String[]{"light", "switch", "climate", "cover", "camera", "lock"})
        ));
        Map<String, Long> bound = new LinkedHashMap<>();
        bound.put("light.living_room_main", 41L);
        bound.put("light.dining_room", 42L);
        bound.put("cover.living_room", 41L);
        vo.setEntityItemMap(bound);
        return vo;
    }

    /** 一层的房间 + 设备点位；roomId 为 null 的设备会落到"未分配空间" */
    private static PlanDesignerRespVO.FloorplanVO floor(String name, String renderImageLight,
                                                        Object[][] rooms) {
        PlanDesignerRespVO.FloorplanVO fp = new PlanDesignerRespVO.FloorplanVO();
        fp.setName(name);
        fp.setRenderImageLight(renderImageLight);
        fp.setScaleRatio(new BigDecimal("50"));
        List<PlanDesignerRespVO.RoomVO> roomVOs = new ArrayList<>();
        List<PlanDesignerRespVO.ItemVO> items = new ArrayList<>();
        int furnitureTotal = 0;
        for (Object[] row : rooms) {
            PlanDesignerRespVO.RoomVO room = new PlanDesignerRespVO.RoomVO();
            room.setName((String) row[0]);
            room.setAreaSqm(new BigDecimal((String) row[1]));
            room.setFurnitureCount((Integer) row[2]);
            room.setId((Long) row[3]);
            furnitureTotal += (Integer) row[2];
            roomVOs.add(room);
        }
        fp.setRooms(roomVOs);
        fp.setFurnitureTotal(furnitureTotal);

        // 每个房间给 2 台设备，另加 2 台未分配 —— 覆盖"未分配空间"的状态色
        String[] names = {"智能筒灯", "电动窗帘", "温控面板", "人体传感器"};
        String[] domains = {"light", "cover", "climate", "binary_sensor"};
        for (int i = 0; i < rooms.length; i++) {
            Long roomId = (Long) rooms[i][3];
            for (int k = 0; k < 2; k++) {
                PlanDesignerRespVO.ItemVO item = new PlanDesignerRespVO.ItemVO();
                item.setProductName(names[(i + k) % names.length] + " " + (i + 1) + "-" + (k + 1));
                item.setProductModel("SM-" + (i + 1) + (k + 1));
                item.setDeviceDomain(domains[(i + k) % domains.length]);
                item.setRoomId(roomId);
                item.setQuantity(k == 0 ? 1 : 2);
                items.add(item);
            }
        }
        for (int k = 0; k < 2; k++) {
            PlanDesignerRespVO.ItemVO item = new PlanDesignerRespVO.ItemVO();
            item.setProductName("待定设备 " + (k + 1));
            item.setDeviceDomain(domains[k]);
            item.setRoomId(null);
            item.setQuantity(1);
            items.add(item);
        }
        fp.setItems(items);
        return fp;
    }

    private static PlanSharePublicRespVO.SceneVO scene(String name, String[] domains) {
        PlanSharePublicRespVO.SceneVO scene = new PlanSharePublicRespVO.SceneVO();
        scene.setName(name);
        List<PlanSharePublicRespVO.ActionVO> actions = new ArrayList<>();
        for (String domain : domains) {
            PlanSharePublicRespVO.ActionVO action = new PlanSharePublicRespVO.ActionVO();
            action.setDomain(domain);
            actions.add(action);
        }
        scene.setActions(actions);
        return scene;
    }

    /**
     * 假装是 3D 渲染图：纵向渐变 + 右下角一块暖光
     *
     * <p>不用噪点图 —— 自检是为了看"图嵌进去好不好看"，噪点会让边框和出血效果难判。
     * 渐变 + 一个亮块看得出缩放、裁切和边框是否正常。
     */
    private static String dataUri() {
        int w = 1600;
        int h = 1000;
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double t = y / (double) h;
                int r = (int) (0x1E + 0x42 * t);
                int g = (int) (0x28 + 0x4C * t);
                int b = (int) (0x36 + 0x5A * t);
                double dx = (x - w * 0.72) / (w * 0.30);
                double dy = (y - h * 0.68) / (h * 0.30);
                double glow = Math.max(0, 1 - Math.sqrt(dx * dx + dy * dy));
                r = (int) Math.min(255, r + 190 * glow);
                g = (int) Math.min(255, g + 150 * glow);
                b = (int) Math.min(255, b + 90 * glow);
                image.setRGB(x, y, (r << 16) | (g << 8) | b);
            }
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("自检用渐变图生成失败", e);
        }
    }

    // ==================== 断言工具 ====================

    private static XMLSlideShow open(byte[] bytes) throws Exception {
        return new XMLSlideShow(new ByteArrayInputStream(bytes));
    }

    private static int slideCount(byte[] bytes) throws Exception {
        try (XMLSlideShow show = open(bytes)) {
            return show.getSlides().size();
        }
    }

    /** 读页面底色；返回 null 说明这页根本没写 p:bg（会退回母版白底） */
    private static Color background(byte[] bytes, int index) throws Exception {
        try (XMLSlideShow show = open(bytes)) {
            XSLFSlide slide = show.getSlides().get(index);
            assertNotNull(slide.getXmlObject().getCSld().getBg(),
                    "第 " + (index + 1) + " 页没有显式 p:bg，会退回母版白底");
            return slide.getBackground().getFillColor();
        }
    }

    /** 第 5 页设备表最后一行的首个单元格：正常应是「…… 其余 N 项」汇总行 */
    private static String deviceTableFooter(byte[] bytes) throws Exception {
        try (XMLSlideShow ppt = open(bytes)) {
            for (Shape<?, ?> shape : ppt.getSlides().get(4).getShapes()) {
                if (shape instanceof XSLFTable) {
                    XSLFTable table = (XSLFTable) shape;
                    XSLFTableCell cell = table.getCell(table.getNumberOfRows() - 1, 0);
                    return cell == null || cell.getText() == null ? "" : cell.getText().trim();
                }
            }
        }
        return "";
    }

    /** 读第 5 页设备表的「空间」列（跳过表头），用来验证按空间轮流取而不是清一色客厅 */
    private static List<String> deviceTableRooms(byte[] bytes) throws Exception {
        List<String> rooms = new ArrayList<>();
        try (XMLSlideShow ppt = open(bytes)) {
            for (Shape<?, ?> shape : ppt.getSlides().get(4).getShapes()) {
                if (!(shape instanceof XSLFTable)) {
                    continue;
                }
                XSLFTable table = (XSLFTable) shape;
                for (int r = 1; r < table.getNumberOfRows(); r++) {
                    XSLFTableCell cell = table.getCell(r, 0);
                    if (cell != null && cell.getText() != null && !cell.getText().isBlank()) {
                        String v = cell.getText().trim();
                        // 末尾那行「…… 其余 N 项」是汇总行，不是设备数据
                        if (!v.startsWith("……")) {
                            rooms.add(v);
                        }
                    }
                }
            }
        }
        return rooms;
    }

    private static String slideText(byte[] bytes, int index) throws Exception {
        try (XMLSlideShow show = open(bytes)) {
            StringBuilder sb = new StringBuilder();
            for (Shape shape : show.getSlides().get(index).getShapes()) {
                if (shape instanceof XSLFTextShape text) {
                    sb.append(text.getText()).append('\n');
                }
            }
            return sb.toString();
        }
    }
}
