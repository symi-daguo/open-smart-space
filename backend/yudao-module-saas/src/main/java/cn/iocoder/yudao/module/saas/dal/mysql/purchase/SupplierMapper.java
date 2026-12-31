/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.SupplierPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.SupplierDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface SupplierMapper extends BaseMapperX<SupplierDO> {

    default PageResult<SupplierDO> selectPage(SupplierPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SupplierDO>()
                .likeIfPresent(SupplierDO::getName, reqVO.getName())
                .likeIfPresent(SupplierDO::getContactName, reqVO.getContactName())
                .likeIfPresent(SupplierDO::getContactPhone, reqVO.getContactPhone())
                .eqIfPresent(SupplierDO::getStatus, reqVO.getStatus())
                // 合作中的排前面，同状态按最新录入排
                .orderByAsc(SupplierDO::getStatus)
                .orderByDesc(SupplierDO::getId));
    }

    /**
     * 按名称查（同租户内唯一性校验）
     *
     * 不用 selectOne(wrapper)：MP 3.5.17 的 selectOne 走 selectCursor，
     * 在 PG 上会偶发「这个 statement 已经被关闭」，统一改成 selectList + LIMIT 1。
     */
    default SupplierDO selectByName(String name) {
        List<SupplierDO> list = selectList(new LambdaQueryWrapperX<SupplierDO>()
                .eq(SupplierDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 下拉用：只取合作中的供应商 */
    default List<SupplierDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<SupplierDO>()
                .eqIfPresent(SupplierDO::getStatus, status)
                .orderByAsc(SupplierDO::getName));
    }
}
