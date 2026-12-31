/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 项目 Mapper
 *
 * 查询条件全部下推到 SQL，tenant_id 由 TenantDatabaseInterceptor 自动追加。
 */
@Mapper
public interface ProjectMapper extends BaseMapperX<ProjectDO> {

    default PageResult<ProjectDO> selectPage(ProjectPageReqVO reqVO) {
        LambdaQueryWrapperX<ProjectDO> wrapper = new LambdaQueryWrapperX<ProjectDO>()
                .likeIfPresent(ProjectDO::getName, reqVO.getName())
                .likeIfPresent(ProjectDO::getProjectNo, reqVO.getProjectNo())
                .eqIfPresent(ProjectDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(ProjectDO::getManagerId, reqVO.getManagerId())
                .eqIfPresent(ProjectDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ProjectDO::getSignStatus, reqVO.getSignStatus());
        // 部门范围：本部门 + 所有下级（组织树），统一由 DeptScopeUtils 展开
        // v1.1.2：SELF 范围按 manager_id 仅本人；DEPT_SUB / ALL 口径不变。
        DeptScopeUtils.applyScope(wrapper, ProjectDO::getDeptId, ProjectDO::getManagerId, reqVO.getDeptId());
        wrapper.orderByDesc(ProjectDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 同名项目查重（同部门内）。同样避开 selectOne，原因见 ProductMapper.selectByBarcode */
    default List<ProjectDO> selectListByName(Long deptId, String name) {
        return selectList(new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getDeptId, deptId)
                .eq(ProjectDO::getName, name));
    }

    /**
     * 取当天已用的最大项目编号（用于生成下一个序号）
     *
     * 必须取「当天最大号 + 1」，不能数行数：逻辑删除不算 count，
     * 删掉中间一个项目后 count 会回退，下次就发一个已经用过的号。
     * 写法与其余 12 处取号一致（前端缀 + 倒序 + LIMIT 1 FOR UPDATE）。
     */
    default ProjectDO selectLastByProjectNoPrefix(String prefix) {
        LambdaQueryWrapperX<ProjectDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(ProjectDO::getId, ProjectDO::getProjectNo);
        wrapper.likeRight(ProjectDO::getProjectNo, prefix);
        wrapper.orderByDesc(ProjectDO::getProjectNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<ProjectDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    // ==================== 签约（项目 ↔ 合同） ====================

    /**
     * 签约占位：{@code UPDATE prj_project SET sign_status = 2 WHERE id = ? AND contract_id IS NULL}
     *
     * 为什么占位必须先于「建合同」、且用条件更新而不是先查后写：
     *   两个人同时点签约，两边都读到 contract_id = null，两边都通过校验，
     *   最后建出两份合同，项目只能挂其中一份 —— 另一份是永远签不掉的孤儿。
     *   判据放在 contract_id IS NULL 上而不是 sign_status = 1 上：
     *   老数据的 sign_status 可能是 NULL（加列前的行），用状态判据会把它们锁在门外。
     *
     * @return 影响行数；0 表示已有人占位（或项目已挂合同），调用方据此报「正在签约」
     */
    default int updateSignStarting(Long id) {
        ProjectDO updateObj = new ProjectDO();
        updateObj.setSignStatus(2);
        LambdaQueryWrapper<ProjectDO> wrapper = new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getId, id)
                .isNull(ProjectDO::getContractId);
        return update(updateObj, wrapper);
    }

    /** 占位成功、合同建好之后回写关联信息（此时 contract_id 仍为空，条件里带上做双保险） */
    default int updateSignBound(Long id, Long contractId, String contractNo) {
        ProjectDO updateObj = new ProjectDO();
        updateObj.setContractId(contractId);
        updateObj.setContractNo(contractNo);
        updateObj.setSignStatus(2);
        LambdaQueryWrapper<ProjectDO> wrapper = new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getId, id)
                .isNull(ProjectDO::getContractId);
        return update(updateObj, wrapper);
    }

    /**
     * 占位回滚：签约链路中途失败（建合同抛异常 / 回写失败）时把项目放回未签约
     *
     * 只认 {@code contract_id IS NULL}：带合同的行说明合同真的建出来了，
     * 这时候该走「取消签约」，而不是把 sign_status 直接抹回 1（那会留下一个没人认领的合同引用）。
     */
    default int updateSignPlaceholderReleased(Long id) {
        return update(null, new LambdaUpdateWrapper<ProjectDO>()
                .set(ProjectDO::getSignStatus, 1)
                .eq(ProjectDO::getId, id)
                .eq(ProjectDO::getSignStatus, 2)
                .isNull(ProjectDO::getContractId));
    }

    /**
     * 签约完成：签约中 → 已签约，并写签约时间
     *
     * 条件里带 {@code sign_status = 2}：confirm 与 sync 可能同时命中同一个项目，
     * 靠这一行决定谁生效，两边都不会把已签约的项目再改一次时间。
     */
    default int updateSignConfirmed(Long id, LocalDateTime signTime) {
        ProjectDO updateObj = new ProjectDO();
        updateObj.setSignStatus(3);
        updateObj.setSignTime(signTime);
        LambdaQueryWrapper<ProjectDO> wrapper = new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getId, id)
                .eq(ProjectDO::getSignStatus, 2);
        return update(updateObj, wrapper);
    }

    /**
     * 取消签约：解绑合同，回到未签约
     *
     * 必须用 {@link LambdaUpdateWrapper} 显式 set：{@code updateById} 会跳过 null 字段，
     * 而这里恰恰要把 contract_id / contract_no / sign_time 清成 NULL。
     * 前三个条件（sign_status = 2 且 contract_id 非空）与 Service 的校验双保险：
     * 已签约的项目即便有人绕过接口直接调，也改不动。
     */
    default int updateSignCancelled(Long id) {
        return update(null, new LambdaUpdateWrapper<ProjectDO>()
                .set(ProjectDO::getSignStatus, 1)
                .set(ProjectDO::getContractId, null)
                .set(ProjectDO::getContractNo, null)
                .set(ProjectDO::getSignTime, null)
                .eq(ProjectDO::getId, id)
                .eq(ProjectDO::getSignStatus, 2)
                .isNotNull(ProjectDO::getContractId));
    }

    /**
     * 按签约状态取项目（sync 补偿用）
     *
     * 部门收束与列表页同一口径：不传 deptId 时限定本部门 + 所有下级，
     * 否则任何一个店长点「同步」都会把全租户的项目扫一遍。
     */
    default List<ProjectDO> selectListBySignStatus(Integer signStatus, Long scopeDeptId) {
        LambdaQueryWrapperX<ProjectDO> wrapper = new LambdaQueryWrapperX<ProjectDO>()
                .eq(ProjectDO::getSignStatus, signStatus);
        DeptScopeUtils.applyDeptScope(wrapper, ProjectDO::getDeptId, scopeDeptId);
        return selectList(wrapper);
    }
}
