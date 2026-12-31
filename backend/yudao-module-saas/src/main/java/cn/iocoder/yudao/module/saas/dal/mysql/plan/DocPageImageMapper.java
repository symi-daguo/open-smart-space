/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.DocPageImageDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 册子页型配图 Mapper
 *
 * <p>表很小（一个租户最多十个页型），所以直接 {@code selectList()} 全取再转 Map，
 * 不做单条查询 —— 一页册子要查九次的话反而更慢。
 */
@Mapper
public interface DocPageImageMapper extends BaseMapperX<DocPageImageDO> {
}
