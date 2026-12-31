/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.search;

import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 全局搜索 - 施工任务检索 Mapper（只读）。
 *
 * <p>任务表无独立部门归属列，数据范围跟随所属项目：JOIN {@code prj_project} 后按
 * {@code prj_project.dept_id} 收束（v1.1.1 修复跨门店任务搜索泄露）。租户列由框架拦截器自动补。</p>
 *
 * <p>范围由 {@link DeptScopeUtils#resolveRawScope()} 解析：ALL 的 deptIds=null 不限；
 * DEPT_SUB 走参数绑定的 {@code IN (...)}；SELF 按 {@code t.owner_id = #{ownerId}} 收窄，
 * 不退化部门子树，也不拼接不可信 SQL。</p>
 */
@Mapper
public interface ProjectTaskSearchMapper {

    /**
     * 按关键词检索任务（阶段名 / 操作名），仅返回数据范围内项目下的任务。
     *
     * @param keyword 关键词（已去空白）
     * @param limit   单类上限
     */
    default List<ProjectTaskDO> searchByKeyword(String keyword, int limit) {
        DeptScopeUtils.RawScope scope = DeptScopeUtils.resolveRawScope();
        return selectByKeyword(scope.deptIds(), scope.selfOnly(), scope.ownerId(), keyword, limit);
    }

    @Select("<script>"
            + "SELECT t.* FROM prj_task t "
            + "  JOIN prj_project p ON p.id = t.project_id AND p.deleted = 0 "
            + " WHERE 1 = 1 "
            + "<if test='deptIds != null and deptIds.size() > 0'>"
            + "   AND p.dept_id IN <foreach collection='deptIds' item='did' open='(' separator=',' close=')'>#{did}</foreach>"
            + "</if>"
            + "<if test='selfOnly'> AND t.owner_id = #{ownerId} </if>"
            + "   AND (t.stage_name LIKE CONCAT('%', #{kw}, '%') "
            + "        OR t.action LIKE CONCAT('%', #{kw}, '%')) "
            + " ORDER BY t.id DESC "
            + " LIMIT #{limit}"
            + "</script>")
    List<ProjectTaskDO> selectByKeyword(@Param("deptIds") Collection<Long> deptIds,
                                        @Param("selfOnly") boolean selfOnly,
                                        @Param("ownerId") Long ownerId,
                                        @Param("kw") String keyword,
                                        @Param("limit") int limit);
}
