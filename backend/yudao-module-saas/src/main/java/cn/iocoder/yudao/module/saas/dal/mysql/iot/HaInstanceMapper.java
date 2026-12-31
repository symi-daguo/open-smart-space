/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstancePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface HaInstanceMapper extends BaseMapperX<HaInstanceDO> {

    default PageResult<HaInstanceDO> selectPage(HaInstancePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<HaInstanceDO>()
                // 实例级授权过滤；集合为 null 表示不限制
                .inIfPresent(HaInstanceDO::getId, reqVO.getVisibleIds())
                .likeIfPresent(HaInstanceDO::getName, reqVO.getName())
                .eqIfPresent(HaInstanceDO::getStatus, reqVO.getStatus())
                .orderByAsc(HaInstanceDO::getId));
    }

    /**
     * 按名称查重（同租户内唯一由 uk_iot_instance_name 兜底，这里只是提前给友好提示）
     *
     * 必须 selectList + LIMIT 1，不能用 selectOne：
     * MP 3.5.17 + PG 下 selectOne 拿多行会抛 "statement closed"，单行也可能踩到。
     */
    default HaInstanceDO selectByName(String name) {
        List<HaInstanceDO> list = selectList(new LambdaQueryWrapperX<HaInstanceDO>()
                .eq(HaInstanceDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 全部实例，健康检查与设备表单下拉用 */
    default List<HaInstanceDO> selectListAll() {
        return selectList(new LambdaQueryWrapperX<HaInstanceDO>()
                .orderByAsc(HaInstanceDO::getId));
    }

    /**
     * 统计实例下挂了多少台设备（iot_device.instance_id）
     *
     * 不依赖 iot 设备模块的 DO/Mapper —— 那边是并行开发的另一个包，
     * 互相 import 会形成环形依赖；这里一条原生 SQL 最省事，
     * 租户条件由 TenantLineInnerInterceptor 自动补上。
     */
    @Select("SELECT COUNT(*) FROM iot_device WHERE instance_id = #{instanceId} AND deleted = 0")
    Long selectDeviceCountByInstanceId(@Param("instanceId") Long instanceId);

}
