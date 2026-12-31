/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.InstanceGrantDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 实例授权 Mapper
 *
 * 租户条件由 TenantLineInnerInterceptor 自动追加，这里不手写 tenant_id。
 *
 * 所有「可能拿多行」的查询都走 selectList + LIMIT 1，不用 selectOne：
 * MP 3.5.17 + PG 下 selectOne 拿多行会抛 "statement closed"，
 * 单行也可能踩到（uk_iot_grant_instance_user 只保证没删的行唯一）。
 */
@Mapper
public interface InstanceGrantMapper extends BaseMapperX<InstanceGrantDO> {

    default PageResult<InstanceGrantDO> selectPage(GrantPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<InstanceGrantDO>()
                .eqIfPresent(InstanceGrantDO::getInstanceId, reqVO.getInstanceId())
                .eqIfPresent(InstanceGrantDO::getUserId, reqVO.getUserId())
                .eqIfPresent(InstanceGrantDO::getGrantLevel, reqVO.getGrantLevel())
                .orderByDesc(InstanceGrantDO::getId));
    }

    /**
     * 某实例下的全部授权（含已过期）—— 授权管理页要能看到「这条已经过期了」，
     * 过期行不能像逻辑删除那样直接消失，否则管理员会以为授权没生效。
     */
    default List<InstanceGrantDO> selectListByInstanceId(Long instanceId) {
        return selectList(new LambdaQueryWrapperX<InstanceGrantDO>()
                .eq(InstanceGrantDO::getInstanceId, instanceId)
                .orderByDesc(InstanceGrantDO::getId));
    }

    /** 某账号的全部授权（含已过期），「我的实例」页用 */
    default List<InstanceGrantDO> selectListByUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<InstanceGrantDO>()
                .eq(InstanceGrantDO::getUserId, userId)
                .orderByDesc(InstanceGrantDO::getId));
    }

    /** 唯一性判断用：(instance, user) 的有效行（不看是否过期，过期行也要占用唯一键） */
    default InstanceGrantDO selectByInstanceIdAndUserId(Long instanceId, Long userId) {
        List<InstanceGrantDO> list = selectList(new LambdaQueryWrapperX<InstanceGrantDO>()
                .eq(InstanceGrantDO::getInstanceId, instanceId)
                .eq(InstanceGrantDO::getUserId, userId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 某账号**未过期**的授权，权限计算的唯一入口。
     *
     * 过期判断放 SQL 不放内存：授权行数随账号数线性增长，
     * 拉全量再过滤会让每次权限判断都带上一次全表扫描的风险。
     */
    default List<InstanceGrantDO> selectValidListByUserId(Long userId) {
        LambdaQueryWrapperX<InstanceGrantDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(InstanceGrantDO::getUserId, userId);
        wrapper.and(w -> w.isNull(InstanceGrantDO::getExpireTime)
                .or().gt(InstanceGrantDO::getExpireTime, LocalDateTime.now()));
        wrapper.orderByDesc(InstanceGrantDO::getId);
        return selectList(wrapper);
    }

    /** 某账号对某实例的**未过期**授权，判级别用 */
    default InstanceGrantDO selectValidByInstanceIdAndUserId(Long instanceId, Long userId) {
        LambdaQueryWrapperX<InstanceGrantDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(InstanceGrantDO::getInstanceId, instanceId);
        wrapper.eq(InstanceGrantDO::getUserId, userId);
        wrapper.and(w -> w.isNull(InstanceGrantDO::getExpireTime)
                .or().gt(InstanceGrantDO::getExpireTime, LocalDateTime.now()));
        wrapper.last("LIMIT 1");
        List<InstanceGrantDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 本租户配过多少条授权（含过期）。全局开关的判断依据，见 InstanceGrantServiceImpl */
    default long selectCountAll() {
        Long count = selectCount();
        return count == null ? 0L : count;
    }

    /**
     * 取登录账号（system_users.username）
     *
     * 为什么直查而不是走 AdminUserApi：AdminUserRespDTO 只有 nickname，没有 username，
     * 列表页却要同时显示「账号」和「姓名」。跨模块读 system_users 是唯一的办法，
     * 代价是依赖这张表一定存在 —— 对单体部署成立（system 模块是本模块的编译依赖）。
     *
     * 返回 Map 而不是新建一个跨模块 DTO：只为了两个字段在 dal 里造一个对象不划算。
     * 调用方按 "id" / "username" 取（PG 回来的是小写别名）。
     */
    @Select("<script>" +
            "SELECT id AS id, username AS username FROM system_users " +
            "WHERE deleted = 0 AND id IN " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectUsernameList(@Param("ids") Collection<Long> ids);

}
