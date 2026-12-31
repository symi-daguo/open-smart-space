/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.system;

import cn.iocoder.yudao.module.saas.service.system.dto.DeptNodeDTO;
import cn.iocoder.yudao.module.saas.service.system.dto.DeptOverviewDTO;
import cn.iocoder.yudao.module.saas.service.system.dto.DeptUserDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 组织树专用 Mapper（只读，全部是原生 SQL）
 *
 * <h3>为什么不复用底座 system 模块的 DeptMapper</h3>
 * 底座那个是 {@code BaseMapperX<DeptDO>}，只能做单表 Wrapper 查询。
 * 组织树要的是「递归取下级」「带聚合列的树」「跨表引用计数」，
 * 这些要么写递归 CTE，要么会退化成 N+1。所以这里单独开一个只读 Mapper，
 * 底座的那份一行都不改（硬约束：不改共享文件）。
 *
 * <h3>关于 tenant_id 与 deleted</h3>
 * <ul>
 *   <li>system_dept / system_users 都有 DO，{@code TenantLineInnerInterceptor}
 *       会给原生 @Select 也自动补 tenant_id —— 手写反而变成重复条件
 *       （同 CustomerMapper.selectDeptIdNameList 的注释），所以这里不写 tenant_id。</li>
 *   <li>deleted 必须手写：{@code @TableLogic} 只在 Wrapper 查询时生效，
 *       对 @Select 不生效。</li>
 * </ul>
 */
@Mapper
public interface DeptTreeMapper {

    /**
     * 全部部门 + 各自的员工数 / 下级部门数（一次查完，树在内存里拼）
     *
     * 不在 SQL 里拼树：PostgreSQL 递归查询只能返回扁平行，
     * 「按 parent 分组」这一步在 Java 里是一次 O(n) 遍历，比多次查库便宜得多。
     */
    @Select("SELECT d.id, d.name, d.parent_id, d.sort, d.leader_user_id, d.phone, d.email, d.status, "
            + "       (SELECT COUNT(*) FROM system_users u "
            + "         WHERE u.dept_id = d.id AND u.deleted = 0) AS user_count, "
            + "       (SELECT COUNT(*) FROM system_dept c "
            + "         WHERE c.parent_id = d.id AND c.deleted = 0) AS child_count "
            + "  FROM system_dept d "
            + " WHERE d.deleted = 0 "
            + " ORDER BY d.sort ASC, d.id ASC")
    List<DeptNodeDTO> selectNodeList();

    /**
     * 本部门 + 所有下级部门的 id（含自身）
     *
     * <h3>为什么是 WITH RECURSIVE 而不是逐层查</h3>
     * 逐层查（底座 DeptService.getChildDeptList 的做法）是「一层一条 SQL」，
     * 组织树深 5 层就是 5 次往返；而且调用方是数据权限，每个分页请求都会走到，
     * 属于热路径。一条递归 CTE 让 PG 在库内一次算完。
     *
     * <h3>两个必须有的细节</h3>
     * <ul>
     *   <li>{@code depth < 32}：脏数据（A 的父是 B、B 的父是 A）会让递归不收口，
     *       直接打满内存。层级上限 32 足够任何真实连锁门店，超出即视为数据损坏。</li>
     *   <li>{@code deleted = 0} 两处都写：递归的第二段也要过滤，
     *       否则会把「已删除部门的下级」捞回来，范围反而比预期大。</li>
     * </ul>
     */
    @Select("WITH RECURSIVE dept_tree AS ( "
            + "    SELECT id, parent_id, 1 AS depth "
            + "      FROM system_dept "
            + "     WHERE id = #{deptId} AND deleted = 0 "
            + "    UNION ALL "
            + "    SELECT d.id, d.parent_id, t.depth + 1 "
            + "      FROM system_dept d "
            + "      JOIN dept_tree t ON d.parent_id = t.id "
            + "     WHERE d.deleted = 0 AND t.depth < 32 "
            + ") "
            + "SELECT id FROM dept_tree ORDER BY depth ASC, id ASC")
    List<Long> selectSelfAndDescendantIds(@Param("deptId") Long deptId);

    /**
     * 从根到自身的部门名称路径（面包屑用）
     *
     * 返回顺序即展示顺序：「总部 / 示例分公司 / 示例门店」，
     * 所以按 depth 倒序 —— 递归是自下往上走的，depth 越大越靠近根。
     */
    @Select("WITH RECURSIVE dept_up AS ( "
            + "    SELECT id, parent_id, name, 1 AS depth "
            + "      FROM system_dept "
            + "     WHERE id = #{deptId} AND deleted = 0 "
            + "    UNION ALL "
            + "    SELECT d.id, d.parent_id, d.name, u.depth + 1 "
            + "      FROM system_dept d "
            + "      JOIN dept_up u ON d.id = u.parent_id "
            + "     WHERE d.deleted = 0 AND u.depth < 32 "
            + ") "
            + "SELECT name FROM dept_up ORDER BY depth DESC")
    List<String> selectAncestorNames(@Param("deptId") Long deptId);

