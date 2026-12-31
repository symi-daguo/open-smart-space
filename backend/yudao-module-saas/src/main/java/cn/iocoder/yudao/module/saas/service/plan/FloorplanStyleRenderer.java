/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import lombok.extern.slf4j.Slf4j;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 户型图风格渲染（服务端图像滤镜）
 *
 * <b>为什么不用外部 AI 生图做主力</b>
 *   「把底图换个风格」是高频小操作，不能每次都等网络、还要消耗生图额度，
 *   更不能因为用户没配 API Key 就完全用不了。所以四种基础风格用纯本地滤镜做：
 *   零成本、毫秒级、结果确定（同一张图每次生成都一样，便于对账和回归）。
 *   AI 风格留成另一条路（variant.source = 'ai'），接上服务商即可并存。
 *
 * <b>为什么手写像素而不是引 OpenCV / ImageMagick</b>
 *   只做「灰度 + 反相 + 色调映射 + Sobel 边缘」这四件事，几十行就够。
 *   引一个图像库要几十 MB 依赖和额外的 native 库，对 4G 服务器是纯负担。
 *
 * <b>性能</b>
 *   逐像素在 Java 里对 1200x800 约 100 万次，单张 50~150ms，可以接受。
 *   超过 MAX_EDGE 的图先等比缩小 —— 户型图放大到 4000px 没有额外信息量，
 *   但耗时是平方级涨的。
 */
@Slf4j
public final class FloorplanStyleRenderer {

    /** 处理尺寸上限：超过就等比缩小（原图尺寸另存，画布仍按原比例显示） */
    private static final int MAX_EDGE = 2400;

    /** 支持的内置风格：key → 中文名 */
    public static final Map<String, String> BUILTIN_STYLES = new LinkedHashMap<>();

    static {
        BUILTIN_STYLES.put("blueprint", "蓝图");
        BUILTIN_STYLES.put("sketch", "手绘线稿");
        BUILTIN_STYLES.put("warm", "暖色纸张");
        BUILTIN_STYLES.put("dark", "深色模式");
    }

    private FloorplanStyleRenderer() {
    }

    /**
     * 按风格渲染
     *
     * @param source 原图字节
     * @param style  见 {@link #BUILTIN_STYLES}
     * @return PNG 字节；风格不认识或解码失败返回 null（由调用方决定报错还是回退）
     */
    public static byte[] render(byte[] source, String style) {
        if (source == null || source.length == 0 || style == null) {
            return null;
        }
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(source));
            if (src == null) {
                log.warn("[render][图片解码失败，可能不是常见格式]");
                return null;
            }
            BufferedImage scaled = downscaleIfNeeded(src);
            BufferedImage out = switch (style) {
                case "blueprint" -> blueprint(scaled);
                case "sketch" -> sketch(scaled);
                case "warm" -> warm(scaled);
                case "dark" -> dark(scaled);
                default -> null;
            };
            if (out == null) {
                return null;
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(out, "png", bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.warn("[render][风格 {} 渲染失败]", style, e);
            return null;
        }
    }

    // ==================== 四种风格 ====================

    /**
     * 蓝图：深蓝底 + 亮蓝白线
     *
     * 先反相让墙线变亮（原图是白底黑线，反相后黑线变白），
     * 再把亮度映射到深蓝→浅蓝的色阶上。这是工程图纸的经典观感。
     */
    private static BufferedImage blueprint(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = 255 - luminance(src.getRGB(x, y));
                // v 大 = 原本是深色（墙线）→ 画成亮色；v 小 = 原本是白底 → 画成深蓝
                int r = clamp(15 + v * 25 / 100);
                int g = clamp(45 + v * 55 / 100);
                int b = clamp(95 + v * 85 / 100);
                out.setRGB(x, y, rgb(r, g, b));
            }
        }
        return out;
    }

    /**
     * 手绘线稿：白底 + 深灰线条（Sobel 边缘）
     *
     * 用梯度幅值当线条深浅：边缘越强线越黑，平坦区域留白。
     * 阈值以上的边才画 —— 否则纸纹和噪声会被全画成线，看起来一团脏。
     */
    private static BufferedImage sketch(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[][] gray = toGrayMatrix(src);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int gx = 0;
                int gy = 0;
                if (x > 0 && x < w - 1 && y > 0 && y < h - 1) {
                    gx = -gray[y - 1][x - 1] - 2 * gray[y][x - 1] - gray[y + 1][x - 1]
                            + gray[y - 1][x + 1] + 2 * gray[y][x + 1] + gray[y + 1][x + 1];
                    gy = -gray[y - 1][x - 1] - 2 * gray[y - 1][x] - gray[y - 1][x + 1]
                            + gray[y + 1][x - 1] + 2 * gray[y + 1][x] + gray[y + 1][x + 1];
                }
                int magnitude = Math.min(255, (int) Math.sqrt(gx * gx + gy * gy));
                // 阈值 60：低于它的当作纸面留白，避免噪点糊成灰片
                int ink = magnitude < 60 ? 0 : Math.min(255, (magnitude - 60) * 2);
                int value = 255 - ink;
                out.setRGB(x, y, rgb(value, value, value));
            }
        }
        return out;
    }

    /**
     * 暖色纸张：米黄底 + 棕线，像打印在旧图纸上
     *
     * 注意明暗方向：原图是白底黑线，映射后要「白底→亮米黄、黑线→深棕」，
     * 也就是**亮度越高输出越亮**。第一版写成 `246 - gray*0.52`（越高越暗），
     * 整张图翻成了深棕色，白底变成棕底、黑线变成亮线 —— 方向反了。
     */
    private static BufferedImage warm(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int gray = luminance(src.getRGB(x, y));
                // gray=255（白底）→ 接近 (248, 242, 226) 的米黄；gray=0（墙线）→ 深棕
                int r = clamp(78 + gray * 170 / 255);
                int g = clamp(64 + gray * 178 / 255);
                int b = clamp(46 + gray * 180 / 255);
                out.setRGB(x, y, rgb(r, g, b));
            }
        }
        return out;
    }

    /** 深色模式：黑底 + 亮线，适合夜间和大屏 */
    private static BufferedImage dark(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = 255 - luminance(src.getRGB(x, y));
                // 反相后有 20 的底噪抬升，避免纯黑一片看不出层次
                int value = clamp(20 + v * 88 / 100);
                out.setRGB(x, y, rgb(value, value, value));
            }
        }
        return out;
    }

    // ==================== 小工具 ====================

    /** 超过 MAX_EDGE 等比缩小；没超原样返回 */
    private static BufferedImage downscaleIfNeeded(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int max = Math.max(w, h);
        if (max <= MAX_EDGE) {
            return src;
        }
        double ratio = (double) MAX_EDGE / max;
        int nw = Math.max(1, (int) Math.round(w * ratio));
        int nh = Math.max(1, (int) Math.round(h * ratio));
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        return out;
    }

    /** 提取灰度矩阵（Sobel 要频繁读邻域，先摊平比反复 getRGB 快得多） */
    private static int[][] toGrayMatrix(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[][] gray = new int[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                gray[y][x] = luminance(src.getRGB(x, y));
            }
        }
        return gray;
    }

    /** 亮度：用 ITU-R BT.601 加权，比简单平均更接近人眼感受 */
    private static int luminance(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static int rgb(int r, int g, int b) {
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }
}
