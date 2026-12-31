/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanAnalysisReportReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.service.contract.ContractPdfFont;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.EleContractErrorCode.PDF_RENDER_FAILED;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.REPORT_INVALID;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.REPORT_TOO_LARGE;

/**
 * 方案专业分析报告 PDF 生成（内存渲染，不落盘）。
 *
 * <p>字体统一走 {@link ContractPdfFont#load} 嵌入 NotoSansSC 子集，禁止用 Helvetica 写中文；
 * A4 竖版，多页自动分页，页脚带页码与品牌标识。
 */
@Slf4j
@Service
public class PlanAnalysisPdfService {

    /** 请求体序列化后上限：2MB */
    private static final long MAX_BODY_BYTES = 2L * 1024 * 1024;

    private static final float PAGE_W = PDRectangle.A4.getWidth();
    private static final float PAGE_H = PDRectangle.A4.getHeight();
    private static final float MARGIN = 40f;
    private static final float CONTENT_W = PAGE_W - MARGIN * 2;
    private static final float BOTTOM = 52f;
    private static final float TOP = 40f;

    private static final float TITLE_SIZE = 18f;
    private static final float SECTION_SIZE = 13f;
    private static final float BODY_SIZE = 9.5f;
    private static final float SMALL_SIZE = 8.5f;
    private static final float LINE_HEIGHT = 15f;
    private static final float ROW_PAD = 5f;

    @Resource
    private PlanMapper planMapper;

    /**
     * 生成报告 PDF 字节。
     *
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 校验失败 / 渲染失败
     */
    public byte[] generate(PlanAnalysisReportReqVO reqVO) {
        validate(reqVO);
        try (PDDocument doc = new PDDocument()) {
            PDType0Font font = ContractPdfFont.load(doc);
            PdfReport report = new PdfReport(doc, font);
            report.render(reqVO);
            return report.save();
        } catch (IOException e) {
            log.error("[generate][分析报告 PDF 渲染失败]", e);
            throw exception(PDF_RENDER_FAILED, "分析报告 PDF 渲染失败：" + e.getMessage());
        }
    }

    // ==================== 校验 ====================

    private void validate(PlanAnalysisReportReqVO reqVO) {
        if (reqVO == null) {
            throw exception(REPORT_INVALID);
        }
        // 体量守卫：序列化后超过 2MB 直接拒绝
        int bodyBytes = JsonUtils.toJsonString(reqVO).getBytes(StandardCharsets.UTF_8).length;
        if (bodyBytes > MAX_BODY_BYTES) {
            throw exception(REPORT_TOO_LARGE);
        }
        // planId 非空时校验方案存在
        if (reqVO.getPlanId() != null) {
            PlanDO plan = planMapper.selectById(reqVO.getPlanId());
            if (plan == null) {
                throw exception(PLAN_NOT_EXISTS);
            }
        }
        // 三段全空：没有任何可渲染的分析结果
        if (reqVO.getIlluminance() == null && reqVO.getWifi() == null && reqVO.getCircuits() == null) {
            throw exception(REPORT_INVALID);
        }
    }

    // ==================== PDF 排版引擎 ====================

    /**
     * 轻量排版引擎：顺序写文本 / 小节 / 表格，越界自动翻页。
     * 坐标原点在页面左下角（PDF 口径）。
     */
    private final class PdfReport {
        private final PDDocument doc;
        private final PDType0Font font;
        private final List<PDPage> pages = new ArrayList<>();
        private PDPage currentPage;
        private PDPageContentStream cs;
        private float y;

        private PdfReport(PDDocument doc, PDType0Font font) {
            this.doc = doc;
            this.font = font;
            newPage();
        }

        private void newPage() {
            closeStream();
            currentPage = new PDPage(PDRectangle.A4);
            doc.addPage(currentPage);
            pages.add(currentPage);
            y = PAGE_H - TOP;
            cs = openStream(currentPage);
        }

        private PDPageContentStream openStream(PDPage page) {
            try {
                return new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true);
            } catch (IOException e) {
                throw exception(PDF_RENDER_FAILED, "打开页面失败：" + e.getMessage());
            }
        }

        private void closeStream() {
            if (cs != null) {
                try {
                    cs.close();
                } catch (IOException e) {
                    log.warn("[closeStream][关闭内容流失败]", e);
                }
                cs = null;
            }
        }

