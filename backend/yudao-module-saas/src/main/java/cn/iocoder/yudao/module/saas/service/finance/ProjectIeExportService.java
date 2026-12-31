/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeRespVO;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 项目收支导出（CSV）
 *
 * <h3>为什么是 CSV 而不是 xlsx</h3>
 * 和客户导出保持一致：不引新依赖（POI / EasyExcel 都不在财务板块的依赖清单里），
 * 而这一页的用途就是「拿去给老板看 / 丢进 Excel 再透视」，CSV 双击就能开。
 *
 * <h3>三个必须做对的格式细节</h3>
 * <ol>
 *   <li><b>UTF-8 BOM</b>：没有 \uFEFF 时 Excel 会按 GBK 解释，中文列名全是乱码。</li>
 *   <li><b>filename* 而不是 filename</b>：`filename=项目收支_20261029.csv` 里的中文
 *       在部分浏览器/代理下会变成 `_____`。RFC 5987 的 `filename*=UTF-8''...`
 *       是唯一能保证中文文件名正确的方式，同时保留一个 ASCII 的 filename 兜住老浏览器。</li>
 *   <li><b>单元格转义</b>：项目名里常有逗号（"大锅小区 3-1801, 全屋智能"），
 *       不包引号会被 Excel 切成两列。</li>
 * </ol>
 */
@Service
@Slf4j
public class ProjectIeExportService {

    /**
     * 导出行数上限
     *
     * 5 万行同步导出已经是几秒钟的事；再往上应该走异步任务，
     * 而不是让一个 HTTP 连接和一条 PG 连接被占住几分钟。
     */
    private static final int MAX_EXPORT_ROWS = 50_000;

    /** 列与列表页一一对应（序号在最前，和页面上看到的一致） */
    private static final String[] HEADERS = {
            "序号", "项目名称", "客户名称", "联系电话", "业务员", "签约时间",
            "合同总金额", "业务回款", "未回款", "回款率"
    };

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Resource
    private ProjectIeService projectIeService;

    public void export(ProjectIePageReqVO reqVO, HttpServletResponse response) throws IOException {
        long start = System.currentTimeMillis();

        // 先把数据全部取到内存再开写：一旦往 response 写了字节，后面抛异常就来不及返回 JSON 错误，
        // 用户只会下载到一个只有表头的半截文件，还以为是「没数据」
        List<ProjectIeRespVO> rows = projectIeService.getProjectIeRowsForExport(reqVO, MAX_EXPORT_ROWS);
        if (rows == null) {
            rows = List.of();
        }

        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", contentDisposition());
        PrintWriter writer = response.getWriter();
        writer.write('\uFEFF');
        writeRow(writer, HEADERS);
        int index = 1;
        for (ProjectIeRespVO row : rows) {
            writeRow(writer, toRow(index++, row));
        }
        writer.flush();
        log.info("[export][导出项目收支 {} 行，耗时 {}ms，keyword={} ownerUserId={} 签约区间={}~{}]",
                rows.size(), System.currentTimeMillis() - start, reqVO.getKeyword(),
                reqVO.getOwnerUserId(), reqVO.getSignDateStart(), reqVO.getSignDateEnd());
    }

    /**
     * Content-Disposition：中文文件名用 RFC 5987 的 filename*
     *
     * 后面的 ASCII filename 是给不认 filename* 的老客户端兜底的，
     * 不能省 —— 只给 filename* 时，个别下载器会退化成用 URL 最后一段当文件名。
     */
    private static String contentDisposition() {
        String chinese = "项目收支_" + LocalDate.now().format(FILE_DATE) + ".csv";
        String ascii = "project-income-expense_" + LocalDate.now().format(FILE_DATE) + ".csv";
        String encoded = URLEncoder.encode(chinese, StandardCharsets.UTF_8)
                // URLEncoder 把空格编成 '+'，但在 filename* 里 '+' 是字面加号，必须换成 %20
                .replace("+", "%20");
        return "attachment; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }

    private String[] toRow(int index, ProjectIeRespVO row) {
        String[] cells = new String[HEADERS.length];
        cells[0] = String.valueOf(index);
        cells[1] = row.getProjectName();
        cells[2] = row.getCustomerName();
        cells[3] = row.getCustomerPhone();
        cells[4] = row.getOwnerUserName();
        cells[5] = row.getSignTime() == null ? "" : row.getSignTime().format(DATE_TIME);
        cells[6] = money(row.getContractAmount());
        cells[7] = money(row.getReceivedAmount());
        // 未回款 / 回款率为 null 表示「方案还没签约，没有合同额可比」，
        // 导出留空而不是写 0 或 -32000：表格里空着，人一看就知道是没数据
        cells[8] = row.getUnreceivedAmount() == null ? "" : money(row.getUnreceivedAmount());
        cells[9] = row.getReceiveRate() == null
                ? "" : row.getReceiveRate().setScale(1, RoundingMode.HALF_UP) + "%";
        return cells;
    }

    /** 金额写纯数字（不带 ¥ 和千分位）：带逗号的话 CSV 会把它切成两列，Excel 也无法求和 */
    private static String money(BigDecimal value) {
        if (value == null) {
            return "";
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private void writeRow(PrintWriter writer, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(csv(cells[i]));
        }
        writer.write('\n');
    }

    /**
     * RFC 4180 转义：字段里有逗号 / 双引号 / 换行 / 回车时整体包引号，内部引号加倍
     *
     * 首字符是空格也包引号：某些 Excel 版本会把前导空格吃掉，
     * 而项目名里的空格是数据的一部分，不该被导出侧擅自 trim。
     */
    private static String csv(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        boolean needQuote = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ',' || c == '"' || c == '\n' || c == '\r') {
                needQuote = true;
                break;
            }
        }
        if (!needQuote) {
            char head = value.charAt(0);
            needQuote = head == ' ' || head == '\t';
        }
        if (!needQuote) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
