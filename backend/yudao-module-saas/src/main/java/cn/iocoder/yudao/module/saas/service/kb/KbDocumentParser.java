/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 文档解析器：文件字节 → 纯文本 + 页数 + 标题行
 *
 * <h3>为什么 AutoDetectParser 做成单例字段</h3>
 * Tika 的 Parser 实现是**设计为线程安全**的（官方文档明确说可以复用），
 * 而 AutoDetectParser 构造时会扫一遍 ServiceLoader 把十几个 parser 装进来，
 * 每次解析都 new 一次等于每次上传都做一次类加载扫描。做成字段 =
 * 每个 Spring 容器一份，解析几百份文档也只扫一次。
 *
 * <h3>为什么 BodyContentHandler 必须传 -1</h3>
 * {@code new BodyContentHandler()} 的无参构造内部是 {@code new BodyContentHandler(100 * 1024)}，
 * 也就是**只收 10 万个字符，超出的部分静默丢弃、不报错**。
 * 一份 300 页的安装手册轻松超过 10 万字，表现是「解析成功、但后半本查不到」——
 * 这类问题排查成本极高（向量库里有数据、也能检索，只是内容缺了）。
 * 所以必须显式 {@code new BodyContentHandler(-1)} 表示不限。
 *
 * <h3>为什么不接 OCR</h3>
 * 扫描件（图片型 PDF）要 OCR 才有文字，而 OCR 要么引 Tesseract（+语言包，几十 MB，
 * 中文识别质量还看具体版本），要么调云端（成本和合规都要另说）。
 * v1 明确不支持：判定出来直接落 status=5，并把「请上传可复制文字的版本」告诉上传者。
 */
@Slf4j
@Component
public class KbDocumentParser {

    /** 线程安全，容器内一份（理由见类注释） */
    private final AutoDetectParser parser = new AutoDetectParser();

    /**
     * 标题行：markdown 的 {@code #}~{@code ######}，或中文手册常见的
     * {@code 1 / 1.2 / 1.2.3} 编号开头。
     *
     * 只做「粗提」，不追求 AST 级准确 —— 它的用途是给分块加章节前缀
     * （区分「故障排查」和「变更流程」里同样出现的「重启服务」），
     * 多提几个假标题的代价只是前缀略长，漏提的代价是检索时同词不同章节撞在一起。
     */
    private static final Pattern MD_HEADING = Pattern.compile("^#{1,6}\\s+.+$");

    private static final Pattern NUM_HEADING = Pattern.compile("^\\d+(\\.\\d+)*[\\s、.．]+\\S.*$");

    /** 扫描件判定：平均每页可读字符少于这个数，基本就是扫描图 */
    private static final int SCANNED_CHARS_PER_PAGE = 50;

    /** 1~2 页的短文档改用绝对下限判扫描件（理由见 isScanned） */
    private static final int SHORT_DOC_MIN_CHARS = 20;

    /** 支持的扩展名（其余直接拒，不要靠 MIME 猜——.md 的 MIME 各家实现都不一样） */
    private static final List<String> SUPPORTED = List.of("pdf", "docx", "doc", "txt", "md");

    /**
     * 解析一份文档
     *
     * @param content  文件字节
     * @param filename 原文件名，用于判断扩展名 + 帮助 Tika 识别 MIME
     * @return 解析结果，永不为 null（失败直接抛业务异常）
     */
    public ParsedDoc parse(byte[] content, String filename) {
        if (content == null || content.length == 0) {
            throw exception(KB_DOC_UPLOAD_EMPTY);
        }
        String ext = extension(filename);
        if (!SUPPORTED.contains(ext)) {
            throw exception(KB_DOC_UNSUPPORTED_TYPE);
        }

        // txt / md 直接按 UTF-8 读：走 Tika 反而会被它的编码探测绕一圈
        // （Windows 上导出的 md 偶尔是 GBK，但我们的用户是浏览器上传，UTF-8 是主流）
        if ("txt".equals(ext) || "md".equals(ext)) {
            String text = stripBom(new String(content, StandardCharsets.UTF_8));
            return new ParsedDoc(text, 0, text.strip().length(), extractHeadingLines(text));
        }

        int pageCount = "pdf".equals(ext) ? countPdfPages(content) : 0;
        String text = extractTextWithTika(content, filename);
        return new ParsedDoc(text, pageCount, text.strip().length(), extractHeadingLines(text));
    }

