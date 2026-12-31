/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PriceLevelPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PriceLevelDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PriceLevelMapper extends BaseMapperX<PriceLevelDO> {

    default PageResult<PriceLevelDO> selectPage(PriceLevelPageReqVO reqVO) {
        LambdaQueryWrapperX<PriceLevelDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(PriceLevelDO::getName, reqVO.getName())
                .likeIfPresent(PriceLevelDO::getCode, reqVO.getCode())
                .eqIfPresent(PriceLevelDO::getStatus, reqVO.getStatus());
        // 默认等级排最前，其余按 sort，最后按 id 保证顺序稳定
        wrapper.orderByDesc(PriceLevelDO::getIsDefault)
                .orderByAsc(PriceLevelDO::getSort)
                .orderByAsc(PriceLevelDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 下拉用：只取启用中的等级 */
    default List<PriceLevelDO> selectListEnabled() {
        return selectList(new LambdaQueryWrapperX<PriceLevelDO>()
                .eq(PriceLevelDO::getStatus, PriceLevelDO.STATUS_ENABLED)
                .orderByDesc(PriceLevelDO::getIsDefault)
                .orderByAsc(PriceLevelDO::getSort)
                .orderByAsc(PriceLevelDO::getId));
    }

    /** 全部等级（含停用），覆盖价维护页要连停用的一起列出来，否则历史覆盖价无从下手 */
    default List<PriceLevelDO> selectListAll() {
        return selectList(new LambdaQueryWrapperX<PriceLevelDO>()
                .orderByDesc(PriceLevelDO::getIsDefault)
                .orderByAsc(PriceLevelDO::getSort)
                .orderByAsc(PriceLevelDO::getId));
    }

    /**
     * 按编码查一行（租户内唯一校验用）
     *
     * 不用 selectOne(wrapper)：MP 3.5.17 下会走游标路径，在 PG 上偶发
     * "这个 statement 已经被关闭"，全项目统一 selectList + LIMIT 1。
     */
    default PriceLevelDO selectByCode(String code) {
        List<PriceLevelDO> list = selectList(new LambdaQueryWrapperX<PriceLevelDO>()
                .eq(PriceLevelDO::getCode, code)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    default PriceLevelDO selectByName(String name) {
        List<PriceLevelDO> list = selectList(new LambdaQueryWrapperX<PriceLevelDO>()
                .eq(PriceLevelDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 当前默认等级；库里最多一个（部分唯一索引），没有则返回 null */
    default PriceLevelDO selectDefault() {
        List<PriceLevelDO> list = selectList(new LambdaQueryWrapperX<PriceLevelDO>()
                .eq(PriceLevelDO::getIsDefault, Boolean.TRUE)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

}
