/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptDetailRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptTreeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptUserRespVO;

import java.util.List;
import java.util.Set;

/**
 * 组织树 Service
 *
 * <h3>为什么另起一个 Service 而不是扩展底座 DeptService</h3>
 * 底座 {@code cn.iocoder.yudao.module.system.service.dept.DeptService} 是上游 yudao 的
 * 共享文件，被 system 模块的多个入口使用（用户管理、角色数据权限等）。
 * 本需求要加的是「递归取下级」「防成环移动」「业务引用计数」，属于门店连锁场景
 * 特有的逻辑，塞进底座会把上游逻辑和我们自己的逻辑搅在一起，
 * 以后升级 yudao 主干时冲突面积不可控。所以：底座不动，这里包一层。
 *
 * <h3>数据范围的唯一入口</h3>
 * {@link #getDescendantIds(Long)} 同时是 {@code DeptScopeUtils} 的底层实现。
 * 将来若改成框架的 {@code @DataPermission} 方案，只需替换这一个实现。
 */
public interface DeptTreeService {

    /**
     * 完整组织树（含每个节点的直属员工数、直属下级数、负责人姓名）
     *
     * @return 根节点列表，按 sort 升序；children 递归填充
     */
    List<DeptTreeRespVO> getDeptTree();

    /** 顶部指标：部门数 / 员工数 / 未分配部门的员工数（不含数据范围，由 Controller 补） */
    DeptOverviewRespVO getOverview();

    /**
     * 部门详情（含引用计数，删除前的判断依据）
     *
     * @param deptId 部门编号
     * @return 详情；部门不存在时抛 {@code DEPT_NOT_EXISTS}
     */
    DeptDetailRespVO getDeptDetail(Long deptId);

    /** 某部门的直属员工（只读列表，不含下级部门） */
    List<DeptUserRespVO> getDeptUserList(Long deptId);

    /**
     * 本部门 + 所有下级部门的 id（含自身）
     *
     * <p>调用方是数据权限，属于热路径：一条 {@code WITH RECURSIVE} 查完，
     * 不走 N+1。部门不存在时返回「只含自身」的集合，
     * 保证调用方拼出来的 {@code IN (...)} 永远不会是空列表。
     *
     * @param deptId 部门编号，null 返回空集合
     */
    Set<Long> getDescendantIds(Long deptId);

    /** 对外视角：本部门及下级 id 与当前用户可见部门集合取交集（见实现注释） */
    Set<Long> getScopedDescendantIds(Long deptId);

    /**
     * 从根到自身的名称路径，供面包屑
     *
     * @return 例如 {@code ["总部", "示例分公司", "示例门店"]}；部门不存在时返回空列表
     */
    List<String> getAncestorPath(Long deptId);

    /** 新增部门，返回新部门编号 */
    Long createDept(DeptSaveReqVO reqVO);

    /** 修改部门基本信息（上级变更请走 {@link #moveDept}） */
    void updateDept(DeptSaveReqVO reqVO);

    /**
     * 删除部门
     *
     * <p>三道闸：有下级 → {@code DEPT_HAS_CHILDREN}；有员工 → {@code DEPT_HAS_USERS}；
     * 有业务数据引用 → {@code DEPT_HAS_BUSINESS}。三个错误码分开，
     * 是为了让运营知道该去找谁处理（改组织树 / 调岗 / 归档单据）。
     */
    void deleteDept(Long deptId);

    /**
     * 调整上级部门
     *
     * @param deptId      要移动的部门
     * @param newParentId 新上级，0 或 null 表示移动到顶层
     */
    void moveDept(Long deptId, Long newParentId);
}