    /**
     * 是否应判为扫描件
     *
     * 放在 Parser 外面（index service 调用）而不是 parse 里直接抛，是为了让调用方
     * 能把「扫描件」和「解析炸了」落到两个不同的状态（5 / 4），列表页提示不一样。
     *
     * 阈值 50：一页 A4 正常排版的正文约 800~1200 汉字；带大量图表的技术手册也很难低于 200。
     * 只有「整页是扫描图」或「整页只有页眉页脚」才会落到 50 以下。
     * 取 50 而不是 0，是因为扫描 PDF 里常带页码/水印文字，字符数不是严格的 0。
     *
     * 1~2 页的短文档不按「每页 50 字」判：一页的产品参数表、一页的告示，正文本来就只有几十字，
     * 按比例判会被误拒（实测一份 1 页合同模板只有 40 字，判成扫描件）。短文档改用绝对下限 20 字 ——
     * 真正的扫描页连 20 个字都凑不出来（页码常被 Tika 丢掉）。
     */
    public boolean isScanned(ParsedDoc doc) {
        if (doc == null || doc.pageCount() <= 0) {
            // 非 PDF（无页数概念）不按扫描件处理，交给正文是否为空去判断
            return false;
        }
        if (doc.pageCount() < 3) {
            return doc.charCount() < SHORT_DOC_MIN_CHARS;
        }
        return (long) doc.charCount() / doc.pageCount() < SCANNED_CHARS_PER_PAGE;
    }

    // ==================== 内部实现 ====================

    private String extractTextWithTika(byte[] content, String filename) {
        BodyContentHandler handler = new BodyContentHandler(-1); // -1：不限字符数，理由见类注释
        Metadata metadata = new Metadata();
        // 不给文件名时 Tika 只能靠魔数猜，.doc 与 .docx、无后缀的 txt 会互相误判
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, StrUtil.nullToEmpty(filename));
        // Tika 4 起 Parser.parse 需要 TikaInputStream；TikaInputStream.get(byte[]) 同时给出正确长度与随机读
        try (TikaInputStream in = TikaInputStream.get(content)) {
            parser.parse(in, handler, metadata, new ParseContext());
        } catch (Exception e) {
            log.warn("[extractTextWithTika][解析失败 file({}) err({})]", filename, e.getMessage());
            throw exception(KB_DOC_PARSE_FAILED, brief(e.getMessage()));
        }
        String text = handler.toString();
        if (StrUtil.isBlank(text)) {
            throw exception(KB_DOC_PARSE_FAILED, "没有解析出正文");
        }
        return text;
    }

    /**
     * PDF 页数（用 PDFBox 直接读，不从 Tika 的元数据里拿）
     *
     * Tika 的 {@code xmpTPg:NPages} 只在部分生成器写入了时才有，
     * 而扫描件判定必须依赖页数，拿不到就会把扫描件当「正常文档但内容少」放过。
     */
    private int countPdfPages(byte[] content) {
        try (PDDocument doc = Loader.loadPDF(content)) {
            return doc.getNumberOfPages();
        } catch (Exception e) {
            // 页数读不出来不算致命：解析失败的文档后面自然会因为正文为空而失败，
            // 这里不要因为「数不清页数」丢掉一份本来能解析的 PDF
            log.warn("[countPdfPages][读取页数失败，按 0 处理 err({})]", e.getMessage());
            return 0;
        }
    }

    /** 按行粗提标题行（原样保留，不带 # 号） */
    private List<String> extractHeadingLines(String text) {
        List<String> headings = new ArrayList<>();
        if (StrUtil.isBlank(text)) {
            return headings;
        }
        for (String rawLine : text.split("\n")) {
            String line = rawLine.strip();
            if (line.isEmpty() || line.length() > 80) {
                // 80 字以上大概率是正文段落被误判，不是标题
                continue;
            }
            if (MD_HEADING.matcher(line).matches()) {
                headings.add(line.replaceAll("^#+\\s*", ""));
            } else if (NUM_HEADING.matcher(line).matches()) {
                headings.add(line);
            }
        }
        return headings;
    }

    private static String extension(String filename) {
        String name = StrUtil.nullToEmpty(filename).trim().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    private static String stripBom(String text) {
        return text != null && text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    private static String brief(String s) {
        if (s == null) {
            return "无";
        }
        return s.length() > 200 ? s.substring(0, 200) + "…" : s;
    }

    /**
     * 解析结果
     *
     * @param text         纯文本正文（可能含大量空行，切块时再规整）
     * @param pageCount    PDF 页数；docx/txt/md 为 0（没有「页」的概念）
     * @param charCount    去首尾空白后的字符数，扫描件判定与列表展示都用它
     * @param headingLines 粗提的标题行，供切块时定位章节（原顺序）
     */
    public record ParsedDoc(String text, int pageCount, int charCount, List<String> headingLines) {
    }
}
