/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.saas.framework.kb.config.KbProperties;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文本切块器：一整个文档正文 → 若干带章节前缀的分块
 *
 * <h3>为什么是「三级递归」而不是定长滑窗</h3>
 * 定长滑窗（每 N 字切一刀再重叠）实现最简单，但会把「步骤 1」和「步骤 2」、
 * 甚至一张表格的左右两列切到不同块里，检索命中后给大模型的 context 是半句话。
 * 这里按「章节 → 段落 → 句子 → 逗号 → 硬切」逐级降级：
 * 只要上一级还能切出不超过 max-size 的片段，就绝不动用下一级。
 *
 * <h3>为什么只有「硬切」才加 overlap</h3>
 * 自然边界（标题/段落/句号）切出来的块本身语义完整，再加重叠等于
 * 同一段话被 embedding 两次、两块钱都进 context，白烧 token 还稀释注意力。
 * 只有硬切（连句号都没有的长表格行、base64 块）才需要 70 字重叠把断掉的上下文接回来。
 *
 * <h3>为什么把「文档名 &gt; H2 &gt; H3」拼在 embedding 输入前面</h3>
 * 成本为 0（只是多几十个字符），收益最大：中文手册里「重启服务」「检查网线」
 * 这类句子在「故障排查」「安装步骤」「变更流程」三章里几乎一模一样，
 * 纯正文向量会把它们混成一坨；带上章节前缀后，问「怎么排查离线」只会命中排查章。
 * 注意：前缀只进 embedding 输入（由 {@link #embeddingInput} 拼），
 * {@code content} 仍只存正文 —— 回答时给用户看正文，不能带一串「文档名 > …」。
 */
@Slf4j
@Component
public class KbTextSplitter {

    /** markdown 标题：{@code #}~{@code ######} */
    private static final Pattern MD_HEADING = Pattern.compile("^(#{1,6})\\s+(.+)$");

    /** 中文手册常见的编号标题：1 / 1.2 / 1.2.3 开头 */
    private static final Pattern NUM_HEADING = Pattern.compile("^(\\d+(?:\\.\\d+)*)[\\s、.．]+(\\S.*)$");

    @Resource
    private KbProperties kbProperties;

    /**
     * 切块
     *
     * @param text    文档正文
     * @param docName 文档名，用于拼章节前缀（可空，空则前缀从章节自身开始）
     * @return 分块列表，chunkIndex 从 0 连续编号；正文为空时返回空列表
     */
    public List<ChunkDraft> split(String text, String docName) {
        if (StrUtil.isBlank(text)) {
            return List.of();
        }
        int target = positive(kbProperties.getChunk().getTargetSize(), 450);
        int max = positive(kbProperties.getChunk().getMaxSize(), 800);
        int min = positive(kbProperties.getChunk().getMinSize(), 80);
        int overlap = Math.max(0, value(kbProperties.getChunk().getOverlap(), 70));
        // 防御：重叠不能接近块大小，否则硬切的推进步长趋近 0，直接死循环
        overlap = Math.min(overlap, max / 4);
        // 目标值不能超过硬上限，否则「按目标切」这一层永远不会触发
        target = Math.min(target, max);

        List<ChunkDraft> result = new ArrayList<>();
        for (Section section : splitSections(normalize(text))) {
            String headingPath = buildHeadingPath(docName, section.headingPath());
            for (String content : packSection(section.body(), target, max, min, overlap)) {
                result.add(new ChunkDraft(content, headingPath, content.length(), result.size()));
            }
        }
        return result;
    }

    /**
     * 送 embedding 的文本 = 章节前缀 + 换行 + 正文
     *
     * 用换行而不是空格分隔：向量模型对换行有明确的分段语义，
     * 空格会让「安装步骤」直接粘在正文第一个字上（"安装步骤本机安装…"）。
     */
    public static String embeddingInput(String headingPath, String content) {
        return StrUtil.isBlank(headingPath) ? content : headingPath + "\n" + content;
    }

    // ==================== 第一级：按标题切章节 ====================

    /**
     * 按标题行切章节，同时维护 6 级标题栈用于拼「H1 &gt; H2 &gt; H3」
     *
     * markdown 标题行不进正文（它已经在 headingPath 里）；
     * 编号标题行同时进正文（分不清是章节标题还是编号步骤，见 matchHeading）。
     * 「只有标题没有正文」的章节会被跳过，避免生成一堆只有一句标题的块。
     */
    private List<Section> splitSections(String text) {
        List<Section> sections = new ArrayList<>();
        String[] stack = new String[6];
        StringBuilder body = new StringBuilder();
        String currentPath = "";

        for (String rawLine : text.split("\n", -1)) {
            String line = rawLine.strip();
            Heading heading = matchHeading(line);
            if (heading != null) {
                addSection(sections, currentPath, body);
                stack[heading.level() - 1] = heading.title();
                for (int i = heading.level(); i < stack.length; i++) {
                    stack[i] = null;
                }
                currentPath = joinStack(stack);
                // 编号标题可能是「1 打开电源」这种正文步骤，保留在正文里（否则会丢内容）
                if (heading.keepInBody()) {
                    body.append(rawLine).append('\n');
                }
            } else {
                body.append(rawLine).append('\n');
            }
        }
        addSection(sections, currentPath, body);
        return sections;
    }

    private void addSection(List<Section> sections, String path, StringBuilder body) {
        String text = body.toString().strip();
        body.setLength(0);
        if (!text.isEmpty()) {
            sections.add(new Section(path, text));
        }
    }

    private static Heading matchHeading(String line) {
        if (line.isEmpty() || line.length() > 80) {
            return null;
        }
        Matcher md = MD_HEADING.matcher(line);
        if (md.matches()) {
            // markdown 标题是「结构标记」，正文里删掉（它已经进了 headingPath）
            return new Heading(Math.min(md.group(1).length(), 6), md.group(2).strip(), false);
        }
        Matcher num = NUM_HEADING.matcher(line);
        if (num.matches()) {
            String[] segments = num.group(1).split("\\.");
            // 单级编号（1 / 2 / 3）在中文手册里绝大多数是「编号步骤」而不是章节标题：
            // 当成标题会把它设成 1 级 → 清空整个标题栈 → 真正的章节「3.2 安装步骤」被挤掉。
            // 所以只认多级编号（1.2 / 3.3.1），单级的留给正文。
            if (segments.length < 2) {
                return null;
            }
            // 带句读或过长的一定是正文（"1.2 检查是否正常。然后重启"），不是标题
            if (line.length() > 60 || containsSentencePunctuation(line)) {
                return null;
            }
            // keepInBody=true：编号行同时进正文，避免「整节只有编号行」被当成空节丢弃
            return new Heading(Math.min(segments.length, 6), line, true);
        }
        return null;
    }

    /** 句读符号：标题不会以「。」「，」结尾，出现即判定为正文（顿号「、」不算，可能出现在标题里） */
    private static boolean containsSentencePunctuation(String line) {
        return line.indexOf('。') >= 0 || line.indexOf('！') >= 0 || line.indexOf('？') >= 0
                || line.indexOf('；') >= 0 || line.indexOf('，') >= 0;
    }

    private static String joinStack(String[] stack) {
        StringBuilder sb = new StringBuilder();
        for (String h : stack) {
            if (StrUtil.isNotBlank(h)) {
                if (sb.length() > 0) {
                    sb.append(" > ");
                }
                sb.append(h);
            }
        }
        return sb.toString();
    }

    /**
     * 拼「文档名 &gt; 章 &gt; 节」
     *
     * 会去掉与文档名重复的第一级标题：产品手册里 H1 往往就是书名，
     * 不去掉会得到「产品手册.pdf &gt; 产品手册 &gt; 3.2 安装步骤」这种双重出现，
     * 白白拉长 embedding 输入，检索结果里的来源标注也很难看。
     */
    private static String buildHeadingPath(String docName, String sectionPath) {
        String path = StrUtil.nullToEmpty(sectionPath).strip();
        if (StrUtil.isBlank(docName)) {
            return path;
        }
        String base = stripExtension(docName.strip());
        if (path.equals(base)) {
            path = "";
        } else if (path.startsWith(base + " > ")) {
            path = path.substring(base.length() + 3);
        }
        return path.isEmpty() ? docName.strip() : docName.strip() + " > " + path;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    // ==================== 第二~四级：章节内切块 ====================

    /**
     * 一个章节内的正文 → 若干块正文
     *
     * 先按空行拆段落；段落超 max-size 才降级到句子/逗号/硬切（{@link #packParagraph}）。
     * 然后按 target-size 贪心聚合，最后做「孤儿片」合并。
     */
    private List<String> packSection(String body, int target, int max, int min, int overlap) {
        List<String> units = new ArrayList<>();
        for (String paragraph : body.split("\n{2,}")) {
            String p = paragraph.strip();
            if (p.isEmpty()) {
                continue;
            }
            units.addAll(packParagraph(p, max, overlap));
        }

        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String unit : units) {
            if (current.length() > 0 && current.length() + unit.length() > target) {
                flush(chunks, current, min);
            }
            if (current.length() > 0) {
                current.append('\n');
            }
            current.append(unit);
            if (current.length() >= target) {
                flush(chunks, current, min);
            }
        }
        flush(chunks, current, min);
        return chunks;
    }

    /**
     * 落一块；不足 min-size 时并入前一块
     *
     * 为什么并入而不是保留：80 字以下基本是「是的。」「见上图。」这种过渡句，
     * 单独成块后检索命中它 → context 里只有一句话，模型回答不出任何东西，
     * 还占掉 topK 的一个名额。
     */
    private void flush(List<String> chunks, StringBuilder current, int min) {
        String text = current.toString().strip();
        current.setLength(0);
        if (text.isEmpty()) {
            return;
        }
        if (text.length() < min && !chunks.isEmpty()) {
            int last = chunks.size() - 1;
            chunks.set(last, chunks.get(last) + "\n" + text);
            return;
        }
        chunks.add(text);
    }

    /**
     * 超长段落降级切分：句子 → 逗号 → 硬切
     *
     * 只在段落本身超过 max-size 时调用；返回的每段都不超过 max-size。
     */
    private List<String> packParagraph(String paragraph, int max, int overlap) {
        if (paragraph.length() <= max) {
            return List.of(paragraph);
        }
        List<String> units = new ArrayList<>();
        for (String sentence : splitKeepDelimiters(paragraph, "。！？；\n")) {
            if (sentence.length() <= max) {
                units.add(sentence);
                continue;
            }
            for (String clause : splitKeepDelimiters(sentence, "，,")) {
                if (clause.length() <= max) {
                    units.add(clause);
                } else {
                    units.addAll(hardSplit(clause, max, overlap));
                }
            }
        }
        return greedyMerge(units, max);
    }

    /** 把若干短片段贪心合并到不超过 max-size（硬切出来的整块 max-size 不会被再合并，重叠得以保留） */
    private List<String> greedyMerge(List<String> units, int max) {
        List<String> packed = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        for (String unit : units) {
            String t = unit.strip();
            if (t.isEmpty()) {
                continue;
            }
            if (sb.length() > 0 && sb.length() + t.length() > max) {
                packed.add(sb.toString());
                sb.setLength(0);
            }
            sb.append(t);
        }
        if (sb.length() > 0) {
            packed.add(sb.toString());
        }
        return packed;
    }

    /**
     * 按分隔符切分，分隔符留在前一段末尾
     *
     * 句号留在前一段是刻意的：接下来要拿去 embedding，「步骤 1 是什么。」比
     * 「步骤 1 是什么」更容易和问句对上；丢标点还会让相邻片段粘成一句话。
     */
    private static List<String> splitKeepDelimiters(String text, String delimiters) {
        List<String> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            if (delimiters.indexOf(text.charAt(i)) >= 0) {
                out.add(text.substring(start, i + 1));
                start = i + 1;
            }
        }
        if (start < text.length()) {
            out.add(text.substring(start));
        }
        return out;
    }

    /** 最后手段：按固定长度硬切，相邻片之间留 overlap 个字符把断掉的上下文接回来 */
    private static List<String> hardSplit(String text, int max, int overlap) {
        List<String> out = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + max, text.length());
            out.add(text.substring(start, end));
            if (end >= text.length()) {
                break;
            }
            // 步长至少 1，保证一定推进（overlap 已在入口被限制到 max/4）
            start = Math.max(end - overlap, start + 1);
        }
        return out;
    }

    // ==================== 工具 ====================

    /** 统一换行、去不间断空格、把 3 个以上连续空行压成一个（PDF 抽出的大段空行会浪费块预算） */
    private static String normalize(String text) {
        String t = text.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ');
        t = t.replaceAll("\n{3,}", "\n\n");
        return t.strip();
    }

    private static int positive(Integer value, int defaultValue) {
        return value == null || value <= 0 ? defaultValue : value;
    }

    private static int value(Integer value, int defaultValue) {
        return value == null ? defaultValue : value;
    }

    /** 一个章节：标题链 + 正文 */
    private record Section(String headingPath, String body) {
    }

    /**
     * @param level      标题层级 1~6
     * @param title      标题文本，用于拼 headingPath
     * @param keepInBody 标题行是否还要留在正文里（编号标题可能是正文步骤，见 matchHeading）
     */
    private record Heading(int level, String title, boolean keepInBody) {
    }

    /**
     * 一个待入库的分块
     *
     * @param content     块正文（不含章节前缀，直接进大模型 context）
     * @param headingPath 「文档名 &gt; 章 &gt; 节」，进 kb_chunk.heading_path，也是 embedding 前缀
     * @param charCount   正文字符数
     * @param chunkIndex  文档内序号，从 0 开始（扩相邻片靠它）
     */
    public record ChunkDraft(String content, String headingPath, int charCount, int chunkIndex) {
    }
}
