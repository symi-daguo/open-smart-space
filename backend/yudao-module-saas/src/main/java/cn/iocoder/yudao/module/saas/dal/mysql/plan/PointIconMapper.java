/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PointIconPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PointIconDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 点位图图标 Mapper
 *
 * 所有查询都靠 MyBatis-Plus 的 wrapper 生成，不写原生 SQL ——
 * 这张表的每个查询都是等值 / 模糊条件，没有聚合，原生的唯一好处是不被拦截器改写，
 * 而这里恰恰**需要**拦截器补 tenant_id（图标是租户自建的）。
 */
@Mapper
public interface PointIconMapper extends BaseMapperX<PointIconDO> {

    default PageResult<PointIconDO> selectPage(PointIconPageReqVO reqVO) {
        LambdaQueryWrapperX<PointIconDO> wrapper = new LambdaQueryWrapperX<PointIconDO>()
                .likeIfPresent(PointIconDO::getName, reqVO.getName())
                .likeIfPresent(PointIconDO::getIconKey, reqVO.getIconKey())
                .eqIfPresent(PointIconDO::getPointType, reqVO.getPointType())
                .eqIfPresent(PointIconDO::getEnabled, reqVO.getEnabled());
        // 先按类型分组（1 灯 → 8 其他），再按人工排序 —— 与图标库页面的分组顺序一致
        wrapper.orderByAsc(PointIconDO::getPointType)
                .orderByAsc(PointIconDO::getSort)
                .orderByAsc(PointIconDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 按类型取全部启用图标（设计器面板用）
     *
     * pointType 为空表示「全部类型」：图标库页面和产品表单下拉都需要一次拿全。
     * 只取 enabled = true：停用的图标不该再被新方案引用。
     */
    default List<PointIconDO> selectEnabledList(Integer pointType) {
        LambdaQueryWrapperX<PointIconDO> wrapper = new LambdaQueryWrapperX<PointIconDO>()
                .eqIfPresent(PointIconDO::getPointType, pointType)
                .eq(PointIconDO::getEnabled, true);
        // orderByAsc 是父类方法、返回父类型，不挂在上面的链式赋值里
        wrapper.orderByAsc(PointIconDO::getPointType)
                .orderByAsc(PointIconDO::getSort)
                .orderByAsc(PointIconDO::getId);
        return selectList(wrapper);
    }

    /**
     * 按标识查（唯一性校验）
     *
     * 不用 selectOne(wrapper)：MP 3.5.17 的 selectOne 在 PG 上会走游标，
     * 拿到已关闭的 statement 报错（详见 ProductMapper.selectByBarcode 的注释）。
     * 这里用 selectList + LIMIT 1 避开同一个坑。
     */
    default PointIconDO selectByIconKey(String iconKey) {
        List<PointIconDO> list = selectList(new LambdaQueryWrapperX<PointIconDO>()
                .eq(PointIconDO::getIconKey, iconKey)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
