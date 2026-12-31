/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertRulePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertRuleDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface AlertRuleMapper extends BaseMapperX<AlertRuleDO> {

    default PageResult<AlertRuleDO> selectPage(AlertRulePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AlertRuleDO>()
                .likeIfPresent(AlertRuleDO::getName, reqVO.getName())
                .eqIfPresent(AlertRuleDO::getType, reqVO.getType())
                .eqIfPresent(AlertRuleDO::getEnabled, reqVO.getEnabled())
                .eqIfPresent(AlertRuleDO::getTargetId, reqVO.getTargetId())
                .orderByDesc(AlertRuleDO::getId));
    }

    /**
     * 按名称查一条（同租户内 name 有唯一索引，正常只会有一条）
     *
     * 用 selectList + LIMIT 1 而不是 selectOne：MP 3.5.17 + PG 下 selectOne
     * 会踩到 statement already closed，且脏数据多行时会直接抛异常。
     *
     * @param id 修改时传自己的编号，把自身排除掉
     */
    default AlertRuleDO selectByName(String name, Long id) {
        List<AlertRuleDO> list = selectList(new LambdaQueryWrapperX<AlertRuleDO>()
                .eq(AlertRuleDO::getName, name)
                .neIfPresent(AlertRuleDO::getId, id)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 扫描任务用：全部启用的规则（租户条件由拦截器补） */
    default List<AlertRuleDO> selectListEnabled() {
        return selectList(new LambdaQueryWrapperX<AlertRuleDO>()
                .eq(AlertRuleDO::getEnabled, true)
                .orderByAsc(AlertRuleDO::getId));
    }

}