    /** 顶部三个指标：部门数 / 员工数 / 未分配部门的员工数（超管全量口径） */
    @Select("SELECT "
            + "  (SELECT COUNT(*) FROM system_dept WHERE deleted = 0) AS dept_count, "
            + "  (SELECT COUNT(*) FROM system_users WHERE deleted = 0 AND status = 0) AS user_count, "
            + "  (SELECT COUNT(*) FROM system_users "
            + "    WHERE deleted = 0 AND status = 0 AND (dept_id IS NULL OR dept_id = 0)) AS unassigned_user_count")
    DeptOverviewDTO selectOverview();

    /**
     * 按可见部门集合收束的顶部指标（v1.1.2）。
     *
     * <p>部门数 / 员工数只统计可见部门子树内；未分配部门（dept_id 为空或 0）属全局配置信息，
     * 非超管不下发，由 Service 层置 0。{@code deptIds} 非空（调用方已判空，避免空 IN 列表）。</p>
     */
    @Select("<script>"
            + "SELECT "
            + "  (SELECT COUNT(*) FROM system_dept d WHERE d.deleted = 0 AND d.id IN "
            + "    <foreach collection='deptIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>) AS dept_count, "
            + "  (SELECT COUNT(*) FROM system_users u WHERE u.deleted = 0 AND u.status = 0 AND u.dept_id IN "
            + "    <foreach collection='deptIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>) AS user_count, "
            + "  0 AS unassigned_user_count "
            + "</script>")
    DeptOverviewDTO selectOverviewScoped(@Param("deptIds") Collection<Long> deptIds);

    /** 某部门直属员工（不含下级部门的人：组织架构页面点谁看谁） */
    @Select("SELECT u.id, u.username, u.nickname, u.mobile, u.dept_id, u.status, u.create_time "
            + "  FROM system_users u "
            + " WHERE u.dept_id = #{deptId} AND u.deleted = 0 "
            + " ORDER BY u.id ASC")
    List<DeptUserDTO> selectUserListByDeptId(@Param("deptId") Long deptId);

    /** 某部门直属员工数（删除前置校验用，不拉行） */
    @Select("SELECT COUNT(*) FROM system_users WHERE dept_id = #{deptId} AND deleted = 0")
    Long selectUserCountByDeptId(@Param("deptId") Long deptId);

    /**
     * 批量取用户昵称（树上的「负责人」、详情里的「负责人姓名」都要显示人名）
     *
     * 不 join system_dept：租户插件会给 JOIN 的右表也补 tenant_id（拼在 ON 上），
     * 一旦哪天改成别的联表写法，条件落点变了就可能把「没设负责人」的部门整行过滤掉。
     * 组织树只有几十个节点，分成两条简单查询最不容易出错，也不会成为瓶颈。
     */
    @Select("<script>SELECT u.id, u.nickname FROM system_users u "
            + " WHERE u.deleted = 0 AND u.id IN "
            + " <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    List<DeptUserDTO> selectNicknamesByIds(@Param("ids") Collection<Long> ids);

    /**
     * 该部门被多少条业务数据引用（删除前置校验）
     *
     * 覆盖 11 张带 dept_id 的业务表。**新增带 dept_id 的表时必须加到这里**，
     * 否则新模块的数据会在部门删除后变成「孤儿行」：列表里还在，但任何账号
     * 都查不到它，也没人能再改它。
     *
     * 只返回总数不逐表返回：给用户看「还有 37 条」比给 11 个数字有用，
     * 排查具体是哪张表属于技术支持的动作。
     */
    @Select("SELECT "
            + "  (SELECT COUNT(*) FROM crm_customer     WHERE dept_id = #{deptId} AND deleted = 0) "
            + "+ (SELECT COUNT(*) FROM plan_main        WHERE dept_id = #{deptId} AND deleted = 0) "
            + "+ (SELECT COUNT(*) FROM prj_project      WHERE dept_id = #{deptId} AND deleted = 0) "
            + "+ (SELECT COUNT(*) FROM pur_order        WHERE dept_id = #{deptId} AND deleted = 0) "
            + "+ (SELECT COUNT(*) FROM pur_contract     WHERE dept_id = #{deptId} AND deleted = 0) "
            + "+ (SELECT COUNT(*) FROM pur_requisition  WHERE dept_id = #{deptId} AND deleted = 0) "
            + "+ (SELECT COUNT(*) FROM pur_stock_prep   WHERE dept_id = #{deptId} AND deleted = 0) "
            + "+ (SELECT COUNT(*) FROM stock_warehouse  WHERE dept_id = #{deptId} AND deleted = 0) "
            + "+ (SELECT COUNT(*) FROM fin_voucher      WHERE dept_id = #{deptId} AND deleted = 0) "
            // fin_flow 没有 deleted 列：会计流水只增不改不删，错账走冲正而不是标记删除。
            // 别在这里补 deleted=0 —— 会直接报 "column deleted does not exist"，把部门详情打成 500。
            + "+ (SELECT COUNT(*) FROM fin_flow         WHERE dept_id = #{deptId}) "
            + "+ (SELECT COUNT(*) FROM fin_balance      WHERE dept_id = #{deptId} AND deleted = 0)")
    Long selectBusinessRefCount(@Param("deptId") Long deptId);
}
