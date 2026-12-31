/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.contract;

import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.ContractFieldDef;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.PDF_RENDER_FAILED;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.PDF_TEMPLATE_BROKEN;

/**
 * PDF 引擎：模板填充 → 盖电子章 → 叠手写签名 → 算存证哈希
 *
 * <h2>PDFBox 3.x 的三个必须遵守的点</h2>
 * <ol>
 *   <li><b>加载 API 变了</b>：{@code PDDocument.load()} 已删除，只能用
 *       {@link Loader#loadPDF(byte[])}。写老代码的编译期就报错，还算友好；
 *       危险的是网上大量示例仍是 2.x 的写法。</li>
 *   <li><b>中文必须嵌入字体</b>：{@link PDType0Font}，见 {@link ContractPdfFont}。
 *       用 {@code PDType1Font.HELVETICA} 中文全变方块。</li>
 *   <li><b>叠加内容必须用 {@link PDPageContentStream.AppendMode#APPEND}</b>：
 *       默认构造是 OVERWRITE，会<b>清空</b>模板原有内容 —— 生成出来的合同只剩
 *       我们写的那几个字，而页数、文件大小都正常，肉眼要打开才发现。</li>
 * </ol>
 *
 * <h2>坐标系</h2>
 * PDF 原点在<b>左下角</b>、Y 向上；前端拖拽得到的是屏幕坐标，原点在<b>左上角</b>、Y 向下。
 * 换算公式（height 是框高，不是页高）：
 * <pre>
 *   pdfX = screenX
 *   pdfY = pageHeight - screenY - height
 * </pre>
 * 少减那个 height，整块内容会上移一个框高，正好压到上一行的表格线上。
 * 模板字段支持 percent 模式时，换算在 {@link #resolveRect} 里一次做完。
 */
@Slf4j
@Component
public class PdfContractEngine {

    private static final DateTimeFormatter SIGN_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Resource
    private ContractFileStore contractFileStore;

    // ==================== 1. 模板填充 ====================

    /**
     * 填充模板（URL 版本）：按 URL 取回模板字节后填充
     *
     * 引擎不认识「文件存储」，取字节的动作交给 {@link ContractFileStore}，
     * 这样单测可以直接喂 byte[]，不需要起文件服务。
     */
    public byte[] fillTemplate(String templatePdfUrl, List<ContractFieldDef> fields,
                               Map<String, Object> values) {
        return fillTemplate(contractFileStore.read(templatePdfUrl), fields, values);
    }

