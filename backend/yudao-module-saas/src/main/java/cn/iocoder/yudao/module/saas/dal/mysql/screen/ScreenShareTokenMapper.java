/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.screen;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.screen.ScreenShareTokenDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ScreenShareTokenMapper extends BaseMapperX<ScreenShareTokenDO> {

    /**
     * 按 token 查租户
     *
     * 公开接口还没有租户上下文，必须忽略租户拦截器；token 本身就是凭据，
     * 查到之后由调用方用记录里的 tenantId 进入租户上下文，不是放开全库。
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, tenant_id, token, enabled, remark, creator, create_time, updater, update_time, deleted "
            + "FROM screen_share_token WHERE token = #{token} AND deleted = 0 LIMIT 1")
    ScreenShareTokenDO selectByToken(@Param("token") String token);

    /** 当前租户的 token（后台取用；租户条件由拦截器自动补） */
    default ScreenShareTokenDO selectCurrentTenant() {
        return selectOne(new LambdaQueryWrapperX<ScreenShareTokenDO>()
                .orderByAsc(ScreenShareTokenDO::getId)
                .last("LIMIT 1"));
    }

}
