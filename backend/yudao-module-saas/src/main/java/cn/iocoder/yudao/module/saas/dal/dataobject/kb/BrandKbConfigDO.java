/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.kb;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.dal.typehandler.EncryptedStringTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 品牌知识库配置 DO（brand_kb_config）
 *
 * 只存「怎么连」，不存知识内容本身。知识库引擎（WeKnora）由品牌方自行部署：
 * 官方要求 4 核 8G 起步、docreader 里还带 LibreOffice 和 Playwright，
 * 塞进主项目会直接把内存吃掉一大块，与「不给主项目加太多内存」冲突。
 *
 * api_key 由 {@link EncryptedStringTypeHandler} 以 AES-256-GCM 落库，接口只返回掩码。
 * 密钥取 SAAS_SECRET_KEY / HA_TOKEN_KEY（缺失时回退 mybatis-plus.encryptor.password），
 * 存量明文无需先迁移也能读（解密时无 enc:v1: 前缀即按明文返回）。
 */
@TableName(value = "brand_kb_config", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class BrandKbConfigDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 关联 brand；为空表示全品牌公共知识库 */
    private Long brandId;

    /** 配置名（同一品牌下不重复，可以配「产品库」「故障库」多条） */
    private String name;

    /**
     * 引擎类型：{@code weknora}（外部引擎，只转发） / {@code builtin}（本地 pgvector 建库检索）
     *
     * 为什么需要这个字段而不是「base_url 为空就走内置」这种隐式判定：
     *   隐式判定在「用户填了 base_url 但其实想用内置」时无法表达，
     *   而且以后接第三个引擎时会变成一堆 if/else 猜意图。显式一列最省事。
     *
     * 库里的列由 sql/kb-brand-provider.sql 添加，DEFAULT 'weknora' ——
     * 存量配置原本都是 WeKnora 转发，历史数据语义不变。
     * 注意：目前 SaveReqVO/RespVO 还没有透出该字段（等确认由谁补），
     *   所以新增配置时这里为 null，分发处按「非 builtin 即 WeKnora」处理，等价于旧行为。
     */
    private String provider;

    /** WeKnora 服务地址，如 https://kb.example.com:8080 */
    private String baseUrl;

    /** WeKnora API Key（X-API-Key），AES-GCM 落库；接口返回时掩码 */
    @TableField(typeHandler = EncryptedStringTypeHandler.class)
    private String apiKey;

    /** WeKnora 空间 ID（X-Tenant-ID），多品牌共用一套服务时用于隔离 */
    private String weknoraTenantId;

    /** 限定可检索的知识库 ID，JSON 数组字符串；空表示该空间下全部 */
    private String knowledgeBaseIds;

    private Boolean enabled;

    private String remark;
}
