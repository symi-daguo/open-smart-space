/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.kb;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbEmbeddingConfigDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * embedding 服务配置 Mapper
 *
 * 解决什么问题：向量化前要先拿到「用哪个地址、哪个 Key、哪个模型、多少维」，
 * 这些是每租户一行的可变配置。索引 uk_kb_embedding_tenant 保证了一个租户只有一行，
 * 所以查询恒定是「按租户取一条」。
 *
 * 为什么不用 selectOne：MyBatis-Plus 3.5.17 的 selectOne 走 selectCursor，
 * PG 下偶发 "这个 statement 已经被关闭"（与 StockBalanceMapper 里踩过的坑同一个）。
 * 这里统一 selectList + LIMIT 1。
 *
 * 为什么取不到时返回 null 而不是抛异常：
 * 「没配 embedding」是正常场景（新租户刚开通），由 Service 决定是回退到
 * yaml 里的默认配置、还是直接抛 KB_EMBEDDING_NOT_CONFIGURED 提示去设置页填。
 */
@Mapper
public interface KbEmbeddingConfigMapper extends BaseMapperX<KbEmbeddingConfigDO> {

    /**
     * 取当前租户的 embedding 配置（可能为 null）
     *
     * 不过滤 enabled：停用的配置也要能被设置页读出来（否则页面打开是空的，
     * 用户以为配置丢了）；「能不能用」交给调用方按 enabled 判断。
     */
    default KbEmbeddingConfigDO selectByTenantId(Long tenantId) {
        List<KbEmbeddingConfigDO> list = selectList(new LambdaQueryWrapperX<KbEmbeddingConfigDO>()
                .eq(KbEmbeddingConfigDO::getTenantId, tenantId)
                .orderByDesc(KbEmbeddingConfigDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
