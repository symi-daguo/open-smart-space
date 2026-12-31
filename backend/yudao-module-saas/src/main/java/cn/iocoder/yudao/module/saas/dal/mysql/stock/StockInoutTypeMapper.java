/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockInoutTypePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockInoutTypeDO;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.List;

@Mapper
public interface StockInoutTypeMapper extends BaseMapperX<StockInoutTypeDO> {

    default PageResult<StockInoutTypeDO> selectPage(StockInoutTypePageReqVO reqVO) {
        LambdaQueryWrapperX<StockInoutTypeDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(StockInoutTypeDO::getName,
                        StringUtils.hasText(reqVO.getName()) ? reqVO.getName().trim() : null)
                .likeIfPresent(StockInoutTypeDO::getCode,
                        StringUtils.hasText(reqVO.getCode()) ? reqVO.getCode().trim() : null)
                .eqIfPresent(StockInoutTypeDO::getDirection, reqVO.getDirection())
                .eqIfPresent(StockInoutTypeDO::getStatus, reqVO.getStatus());
        wrapper.orderByAsc(StockInoutTypeDO::getSort).orderByAsc(StockInoutTypeDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 启用中的类型，供单据表单下拉使用 */
    default List<StockInoutTypeDO> selectListEnabled() {
        return selectList(new LambdaQueryWrapperX<StockInoutTypeDO>()
                .eq(StockInoutTypeDO::getStatus, 0)
                .orderByAsc(StockInoutTypeDO::getSort)
                .orderByAsc(StockInoutTypeDO::getId));
    }

    /**
     * 按编码查一行
     *
     * 不用 selectOne(wrapper)：MP 3.5.17 的 selectOne 在 PG 下会偶发
     * "这个 statement 已经被关闭"，全项目统一改成 selectList + LIMIT 1。
     */
    default StockInoutTypeDO selectByCode(String code) {
        LambdaQueryWrapperX<StockInoutTypeDO> wrapper = new LambdaQueryWrapperX<StockInoutTypeDO>()
                .eq(StockInoutTypeDO::getCode, code)
                .last("LIMIT 1");
        List<StockInoutTypeDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 按名称查一行，用于重名校验 */
    default StockInoutTypeDO selectByName(String name) {
        LambdaQueryWrapperX<StockInoutTypeDO> wrapper = new LambdaQueryWrapperX<StockInoutTypeDO>()
                .eq(StockInoutTypeDO::getName, name)
                .last("LIMIT 1");
        List<StockInoutTypeDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

}
