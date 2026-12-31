/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 知识库文档 Response VO")
@Data
public class KbDocumentRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "归属品牌；空表示全租户公共")
    private Long brandId;

    @Schema(description = "文档名（默认原文件名）")
    private String name;

    @Schema(description = "文件存储地址（相对路径）")
    private String fileUrl;

    @Schema(description = "文件类型：pdf / docx / doc / txt / md")
    private String fileType;

    @Schema(description = "文件字节数")
    private Long fileSize;

    @Schema(description = "PDF 页数；Word/txt/md 为空")
    private Integer pageCount;

    @Schema(description = "解析出的可读字符数")
    private Integer charCount;

    @Schema(description = "已生成分块数；0 且状态=3 说明建库没真跑完")
    private Integer chunkCount;

    @Schema(description = "处理状态：0待解析 1解析中 2向量化中 3就绪 4失败 5扫描件不支持")
    private Integer status;

    /**
     * 状态文案。
     *
     * 由后端算而不是前端映射：这套状态是后端状态机的产物，
     * 以后加一个状态（比如「排队中」）不该要求前端跟着发版；而且列表页文案要和
     * 失败提示（errorMsg）语气一致，两处分开维护迟早对不上。
     */
    @Schema(description = "状态文案，直接展示")
    private String statusLabel;

    @Schema(description = "失败原因（status=4/5 时有值），直接展示给上传者")
    private String errorMsg;

    /** 接口层用 Boolean，库里是 smallint（1/0），转换在 Service 做 */
    @Schema(description = "是否参与检索")
    private Boolean enabled;

    @Schema(description = "上传时间")
    private LocalDateTime createTime;

    /**
     * 是否需要重建索引：当前租户 embedding 已就绪、文档状态为就绪（3）、
     * 且存在 embedding 为空的分块（此前按关键词模式建的库）时为 true。
     */
    @Schema(description = "是否需要重建索引（补写向量）")
    private Boolean needsRebuild;
}
