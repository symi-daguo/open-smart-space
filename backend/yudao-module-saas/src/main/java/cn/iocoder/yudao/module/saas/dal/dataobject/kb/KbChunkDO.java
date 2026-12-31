/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.kb;

import cn.iocoder.yudao.module.saas.dal.typehandler.PgVectorTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.apache.ibatis.type.JdbcType;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 知识库分块 DO（kb_chunk）
 *
 * 解决什么问题：一份 PDF 切成几十上百个块，每块带一条 1024 维向量，
 * 检索时按余弦距离取 topK。块正文是唯一送进大模型 context 的东西。
 *
 * 为什么不继承 BaseDO（本模块里唯一一个不继承的 DO，理由见下）：
 *   1) 这张表没有 deleted 列 —— 重建索引是按 doc_id 物理删除后重插。
 *      继承了 BaseDO，MyBatis-Plus 会给每条 select 拼 "deleted = 0"，
 *      而列不存在 → 运行期直接报 column kb_chunk.deleted does not exist；
 *   2) 逻辑删除会把死向量留在 HNSW 索引里，随着反复重建，召回率被历史数据稀释；
 *   3) 没有 creator/updater/update_time 的业务含义（一条块要么有要么没有，
 *      不存在「谁改过」），审计字段只会让几百上千万行多占空间。
 *   create_time 保留，靠库默认值 now() 填，Java 侧只读不写。
 *
 * 为什么 embedding 用 float[] 而不是 String：
 *   写库时由 PgVectorTypeHandler 序列化成 '[0.1,0.2,...]' 并绑定成 unknown 类型，
 *   用 String 会让「序列化字符串」和「真实向量」在类型上混在一起，
 *   Service 里一旦手滑把 column 当字符串拼进 SQL 就出脏数据。float[] 从类型上就挡住了。
 *   读回恒为 null（handler 的 getNullableResult 全部返回 null），
 *   因为全方案只写不读 —— 向量只用于库内 <=> 计算，不需要进 JVM。
 */
@TableName(value = "kb_chunk", autoResultMap = true)
@Data
public class KbChunkDO implements Serializable {

    /** 分块主键，雪花 ID（PG 无自增序列，必须显式 ASSIGN_ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属租户，与所属文档一致；检索时用来限定范围，避免跨租户召回 */
    private Long tenantId;

    /** 所属品牌，从文档冗余下来，检索时免 JOIN kb_document */
    private Long brandId;

    /** 所属文档 kb_document.id；重建索引时按它整批物理删除 */
    private Long docId;

    /** 文档内序号，从 0 开始；取相邻块（前后各扩 1 片）靠它定位 */
    private Integer chunkIndex;

    /** 块正文，直接进大模型 context 的内容 */
    private String content;

    /** 所在标题链，如「第3章 > 3.2 安装步骤」，给检索结果附来源、也给切块时保留上下文 */
    private String headingPath;

    /** 块字符数，切块参数调优与「块是否被切太碎」排查用 */
    private Integer charCount;

    /**
     * 1024 维向量。
     *
     * 必须同时给 typeHandler + jdbcType：MyBatis 的 BaseTypeHandler 在参数为 null 时
     * 要求 jdbcType 非空，否则抛 "JDBC requires that the JdbcType must be specified"；
     * 而重建索引时确实可能先插块、后补向量（异步批量），null 是正常路径。
     */
    @TableField(value = "embedding", typeHandler = PgVectorTypeHandler.class, jdbcType = JdbcType.OTHER)
    private float[] embedding;

    /** 建块时间，由库默认值 now() 填；不参与业务逻辑，排障时看处理耗时 */
    private LocalDateTime createTime;
}
