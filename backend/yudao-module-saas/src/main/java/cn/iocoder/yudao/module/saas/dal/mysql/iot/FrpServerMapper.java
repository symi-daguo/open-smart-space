/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.FrpServerDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface FrpServerMapper extends BaseMapperX<FrpServerDO> {

    default PageResult<FrpServerDO> selectPage(FrpServerPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<FrpServerDO>()
                .likeIfPresent(FrpServerDO::getName, reqVO.getName())
                .eqIfPresent(FrpServerDO::getStatus, reqVO.getStatus())
                .orderByAsc(FrpServerDO::getId));
    }

    /** 全量列表：下拉选服务端、以及停用时判断「这个服务端上还有没有实例」 */
    default List<FrpServerDO> selectListAll() {
        return selectList(new LambdaQueryWrapperX<FrpServerDO>()
                .orderByAsc(FrpServerDO::getId));
    }

    /**
     * 按名称查重（唯一性最终由 uk_iot_frp_server_name 兜底）
     *
     * 用 selectList + LIMIT 1，不用 selectOne：MP 3.5.17 + PG 下 selectOne 拿多行会抛
     * "statement closed"。这是本仓库统一约定。
     */
    default FrpServerDO selectByName(String name) {
        List<FrpServerDO> list = selectList(new LambdaQueryWrapperX<FrpServerDO>()
                .eq(FrpServerDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

}