        private byte[] save() throws IOException {
            closeStream();
            writeFooters();
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                doc.save(out);
                return out.toByteArray();
            }
        }

        // ---------- 基础写入 ----------

        private float width(String text, float size) {
            try {
                return font.getStringWidth(text) / 1000f * size;
            } catch (IOException e) {
                return 0;
            }
        }

        private List<String> wrap(String text, float size, float maxWidth) {
            List<String> lines = new ArrayList<>();
            StringBuilder cur = new StringBuilder();
            for (String token : tokenize(text)) {
                if (token.isBlank()) {
                    if (cur.length() > 0 && !cur.toString().endsWith(" ")) {
                        cur.append(" ");
                    }
                    continue;
                }
                String trial = cur + token;
                if (width(trial, size) <= maxWidth || cur.length() == 0) {
                    cur.append(token);
                } else {
                    lines.add(cur.toString().trim());
                    cur = new StringBuilder(token);
                }
            }
            if (cur.length() > 0) {
                lines.add(cur.toString().trim());
            }
            return lines.isEmpty() ? List.of("") : lines;
        }

        private List<String> tokenize(String text) {
            List<String> tokens = new ArrayList<>();
            StringBuilder latin = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (Character.isWhitespace(c)) {
                    flushLatin(latin, tokens);
                    tokens.add(" ");
                } else if (c >= 0x4e00 && c <= 0x9fff) {
                    flushLatin(latin, tokens);
                    tokens.add(String.valueOf(c));
                } else {
                    latin.append(c);
                }
            }
            flushLatin(latin, tokens);
            return tokens;
        }

        private void flushLatin(StringBuilder latin, List<String> tokens) {
            if (latin.length() > 0) {
                tokens.add(latin.toString());
                latin.setLength(0);
            }
        }

        private void ensureSpace(float needed) {
            if (y - needed < BOTTOM) {
                newPage();
            }
        }

        private void drawText(String text, float x, float baseline, float size, float r, float g, float b) {
            if (text == null || text.isEmpty()) {
                return;
            }
            try {
                cs.beginText();
                cs.setFont(font, size);
                cs.setNonStrokingColor(r, g, b);
                cs.newLineAtOffset(x, baseline);
                cs.showText(text);
                cs.endText();
            } catch (IOException e) {
                throw exception(PDF_RENDER_FAILED, "写入文本失败：" + e.getMessage());
            }
        }

        private void writeLine(String text, float size, float x, float indent) {
            List<String> lines = wrap(text, size, CONTENT_W - indent);
            for (String line : lines) {
                ensureSpace(LINE_HEIGHT);
                drawText(line, x + indent, y - size * 0.35f, size, 0, 0, 0);
                y -= LINE_HEIGHT;
            }
        }

        private void writeBody(String text) {
            writeLine(text, BODY_SIZE, MARGIN, 0);
            y -= 2f;
        }

        private void writeTitle(String text) {
            ensureSpace(LINE_HEIGHT * 2);
            drawText(text, MARGIN, y - TITLE_SIZE * 0.35f, TITLE_SIZE, 0, 0, 0);
            y -= LINE_HEIGHT + 4f;
        }

        private void writeSection(String text) {
            ensureSpace(LINE_HEIGHT * 2);
            y -= 4f;
            drawText(text, MARGIN, y - SECTION_SIZE * 0.35f, SECTION_SIZE, 0.05f, 0.05f, 0.05f);
            y -= LINE_HEIGHT;
            // 小节标题下划线
            try {
                cs.setStrokingColor(0.7f, 0.7f, 0.7f);
                cs.setLineWidth(0.6f);
                cs.moveTo(MARGIN, y + 4f);
                cs.lineTo(MARGIN + CONTENT_W, y + 4f);
                cs.stroke();
            } catch (IOException e) {
                throw exception(PDF_RENDER_FAILED, "画线失败：" + e.getMessage());
            }
            y -= 4f;
        }

        private void writeMeta(String label, String value) {
            String v = (value == null || value.isBlank()) ? "—" : value;
            writeLine(label + "：" + v, BODY_SIZE, MARGIN, 0);
        }

        // ---------- 表格 ----------

        private void drawTable(List<String> headers, List<List<String>> rows, float[] colWidths) {
            // 表头
            List<List<String>> headerCells = new ArrayList<>();
            for (String h : headers) {
                headerCells.add(wrap(h, SMALL_SIZE, colWidths[headerCells.size()] - ROW_PAD));
            }
            ensureSpace(rowHeight(headerCells, colWidths));
            drawRow(headerCells, colWidths, true);
            for (List<String> row : rows) {
                List<List<String>> cells = new ArrayList<>();
                for (int i = 0; i < row.size(); i++) {
                    cells.add(wrap(row.get(i), SMALL_SIZE, colWidths[i] - ROW_PAD));
                }
                float rowHeight = rowHeight(cells, colWidths);
                ensureSpace(rowHeight);
                drawRow(cells, colWidths, false);
            }
        }

        private float rowHeight(List<List<String>> cells, float[] colWidths) {
            int maxLines = 1;
            for (List<String> cell : cells) {
                maxLines = Math.max(maxLines, cell.size());
            }
            return maxLines * LINE_HEIGHT + ROW_PAD;
        }

        private void drawRow(List<List<String>> cells, float[] colWidths, boolean header) {
            float rowHeight = rowHeight(cells, colWidths);
            ensureSpace(rowHeight);
            float topY = y;
            try {
                if (header) {
                    cs.setNonStrokingColor(0.92f, 0.92f, 0.92f);
                    cs.addRect(MARGIN, topY - rowHeight, CONTENT_W, rowHeight);
                    cs.fill();
                }
                cs.setStrokingColor(0.8f, 0.8f, 0.8f);
                cs.setLineWidth(0.4f);
                cs.moveTo(MARGIN, topY);
                cs.lineTo(MARGIN + CONTENT_W, topY);
                cs.moveTo(MARGIN, topY - rowHeight);
                cs.lineTo(MARGIN + CONTENT_W, topY - rowHeight);
                cs.stroke();
                float x = MARGIN;
                for (int i = 0; i < cells.size(); i++) {
                    float cellW = colWidths[i];
                    List<String> lines = cells.get(i);
                    float baseline = topY - ROW_PAD - SMALL_SIZE * 0.35f;
                    for (String line : lines) {
                        drawText(line, x + ROW_PAD / 2f, baseline, SMALL_SIZE, 0, 0, 0);
                        baseline -= LINE_HEIGHT;
                    }
                    // 竖线
                    cs.moveTo(x, topY);
                    cs.lineTo(x, topY - rowHeight);
                    cs.stroke();
                    x += cellW;
                }
                cs.moveTo(x, topY);
                cs.lineTo(x, topY - rowHeight);
                cs.stroke();
            } catch (IOException e) {
                throw exception(PDF_RENDER_FAILED, "绘制表格失败：" + e.getMessage());
            }
            y -= rowHeight;
        }

        // ---------- 页脚 ----------

        private void writeFooters() throws IOException {
            int total = pages.size();
            for (int i = 0; i < total; i++) {
                PDPage page = pages.get(i);
                try (PDPageContentStream footer = new PDPageContentStream(
                        doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    footer.setFont(font, SMALL_SIZE);
                    footer.setNonStrokingColor(0.4f, 0.4f, 0.4f);
                    String brand = "open-smart-space 方案设计器";
                    String pageNo = "第 " + (i + 1) + " 页 / 共 " + total + " 页";
                    footer.beginText();
                    footer.newLineAtOffset(MARGIN, 24f);
                    footer.showText(brand);
                    footer.endText();
                    float pageNoWidth = font.getStringWidth(pageNo) / 1000f * SMALL_SIZE;
                    footer.beginText();
                    footer.newLineAtOffset(MARGIN + CONTENT_W - pageNoWidth, 24f);
                    footer.showText(pageNo);
                    footer.endText();
                }
            }
        }

        // ---------- 报告内容 ----------

        private void render(PlanAnalysisReportReqVO reqVO) {
            writeTitle("方案专业分析报告");
            writeMeta("方案名", reqVO.getPlanName());
            writeMeta("楼层", reqVO.getFloorplanName());
            writeMeta("生成时间", reqVO.getGeneratedAt());
            y -= 4f;

            writeSection("免责声明");
            writeBody("本报告为基于点光源模型 / ITU-R P.1238-12 对数距离模型 / 80% 降额规则的快速设计估算，"
                    + "不作为施工图审查、照度验收或无线覆盖验收依据；工程实施与验收请以现行规范、现场实测与专业软件复核为准。");

            renderIlluminance(reqVO.getIlluminance());
            renderWifi(reqVO.getWifi());
            renderCircuits(reqVO.getCircuits());
        }

        private void renderIlluminance(PlanAnalysisReportReqVO.Illuminance il) {
            writeSection("照度模拟（GB 50034-2013 参考值）");
            if (il == null) {
                writeBody("未运行照度模拟");
                return;
            }
            writeBody("面积 " + f1(il.getAreaSqm()) + " ㎡　平均照度 " + f1(il.getAvgLx()) + " lx　"
                    + "最小 " + f1(il.getMinLx()) + " lx　最大 " + f1(il.getMaxLx()) + " lx　"
                    + "均匀度 U0 " + f2(il.getU0()) + "　LPD " + f2(il.getLpd()) + " W/㎡　"
                    + "结论：" + (Boolean.TRUE.equals(il.getPass()) ? "达标" : "不达标"));
            if (il.getThresholdNote() != null && !il.getThresholdNote().isBlank()) {
                writeBody(il.getThresholdNote());
            }
            List<String> headers = List.of("房间", "类型", "面积(㎡)", "平均(lx)", "最小(lx)", "最大(lx)", "均匀度", "LPD", "标准", "结论");
            float[] colW = {58, 52, 50, 52, 48, 48, 46, 48, 62, 51};
            List<List<String>> rows = new ArrayList<>();
            if (il.getRooms() != null) {
                for (PlanAnalysisReportReqVO.RoomStat r : il.getRooms()) {
                    rows.add(List.of(
                            nz(r.getRoomName()), nz(r.getRoomTypeName()), f1(r.getAreaSqm()),
                            f1(r.getAvgLx()), f1(r.getMinLx()), f1(r.getMaxLx()),
                            f2(r.getU0()), f2(r.getLpd()), standardCell(r),
                            Boolean.TRUE.equals(r.getPass()) ? "达标" : "不达标"));
                }
            }
            drawTable(headers, rows, colW);
            if (il.getRooms() != null) {
                for (PlanAnalysisReportReqVO.RoomStat r : il.getRooms()) {
                    if (r.getIssues() != null) {
                        for (String issue : r.getIssues()) {
                            writeLine("· " + nz(r.getRoomName()) + "：" + nz(issue), SMALL_SIZE, MARGIN, 10);
                        }
                    }
                }
            }
        }

        private void renderWifi(PlanAnalysisReportReqVO.Wifi wifi) {
            writeSection("WiFi 覆盖率分析（ITU-R P.1238-12）");
            if (wifi == null) {
                writeBody("未运行 WiFi 热力图");
                return;
            }
            writeBody("面积 " + f1(wifi.getAreaSqm()) + " ㎡　平均 " + f1(wifi.getAvgDbm()) + " dBm　"
                    + "最弱 " + f1(wifi.getMinDbm()) + " dBm　最强 " + f1(wifi.getMaxDbm()) + " dBm　"
                    + "覆盖率 " + pct(wifi.getCoveragePct()) + "　良好占比 " + pct(wifi.getGoodPct()));
            writeBody("当前 AP " + nz(wifi.getCurrentApCount()) + " 台　建议 AP " + nz(wifi.getRecommendedApCount())
                    + " 台" + (wifi.getApSuggestionReason() == null ? "" : "　" + wifi.getApSuggestionReason()));
            if (wifi.getAps() != null && !wifi.getAps().isEmpty()) {
                List<String> headers = List.of("AP 名称", "频段", "当前信道", "建议信道", "发射功率(dBm)");
                float[] colW = {150, 70, 90, 90, 115};
                List<List<String>> rows = new ArrayList<>();
                for (PlanAnalysisReportReqVO.Ap ap : wifi.getAps()) {
                    rows.add(List.of(nz(ap.getName()), nz(ap.getBand()), nz(ap.getChannel()),
                            nz(ap.getRecommendedChannel()), f1(ap.getTxPowerDbm())));
                }
                drawTable(headers, rows, colW);
            }
            if (wifi.getRooms() != null && !wifi.getRooms().isEmpty()) {
                List<String> headers = List.of("房间", "面积(㎡)", "平均(dBm)", "最弱(dBm)", "覆盖率", "弱区");
                float[] colW = {140, 75, 85, 85, 85, 45};
                List<List<String>> rows = new ArrayList<>();
                for (PlanAnalysisReportReqVO.WifiRoom room : wifi.getRooms()) {
                    rows.add(List.of(nz(room.getRoomName()), f1(room.getAreaSqm()), f1(room.getAvgDbm()),
                            f1(room.getMinDbm()), pct(room.getCoveragePct()), Boolean.TRUE.equals(room.getWeak()) ? "是" : "否"));
                }
                drawTable(headers, rows, colW);
            }
            if (wifi.getChannelLines() != null) {
                for (String line : wifi.getChannelLines()) {
                    writeLine("· 信道：" + nz(line), SMALL_SIZE, MARGIN, 10);
                }
            }
            if (wifi.getWeakRooms() != null) {
                for (String weak : wifi.getWeakRooms()) {
                    writeLine("· 弱区：" + nz(weak), SMALL_SIZE, MARGIN, 10);
                }
            }
        }

        private void renderCircuits(PlanAnalysisReportReqVO.Circuits circuits) {
            writeSection("自动回路规划（80% 降额）");
            if (circuits == null) {
                writeBody("未运行回路规划");
                return;
            }
            writeBody("总负载 " + w(circuits.getTotalLoadW()) + "　照明 " + w(circuits.getLightingLoadW())
                    + "　插座 " + w(circuits.getSocketLoadW()) + "　空调 " + w(circuits.getAcLoadW()));
            writeBody("回路数 " + nz(circuits.getCircuitCount()) + "　超载回路 " + nz(circuits.getOverloadedCount())
                    + " 条　降额 " + f2(circuits.getDerate()));
            List<String> headers = List.of("编号", "名称", "类型", "电流(A)", "负载(W)", "容量(W)", "使用率", "点位", "超载");
            float[] colW = {48, 110, 52, 48, 58, 58, 58, 42, 41};
            List<List<String>> rows = new ArrayList<>();
            if (circuits.getRows() != null) {
                for (PlanAnalysisReportReqVO.CircuitRow row : circuits.getRows()) {
                    rows.add(List.of(nz(row.getCode()), nz(row.getName()), nz(row.getTypeName()),
                            nz(row.getBreakerA()), w(row.getLoadW()), w(row.getCapacityW()),
                            pct(row.getUsagePct()), nz(row.getPointCount()), Boolean.TRUE.equals(row.getOverloaded()) ? "是" : "否"));
                }
            }
            drawTable(headers, rows, colW);
            if (circuits.getRows() != null) {
                for (PlanAnalysisReportReqVO.CircuitRow row : circuits.getRows()) {
                    if (row.getIssues() != null) {
                        for (String issue : row.getIssues()) {
                            writeLine("· " + nz(row.getCode()) + "：" + nz(issue), SMALL_SIZE, MARGIN, 10);
                        }
                    }
                }
            }
            if (circuits.getSkipped() != null) {
                for (String skip : circuits.getSkipped()) {
                    writeLine("· 跳过：" + nz(skip), SMALL_SIZE, MARGIN, 10);
                }
            }
        }
    }

    // ==================== 格式化工具 ====================

    /** 照度房间标准参考值单元格：优先标准照度 lx，其次标准均匀度 U0 */
    private static String standardCell(PlanAnalysisReportReqVO.RoomStat r) {
        if (r.getStandardLx() != null) {
            return "≥" + f1(r.getStandardLx()) + " lx";
        }
        if (r.getStandardU0() != null) {
            return "U0≥" + f2(r.getStandardU0());
        }
        return "—";
    }

    private static String f1(Double v) {
        return v == null ? "—" : String.format(Locale.ROOT, "%.1f", v);
    }

    private static String f2(Double v) {
        return v == null ? "—" : String.format(Locale.ROOT, "%.2f", v);
    }

    private static String pct(Double v) {
        return v == null ? "—" : String.format(Locale.ROOT, "%.1f%%", v);
    }

    private static String w(Double v) {
        return v == null ? "—" : String.format(Locale.ROOT, "%.1f W", v);
    }

    private static String nz(Number v) {
        return v == null ? "—" : String.valueOf(v);
    }

    private static String nz(String v) {
        return v == null || v.isBlank() ? "—" : v;
    }
}