    /**
     * 填充模板（字节版本）
     *
     * @param templatePdf 模板 PDF 字节
     * @param fields      字段定义（坐标为 absolute / percent 两种口径之一）
     * @param values      字段值，key 与 {@link ContractFieldDef#getKey()} 对应
     * @return 填充后的 PDF 字节
     */
    public byte[] fillTemplate(byte[] templatePdf, List<ContractFieldDef> fields,
                               Map<String, Object> values) {
        if (fields == null || fields.isEmpty()) {
            // 没有字段定义就原样返回：模板本身可能就是一份成品合同，只是拿来存证
            return templatePdf;
        }
        Map<String, Object> safeValues = values == null ? Map.of() : values;
        try (PDDocument doc = loadDocument(templatePdf)) {
            PDType0Font font = ContractPdfFont.load(doc);
            Map<Integer, List<ContractFieldDef>> byPage = groupByPage(fields);
            for (Map.Entry<Integer, List<ContractFieldDef>> entry : byPage.entrySet()) {
                int pageIndex = entry.getKey() - 1;
                if (pageIndex < 0 || pageIndex >= doc.getNumberOfPages()) {
                    log.warn("[fillTemplate][字段所在页码 {} 超出总页数 {}，已跳过]",
                            entry.getKey(), doc.getNumberOfPages());
                    continue;
                }
                PDPage page = doc.getPage(pageIndex);
                // APPEND + compress + resetContext：覆盖模式会清空模板原有内容（见类注释）
                try (PDPageContentStream cs = new PDPageContentStream(
                        doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    for (ContractFieldDef field : entry.getValue()) {
                        writeField(cs, font, page, field, safeValues.get(field.getKey()));
                    }
                }
            }
            return save(doc);
        } catch (IOException e) {
            throw exception(PDF_RENDER_FAILED, "填充模板失败：" + e.getMessage());
        }
    }

    /** 逐个字段写入；单个字段出问题（字体缺字形、坐标为脏数据）只跳过，不让整份合同失败 */
    private void writeField(PDPageContentStream cs, PDType0Font font, PDPage page,
                            ContractFieldDef field, Object rawValue) throws IOException {
        try {
            String text = PdfTextWriter.format(field, rawValue);
            if (!StringUtils.hasText(text)) {
                return;
            }
            float[] rect = resolveRect(page, field);
            float fontSize = field.getFontSize() == null
                    ? PdfTextWriter.DEFAULT_FONT_SIZE : field.getFontSize().floatValue();
            // 金额右对齐 + 千分位：财务看金额永远从右往左对小数点，左对齐的金额表没人核得动
            PdfTextWriter.write(cs, font, text, rect[0], rect[1], rect[2], rect[3], fontSize,
                    "amount".equalsIgnoreCase(field.getType()));
        } catch (RuntimeException e) {
            log.warn("[writeField][字段 {} 写入失败，已跳过] key={}", field.getLabel(), field.getKey(), e);
        }
    }

    /**
     * 字段框 → PDF 坐标（x, y, width, height），原点左下
     *
     * <pre>
     * absolute：x/y/width/height 已是 PDF 点、原点左下，直接用
     * percent ：x/width 相对页宽，y/height 相对页高、原点左上（屏幕口径），换算为
     *            pdfX = x/100 * pageW
     *            pdfY = pageH - y/100 * pageH - height/100 * pageH
     * </pre>
     */
    private float[] resolveRect(PDPage page, ContractFieldDef field) {
        float pageW = page.getMediaBox().getWidth();
        float pageH = page.getMediaBox().getHeight();
        double x = num(field.getX());
        double y = num(field.getY());
        double w = num(field.getWidth());
        double h = num(field.getHeight());
        if (field.isPercentMode()) {
            float fw = (float) (w / 100d * pageW);
            float fh = (float) (h / 100d * pageH);
            float fx = (float) (x / 100d * pageW);
            float fy = pageH - (float) (y / 100d * pageH) - fh;
            return new float[]{fx, fy, fw, fh};
        }
        return new float[]{(float) x, (float) y, (float) w, (float) h};
    }

    /**
     * 在框内写字：放不下先缩字号，缩到 5pt 还放不下就截断加省略号
     *
     * 实现在 {@link PdfTextWriter}（那段逻辑与合同无关，任何 PDF 填表都用得上，
     * 也顺带把本类控制在单文件 400 行以内）。
     */
    // ==================== 2. 盖章 ====================

    /**
     * 在指定页叠加印章图片
     *
     * @param pdfBytes      原 PDF
     * @param pageNo        页码，从 1 开始
     * @param x,y,w,h       印章框（PDF 点，原点左下）
     * @param sealImage     印章 PNG 字节（透明背景效果最好）
     * @param opacity       不透明度 0~1
     */
    public byte[] applySeal(byte[] pdfBytes, int pageNo, float x, float y, float w, float h,
                            byte[] sealImage, float opacity) {
        try (PDDocument doc = loadDocument(pdfBytes)) {
            PDPage page = pageOf(doc, pageNo);
            PDImageXObject image = PDImageXObject.createFromByteArray(doc, sealImage, "seal");
            float[] box = fitInside(image, x, y, w, h);
            try (PDPageContentStream cs = new PDPageContentStream(
                    doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                // PDFBox 3 移除了 PDPageContentStream.setNonStrokingAlphaConstant()，
                // 透明度必须通过 ExtGState 的 ca 参数下发。ca 只影响填充（图片按填充算），
                // 不影响描边；画完立刻复位成 1，避免同一 content stream 里后续文字也变透明。
                cs.setGraphicsStateParameters(alphaState(clampAlpha(opacity)));
                cs.drawImage(image, box[0], box[1], box[2], box[3]);
                cs.setGraphicsStateParameters(alphaState(1f));
            }
            return save(doc);
        } catch (IOException e) {
            throw exception(PDF_RENDER_FAILED, "盖章失败：" + e.getMessage());
        }
    }

    // ==================== 3. 手写签名 ====================

    /**
     * 叠加手写签名图 + 签名栏文字（签署人 / 时间）
     *
     * @param meta 签名栏文字内容；为空时只贴图不写字
     */
    public byte[] appendSignature(byte[] pdfBytes, int pageNo, float x, float y, float w, float h,
                                  byte[] signatureImage, SignMeta meta) {
        try (PDDocument doc = loadDocument(pdfBytes)) {
            PDPage page = pageOf(doc, pageNo);
            PDImageXObject image = PDImageXObject.createFromByteArray(doc, signatureImage, "signature");
            float[] box = fitInside(image, x, y, w, h);
            try (PDPageContentStream cs = new PDPageContentStream(
                    doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                cs.drawImage(image, box[0], box[1], box[2], box[3]);
                String line = meta == null ? "" : meta.toLine();
                if (StringUtils.hasText(line)) {
                    // 贴在签名框下方；下方放不下（框已经贴到页脚）就改到上方
                    float lineY = y - 14f > 20f ? y - 14f : y + h + 4f;
                    float lineWidth = Math.max(w, 200f);
                    PDType0Font font = ContractPdfFont.load(doc);
                    PdfTextWriter.write(cs, font, line, x, lineY, lineWidth, 10f, 7.5f, false);
                }
            }
            return save(doc);
        } catch (IOException e) {
            throw exception(PDF_RENDER_FAILED, "签名叠加失败：" + e.getMessage());
        }
    }

    /** 签名栏文字：谁、什么时候、哪份合同 —— 三者缺一，日后举证时都说不清 */
    @Data
    public static class SignMeta {
        private String signerName;
        private LocalDateTime signTime;
        private String contractNo;

        String toLine() {
            StringBuilder sb = new StringBuilder();
            sb.append("签署人：").append(StringUtils.hasText(signerName) ? signerName : "-");
            sb.append("    签署时间：")
                    .append(signTime == null ? "-" : signTime.format(SIGN_TIME_FMT));
            if (StringUtils.hasText(contractNo)) {
                sb.append("    合同编号：").append(contractNo);
            }
            return sb.toString();
        }
    }

    // ==================== 4. 工具 ====================

    /** 读 PDF 页数（上传模板时校验用） */
    public int pageCount(byte[] pdfBytes) {
        try (PDDocument doc = loadDocument(pdfBytes)) {
            return doc.getNumberOfPages();
        } catch (IOException e) {
            throw exception(PDF_TEMPLATE_BROKEN);
        }
    }

    /**
     * 读某一页的尺寸（宽, 高），单位 PDF 点
     *
     * 盖章前用它校验「章有没有盖到纸外」：signX/signY 是前端按 PDF 点提交的，
     * 一旦前端按 A4 写死而模板其实是 A3，章就会落在页外的空白处，
     * 文件看起来正常、打开却什么都看不到。
     */
    public float[] pageSize(byte[] pdfBytes, int pageNo) {
        try (PDDocument doc = loadDocument(pdfBytes)) {
            PDPage page = pageOf(doc, pageNo);
            return new float[]{page.getMediaBox().getWidth(), page.getMediaBox().getHeight()};
        } catch (IOException e) {
            throw exception(PDF_TEMPLATE_BROKEN);
        }
    }

    /** SHA-256，返回 64 位小写十六进制。存证与验真都用它，一定要有确定的大小写 */
    public static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            // JVM 必须实现 SHA-256，走不到这里；真走到了属于环境损坏，不能静默返回空串
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    /** 按页分组（保持字段原顺序，后定义的字段覆盖先定义的） */
    private Map<Integer, List<ContractFieldDef>> groupByPage(List<ContractFieldDef> fields) {
        Map<Integer, List<ContractFieldDef>> result = new HashMap<>();
        for (ContractFieldDef field : fields) {
            if (field == null || !StringUtils.hasText(field.getKey())) {
                continue;
            }
            int pageNo = field.getPage() == null ? 1 : field.getPage();
            result.computeIfAbsent(pageNo, k -> new ArrayList<>()).add(field);
        }
        return result;
    }

    /** 图片按原始比例塞进框内居中，不拉伸 —— 圆章拉成椭圆会被当成假章 */
    private float[] fitInside(PDImageXObject image, float x, float y, float w, float h) {
        float imgW = Math.max(image.getWidth(), 1);
        float imgH = Math.max(image.getHeight(), 1);
        float scale = Math.min(w / imgW, h / imgH);
        float drawW = imgW * scale;
        float drawH = imgH * scale;
        return new float[]{x + (w - drawW) / 2f, y + (h - drawH) / 2f, drawW, drawH};
    }

    private PDPage pageOf(PDDocument doc, int pageNo) {
        if (pageNo < 1 || pageNo > doc.getNumberOfPages()) {
            throw exception(PDF_RENDER_FAILED,
                    "页码 " + pageNo + " 超出范围（共 " + doc.getNumberOfPages() + " 页）");
        }
        return doc.getPage(pageNo - 1);
    }

    private PDDocument loadDocument(byte[] pdfBytes) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw exception(PDF_TEMPLATE_BROKEN);
        }
        try {
            // PDFBox 3.x：PDDocument.load() 已删除，只能用 Loader
            return Loader.loadPDF(pdfBytes);
        } catch (IOException e) {
            throw exception(PDF_TEMPLATE_BROKEN);
        }
    }

    /** 内存里落盘再取字节：try-with-resources 保证 PDDocument 一定会关 */
    private byte[] save(PDDocument doc) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.save(out);
            return out.toByteArray();
        }
    }

    private float clampAlpha(float opacity) {
        if (opacity <= 0f) {
            return 1f; // 0 等于看不见，等同于一枚没盖上的章，按不透明处理更安全
        }
        return Math.min(opacity, 1f);
    }

    private double num(Double value) {
        return value == null ? 0d : value;
    }

    /**
     * 构造只带填充透明度（ca）的 ExtGState。
     *
     * <p>PDFBox 3 移除了 {@code PDPageContentStream.setNonStrokingAlphaConstant}，
     * 透明度只能通过 ExtGState 下发。每次新建实例而不是复用同一个：
     * ExtGState 按值写进内容流，复用对象改 ca 值不会影响已写入的指令。
     */
    private static PDExtendedGraphicsState alphaState(float alpha) {
        PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
        gs.setNonStrokingAlphaConstant(alpha);
        return gs;
    }

}
