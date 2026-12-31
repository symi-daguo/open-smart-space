/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.kb;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.saas.dal.typehandler.EncryptedStringTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * embedding 服务配置 DO（kb_embedding_config）
 *
 * 解决什么问题：向量化需要调外部 embedding 接口（DashScope 兼容模式），
 * 地址 / Key / 模型 / 维度这些是租户可改的，必须落库而不是写死在 yaml；
 * yaml 里的值只作为「没配置时的兜底默认」。
 *
 * 为什么不复用 agent_llm_config：
 *   那张表是对话模型用的，两处语义冲突：
 *   1) model 一改，kb_chunk 里已存的向量全部失效（不同模型向量空间不可比，
 *      混着算余弦相似度等于随机排序），而对话模型是随时可以换的；
 *   2) isDefault 在 agent_llm_config 里是「全局唯一默认」，
 *      塞一条 embedding 用途进去会和对话默认模型的唯一性打架。
 *   独立一张表、每租户唯一一行，换模型时能单独提示「需要重建索引」。
 *
 * 注意 enabled 用 Integer 不用 Boolean：列是 smallint，
 *   PG 强类型不做 Boolean → smallint 隐式转换，写库会直接报类型不匹配。
 */
@TableName(value = "kb_embedding_config", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class KbEmbeddingConfigDO extends BaseDO {

    /** 配置主键，雪花 ID（PG 无自增序列，必须显式 ASSIGN_ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属租户；一个租户只能有一套配置（uk_kb_embedding_tenant） */
    private Long tenantId;

    /** 供应商标识，目前只实现 qwen（DashScope 的 OpenAI 兼容接口），留字段方便以后接别家 */
    private String provider;

    /** 接口基地址，形如 https://dashscope.aliyuncs.com/compatible-mode/v1（含 /v1） */
    private String baseUrl;

    /** API Key，AES-GCM 落库；接口返回时必须掩码 */
    @TableField(typeHandler = EncryptedStringTypeHandler.class)
    private String apiKey;

    /** 模型名，如 text-embedding-v4；换模型后存量向量不可比，必须提示重建索引 */
    private String model;

    /** 向量维度，必须与 kb_chunk.embedding 的 vector(1024) 完全一致，否则写库直接报维度不符 */
    private Integer dimensions;

    /** 单次请求最多提交几条文本；DashScope 的上限是 10，调大不会更快，只会整批失败 */
    private Integer batchSize;

    /** 是否启用：1 启用 0 停用。停用后上传文档会直接报「未配置 embedding 服务」 */
    private Integer enabled;

    /** 备注，例如「测试 Key 每月 100 万 token」。换 Key 时靠它区分环境 */
    private String remark;
}
