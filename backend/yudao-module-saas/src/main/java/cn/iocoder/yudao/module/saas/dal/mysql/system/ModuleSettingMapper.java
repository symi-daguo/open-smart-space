/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.system;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.system.ModuleSettingDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ModuleSettingMapper extends BaseMapperX<ModuleSettingDO> {

    default List<ModuleSettingDO> selectListByTenantId(Long tenantId) {
        return selectList(new LambdaQueryWrapperX<ModuleSettingDO>()
                .eq(ModuleSettingDO::getTenantId, tenantId));
    }

    default ModuleSettingDO selectByTenantIdAndCode(Long tenantId, String moduleCode) {
        return selectOne(new LambdaQueryWrapperX<ModuleSettingDO>()
                .eq(ModuleSettingDO::getTenantId, tenantId)
                .eq(ModuleSettingDO::getModuleCode, moduleCode)
                .last("LIMIT 1"));
    }

    /**
     * 恢复默认必须是物理删除：表上有 (tenant_id, module_code) 唯一索引，
     * 逻辑删除会留下 deleted=1 的行，之后再关闭同一板块就会插入冲突。
     */
    @Delete("DELETE FROM saas_module_setting WHERE tenant_id = #{tenantId}")
    int deleteByTenantId(@Param("tenantId") Long tenantId);
}