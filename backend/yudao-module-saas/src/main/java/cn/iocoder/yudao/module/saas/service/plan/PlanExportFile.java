/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

/**
 * 导出结果：文件名 + MIME + 正文（纯文本，CSV 已带 BOM）
 *
 * 为什么不直接往 HttpServletResponse 里写：
 *   「先写完再失败」是导出接口最常见的事故 —— 响应头已经发出去了，业务异常只能变成
 *   一个下载到一半的乱码文件，用户以为是浏览器问题。让 Service 只产出内存里的文本，
 *   由 Controller 在<b>全部成功之后</b>才设头写流，失败就还能正常返回 JSON 错误。
 *
 * 现场文档的量级是几百到几千行（一个方案 80~200 个点位），
 * 全量驻留内存没有问题；真要导几十万行，那是另一个异步任务，不该在这里兜。
 */
public class PlanExportFile {

    private final String fileName;
    private final String contentType;
    private final String content;

    public PlanExportFile(String fileName, String contentType, String content) {
        this.fileName = fileName;
        this.contentType = contentType;
        this.content = content;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public String getContent() {
        return content;
    }

    /** CSV 的 MIME：带 charset，浏览器才不会用 GBK 猜 */
    public static final String CSV_CONTENT_TYPE = "text/csv;charset=UTF-8";
    public static final String JSON_CONTENT_TYPE = "application/json;charset=UTF-8";
    public static final String YAML_CONTENT_TYPE = "text/yaml;charset=UTF-8";

    /**
     * UTF-8 BOM
     *
     * 必须自己写：{@code setCharacterEncoding("UTF-8")} 只影响字节编码，不加 BOM，
     * Excel 双击打开中文全是乱码 —— 这是导出功能被投诉最多的一条。
     */
    public static final char BOM = '\uFEFF';
}
