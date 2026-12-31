/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDesignerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSharePublicRespVO;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 第 3 页（3D 视角）配图的落地验证
 *
 * <p>锁两件事：
 * <ol>
 *   <li>有渲染图时，pptx 里真的多了一张图（不是只在 VO 里塞了个字段）—— 用 POI 反读校验；</li>
 *   <li>没有渲染图时，导出仍然成功、页数仍是 7 页、第 3 页退回纯文字且没有空白图框。</li>
 * </ol>
 *
 * <p>图用 {@code data:image/png;base64,} 内联，不依赖网络/图床 —— 这个分支本身也是
 * 预留的上图方式（渲染服务以后直接把结果塞字段即可）。
 */
class PlanSharePptxImageTest {

    private static final int IMG_W = 1200;
    private static final int IMG_H = 750;

    @Test
    @DisplayName("有渲染图：第 3 页出现图片，字节数明显变大")
    void threeDPageEmbedsRenderImage() throws Exception {
        byte[] png = samplePng();
        String dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(png);

        PlanSharePptxService service = new PlanSharePptxService();
        byte[] withImage = service.generate(vo(dataUri));

        assertEquals(7, slideCount(withImage), "页数必须仍是 7 页");
        assertEquals(1, pictureCount(withImage, 2), "第 3 页应有且仅有一张效果图");
        // 无图版本同时生成，做字节数对比（同一份内容，唯一差异就是图）
        byte[] withoutImage = service.generate(vo(null));
        assertEquals(7, slideCount(withoutImage), "无图版本也必须仍是 7 页");
        assertEquals(0, pictureCount(withoutImage, 2), "无图版本第 3 页不应出现图片");

        System.out.printf("[pptx-image] 1200x750 PNG 原始 %d 字节；含图 pptx %d 字节；无图 pptx %d 字节；差值 %d 字节%n",
                png.length, withImage.length, withoutImage.length,
                withImage.length - withoutImage.length);

        assertTrue(withImage.length > withoutImage.length + 500_000,
                "含图册子应比无图册子至少大 500KB，实际差值 " + (withImage.length - withoutImage.length) + " 字节");
    }

    @Test
    @DisplayName("无渲染图：导出成功且第 3 页退回纯文字版式")
    void threeDPageFallsBackToText() throws Exception {
        PlanSharePptxService service = new PlanSharePptxService();
        byte[] bytes = service.generate(vo(null));

        assertNotNull(bytes);
        assertEquals(7, slideCount(bytes), "页数必须仍是 7 页");
        assertEquals(0, pictureCount(bytes, 2), "没有图时第 3 页不能留图片占位框");
        // 纯文字版式仍然带着“演示地址”，说明不是空白页
        assertTrue(slideText(bytes, 2).contains("演示地址："), "退回后仍应展示演示地址");
        assertFalse(slideText(bytes, 2).contains("方案效果图"), "没有图时不应出现图片说明文案");
    }

    // ==================== 构造 / 断言工具 ====================

    /** 最小可用分享数据：一份方案 + 一张户型（渲染图可空） */
    private static PlanSharePublicRespVO vo(String renderImageLight) {
        PlanDesignerRespVO plan = new PlanDesignerRespVO();
        plan.setPlanId(9001L);
        plan.setPlanName("三室两厅全屋智能方案");
        plan.setCustomerName("张先生");

        PlanDesignerRespVO.FloorplanVO fp = new PlanDesignerRespVO.FloorplanVO();
        fp.setId(1L);
        fp.setName("一层");
        fp.setRenderImageLight(renderImageLight);
        fp.setScaleRatio(new BigDecimal("50"));

        PlanDesignerRespVO.RoomVO room = new PlanDesignerRespVO.RoomVO();
        room.setId(11L);
        room.setName("客厅");
        room.setAreaSqm(new BigDecimal("24.60"));
        fp.setRooms(new ArrayList<>(java.util.List.of(room)));
        plan.setFloorplans(new ArrayList<>(java.util.List.of(fp)));

        PlanSharePublicRespVO vo = new PlanSharePublicRespVO();
        vo.setToken("test-token");
        vo.setPlan(plan);
        return vo;
    }

    /**
     * 生成一张 1200×750 的噪点图
     *
     * <p>不用纯色/渐变：那种图 PNG 压缩后只有几 KB，册子字节数几乎看不出变化，
     * 测不出「图确实被写进 pptx」这件事。噪点不可压缩（≈2.7MB），
     * 字节差直接等于图片体积，断言才有意义。
     */
    private static byte[] samplePng() {
        BufferedImage image = new BufferedImage(IMG_W, IMG_H, BufferedImage.TYPE_INT_RGB);
        java.util.Random random = new java.util.Random(20261125L);
        int[] pixels = new int[IMG_W * IMG_H];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = random.nextInt(0x1000000);
        }
        image.setRGB(0, 0, IMG_W, IMG_H, pixels, 0, IMG_W);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("测试用 PNG 生成失败", e);
        }
    }

    private static XMLSlideShow open(byte[] bytes) throws Exception {
        return new XMLSlideShow(new ByteArrayInputStream(bytes));
    }

    private static int slideCount(byte[] bytes) throws Exception {
        try (XMLSlideShow show = open(bytes)) {
            return show.getSlides().size();
        }
    }

    private static int pictureCount(byte[] bytes, int slideIndex) throws Exception {
        try (XMLSlideShow show = open(bytes)) {
            XSLFSlide slide = show.getSlides().get(slideIndex);
            int count = 0;
            for (org.apache.poi.sl.usermodel.Shape shape : slide.getShapes()) {
                if (shape instanceof XSLFPictureShape) {
                    count++;
                }
            }
            return count;
        }
    }

    private static String slideText(byte[] bytes, int slideIndex) throws Exception {
        try (XMLSlideShow show = open(bytes)) {
            StringBuilder sb = new StringBuilder();
            for (org.apache.poi.sl.usermodel.Shape shape : show.getSlides().get(slideIndex).getShapes()) {
                if (shape instanceof org.apache.poi.xslf.usermodel.XSLFTextShape text) {
                    sb.append(text.getText()).append('\n');
                }
            }
            return sb.toString();
        }
    }
}
