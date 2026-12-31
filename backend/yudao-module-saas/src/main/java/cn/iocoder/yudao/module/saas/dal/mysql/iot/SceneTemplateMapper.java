/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneTemplateDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SceneTemplateMapper extends BaseMapperX<SceneTemplateDO> {

    /**
     * 查可见模板：平台级（tenant_id=0）+ 本租户自建
     *
     * 用原生 @Select 而不是 LambdaQueryWrapper 的原因：租户拦截器会给这个表自动补
     * {@code tenant_id = 当前租户}，那样平台级模板（tenant_id=0）永远查不出来。
     * 调用方必须用 {@code TenantUtils.executeIgnore(...)} 包一层（见 Service），
     * 这里才不会被自动加条件。
     *
     * 排序：先平台模板（tenant_id=0 在前），再按 sort —— 让用户先看到官方那 10 套，
     * 自己建的排后面，符合「先选现成的再改」的直觉。
     */
    @Select("SELECT * FROM iot_scene_template "
            + "WHERE deleted = 0 AND enabled = TRUE "
            + "AND (tenant_id = 0 OR tenant_id = #{tenantId}) "
            + "ORDER BY tenant_id ASC, sort ASC, id ASC")
    List<SceneTemplateDO> selectVisible(@Param("tenantId") Long tenantId);

    /**
     * 按 code 查可见模板
     *
     * 同上，必须配合 executeIgnore 使用。同名 code 的平台模板与租户自建模板都可能存在，
     * 这里取 sort 最小的一条（平台模板 sort 通常更小）。
     */
    @Select("SELECT * FROM iot_scene_template "
            + "WHERE deleted = 0 AND code = #{code} "
            + "AND (tenant_id = 0 OR tenant_id = #{tenantId}) "
            + "ORDER BY tenant_id ASC, id ASC LIMIT 1")
    SceneTemplateDO selectByCode(@Param("tenantId") Long tenantId, @Param("code") String code);
}
