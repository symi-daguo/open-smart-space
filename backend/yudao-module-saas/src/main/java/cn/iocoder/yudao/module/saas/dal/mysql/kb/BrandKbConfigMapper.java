/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.kb;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.BrandKbConfigPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.BrandKbConfigDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface BrandKbConfigMapper extends BaseMapperX<BrandKbConfigDO> {

    default PageResult<BrandKbConfigDO> selectPage(BrandKbConfigPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<BrandKbConfigDO>()
                .likeIfPresent(BrandKbConfigDO::getName, reqVO.getName())
                .eqIfPresent(BrandKbConfigDO::getBrandId, reqVO.getBrandId())
                .eqIfPresent(BrandKbConfigDO::getEnabled, reqVO.getEnabled())
                .orderByDesc(BrandKbConfigDO::getId));
    }

    /**
     * 取可用的配置：优先该品牌的，其次公共的（brand_id 为空）。
     * 问答页要按品牌选库，所以这里一次取全，交给 Service 排优先级。
     */
    default List<BrandKbConfigDO> selectEnabledList(Long brandId) {
        return selectList(new LambdaQueryWrapperX<BrandKbConfigDO>()
                .eq(BrandKbConfigDO::getEnabled, Boolean.TRUE)
                .and(w -> w.eq(BrandKbConfigDO::getBrandId, brandId).or().isNull(BrandKbConfigDO::getBrandId))
                .orderByDesc(BrandKbConfigDO::getBrandId)
                .orderByAsc(BrandKbConfigDO::getId));
    }

    default BrandKbConfigDO selectByName(Long brandId, String name) {
        return selectOne(new LambdaQueryWrapperX<BrandKbConfigDO>()
                .eq(BrandKbConfigDO::getBrandId, brandId)
                .eq(BrandKbConfigDO::getName, name)
                .last("LIMIT 1"));
    }
}
