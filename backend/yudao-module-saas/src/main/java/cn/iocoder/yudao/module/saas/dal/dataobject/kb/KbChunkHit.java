/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.kb;

import lombok.Data;

/**
 * 向量检索命中的一条分块（只读投影，不是表实体）
 *
 * 解决什么问题：KbChunkMapper.knnSearch 只关心「哪几块最像 + 相似度多少」，
 * 不需要把 KbChunkDO 整个查出来（尤其是不需要向量列）。
 * 单独一个投影对象，SQL 里只 select 5 个列，避免把 1024 维向量拉回 JVM。
 *
 * 为什么带 chunkIndex：命中后要向前后各扩一片（neighbor-expand），
 * 扩片靠「docId + chunkIndex ± 1」定位；少这个字段就得再查一次 kb_chunk。
 *
 * 注意 score 是**余弦相似度**（1 - 余弦距离），越大越像，范围约 [-1, 1]，
 * 不是距离。阈值判断（saas.kb.retrieve.threshold）按相似度比较，别写反了。
 */
@Data
public class KbChunkHit {

    /** 命中分块的主键 kb_chunk.id */
    private Long id;

    /** 所属文档，用于回溯文件名与做扩片范围限定 */
    private Long docId;

    /** 块序号，扩相邻片用 */
    private Integer chunkIndex;

    /** 块正文，直接拼进大模型 context */
    private String content;

    /** 标题链，如「第3章 > 3.2 安装步骤」，用于在答案里标注出处 */
    private String headingPath;

    /** 块字符数，拼 context 时用来估算 token 预算 */
    private Integer charCount;

    /** 余弦相似度（1 - 余弦距离），越大越相关 */
    private Double score;
}
