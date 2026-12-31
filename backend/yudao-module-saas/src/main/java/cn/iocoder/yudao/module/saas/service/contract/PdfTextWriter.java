/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.ContractFieldDef;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;

/**
 * 把「一段文字」画进「一个框」里 —— PDF 里最难又最容易被忽略的那一步
 *
 * <h3>为什么不能直接 showText</h3>
 * PDF 的文字流<b>不会自动换行，也不会自动裁剪</b>。给一个 120pt 宽的字段框写 30 个汉字，
 * 文字会一路画到右边的表格线上，甚至跑到页面外 —— 文件能打开、页数也正常，
 * 只有人肉眼看到才会发现合同串行了。合同最长的字段恰恰是「项目名称」「收款账户」，
 * 而模板的框宽是按最短示例拉的，所以这不是小概率事件。
 *
 * <h3>处理顺序：先缩字号，缩到底再截断</h3>
 * <ol>
 *   <li>字号从配置值开始，每次 -0.5pt，直到文字放得下或到达 5pt 下限</li>
 *   <li>5pt 还放不下，就按字符二分截断并补「…」</li>
 * </ol>
 * 这个优先级来自业务取舍：缩小字号只影响美观，截断会丢信息。
 * 但也不能无限缩 —— 小于 5pt 打印出来是一条灰线，等于没写。
 *
 * 从 {@link PdfContractEngine} 拆出来，一是因为引擎已经够长（单文件 400 行上限），
 * 二是因为这段逻辑与「合同」无关，任何 PDF 填表都能用。
 */
@Slf4j
public final class PdfTextWriter {

    /** 默认字号（PDF 点）。A4 正文常见 9~12，10 是折中 */
    public static final float DEFAULT_FONT_SIZE = 10f;
    /** 自动缩小的下限：再小打印出来就是一条灰线，不如截断 */
    private static final float MIN_FONT_SIZE = 5f;
    /** 每次缩小的步长：0.5 足够细，最多 10 次循环就到底 */
    private static final float FONT_STEP = 0.5f;
    /** 省略号：Noto Sans SC 有 U+2026，不会变成方块 */
    private static final String ELLIPSIS = "…";
    /** 金额格式：千分位 + 两位小数，财务口径统一 */
    private static final String AMOUNT_PATTERN = "#,##0.00";

    private PdfTextWriter() {
    }

    /**
     * 在框内写一行字（垂直居中、可选右对齐、超长自动缩字或截断）
     *
     * @param x,y      框左下角（PDF 点，原点左下）
     * @param w,h      框宽高
     * @param rightAlign 金额右对齐；其余左对齐
     */
    public static void write(PDPageContentStream cs, PDType0Font font, String rawText,
                             float x, float y, float w, float h,
                             float fontSize, boolean rightAlign) throws IOException {
        String text = sanitize(rawText);
        if (text.isEmpty() || w <= 0 || h <= 0) {
            return;
        }
        float size = Math.max(fontSize, MIN_FONT_SIZE);
        // 框比字号还矮时先按框高压，否则字会上下都溢出
        size = Math.min(size, Math.max(h * 0.9f, MIN_FONT_SIZE));
        float width = width(font, text, size);
        while (width > w && size > MIN_FONT_SIZE) {
            size = Math.max(MIN_FONT_SIZE, size - FONT_STEP);
            width = width(font, text, size);
        }
        if (width > w) {
            text = ellipsize(font, text, w, size);
            width = width(font, text, size);
        }
        if (text.isEmpty()) {
            return;
        }
        float startX = rightAlign ? x + w - width : x;
        if (startX < x) {
            startX = x; // 框极窄时右对齐会让文字画到框左边，兜回左边界
        }
        // 0.35 ≈ capHeight/2，基线抬到框的垂直中线，视觉上才是居中的
        float baseline = y + h / 2f - size * 0.35f;
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(startX, baseline);
        cs.showText(text);
        cs.endText();
    }

    /**
     * 按字段类型格式化：金额千分位 + 两位小数，日期统一 yyyy-MM-dd，其余原样
     *
     * 金额用 {@link BigDecimal} 而不是 double：12.8 万写成 128000.005 时，
     * double 四舍五入的结果会漂，财务看了会问「谁改了我的数」。
     */
    public static String format(ContractFieldDef field, Object rawValue) {
        if (rawValue == null) {
            return "";
        }
        String type = field.getType() == null ? "text" : field.getType();
        String value = String.valueOf(rawValue).trim();
        if (value.isEmpty()) {
            return "";
        }
        if ("amount".equalsIgnoreCase(type)) {
            try {
                return new DecimalFormat(AMOUNT_PATTERN).format(new BigDecimal(value.replace(",", "")));
            } catch (NumberFormatException e) {
                log.warn("[format][金额字段 {} 的值({}) 不是数字，按原文写入]", field.getKey(), value);
                return value;
            }
        }
        if ("date".equalsIgnoreCase(type) && value.length() > 10 && value.charAt(4) == '-') {
            // "yyyy-MM-dd'T'HH:mm:ss" / "yyyy-MM-dd HH:mm:ss" 都取日期部分
            return value.substring(0, 10);
        }
        return value;
    }

    /** 二分找「能放下 + 省略号」的最长前缀，避免逐字测量（长文本会测上百次） */
    private static String ellipsize(PDType0Font font, String text, float maxWidth, float size)
            throws IOException {
        float ellipsisWidth = width(font, ELLIPSIS, size);
        if (ellipsisWidth > maxWidth) {
            return "";
        }
        int low = 0;
        int high = text.length();
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (width(font, text.substring(0, mid), size) + ellipsisWidth <= maxWidth) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low <= 0 ? "" : text.substring(0, low) + ELLIPSIS;
    }

    /** 字宽 = getStringWidth / 1000 × 字号（PDF 字体宽度单位是 1/1000 em） */
    private static float width(PDType0Font font, String text, float size) throws IOException {
        return font.getStringWidth(text) / 1000f * size;
    }

    /**
     * 去掉字体里没有的字符
     *
     * Noto Sans SC 没有 emoji 与大部分符号区字符，{@code showText} 遇到会抛
     * "No glyph for U+1F600" 并中断整份 PDF。合同标题里夹一个 emoji 就整单失败，
     * 代价太高 —— 删掉字符、保住合同，是更合理的取舍。
     */
    static String sanitize(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isHighSurrogate(c) || Character.isLowSurrogate(c)) {
                continue; // 非 BMP 字符（emoji 等）直接丢弃
            }
            if (c < 0x20 && c != '\t') {
                continue; // 控制字符
            }
            sb.append(c);
        }
        return sb.toString();
    }

}
