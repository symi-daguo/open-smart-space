/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.kb;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 知识库文档 DO（kb_document）
 *
 * 解决什么问题：内置知识库要把「上传的原始文件」和它的处理进度落库，
 * 这样列表页能看到「解析中 / 就绪 / 失败」，失败还能看到具体原因。
 * 正文与向量不放这张表（在 kb_chunk），所以「重建索引」只动分块不动文件记录。
 *
 * 为什么 tenantId 写在子类而不是继承 TenantBaseDO：
 *   本项目 tenant_id 一律由业务显式传入/显式过滤，几个跨租户的场景
 *   （平台侧后台、异步重建任务）需要能指定租户，继承 TenantBaseDO 会被
 *   租户插件强制改写 SQL，反而绕不开。字段名 tenant_id 与库表一致，
 *   mapper 里显式 eq 就能过滤，见 KbDocumentMapper。
 *
 * 注意 enabled / status 用 Integer 不用 Boolean：
 *   库里的列是 smallint，PG 是强类型，Boolean → smallint 没有隐式转换，
 *   insert 时会直接报 "column enabled is of type smallint but expression is of type boolean"。
 *   （与 JsonbTypeHandler 注释里说的「开关字段 Boolean → smallint」是同一个坑。）
 */
@TableName("kb_document")
@Data
@EqualsAndHashCode(callSuper = true)
public class KbDocumentDO extends BaseDO {

    /** 文档主键，雪花 ID（PG 无自增序列，必须显式 ASSIGN_ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属租户 */
    private Long tenantId;

    /** 归属品牌；为空表示全租户公共知识（不挂任何品牌时也能被检索到） */
    private Long brandId;

    /** 原文件名，列表展示与检索结果引用都用它 */
    private String name;

    /** 文件存储的相对地址，与项目内其它文件字段一致，不存绝对路径 */
    private String fileUrl;

    /** 文件类型：pdf / docx / txt / md，决定用哪个解析器 */
    private String fileType;

    /** 文件字节数，用于列表展示与上传体积提示 */
    private Long fileSize;

    /** PDF 页数；Word / txt / md 为空 */
    private Integer pageCount;

    /** 解析出的可读字符数，接近 0 时判定为扫描件 */
    private Integer charCount;

    /** 已生成的分块数，向量化完成后回写，列表上直接看出「有没有真的入库」 */
    private Integer chunkCount;

    /** 处理状态：0 待解析 1 解析中 2 向量化中 3 就绪 4 失败 5 扫描件不支持 */
    private Integer status;

    /** 失败原因（status=4/5 时填），直接展示给上传者，不要放堆栈 */
    private String errorMsg;

    /** 是否参与检索：1 启用 0 停用（停用不删数据，重建索引后可恢复） */
    private Integer enabled;
}
