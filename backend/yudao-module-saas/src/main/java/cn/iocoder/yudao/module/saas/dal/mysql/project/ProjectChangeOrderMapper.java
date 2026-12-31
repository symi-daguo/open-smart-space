/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ChangeOrderPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectChangeOrderDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.List;

@Mapper
public interface ProjectChangeOrderMapper extends BaseMapperX<ProjectChangeOrderDO> {

    default PageResult<ProjectChangeOrderDO> selectPage(ChangeOrderPageReqVO reqVO) {
        LambdaQueryWrapperX<ProjectChangeOrderDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eqIfPresent(ProjectChangeOrderDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectChangeOrderDO::getChangeType, reqVO.getChangeType())
                .eqIfPresent(ProjectChangeOrderDO::getStatus, reqVO.getStatus());
        // 关键词同时打单号与标题：现场报的是「那份 CO2026…」，负责人记的是「XX 项目增项」
        if (StringUtils.hasText(reqVO.getKeyword())) {
            String keyword = reqVO.getKeyword().trim();
            wrapper.and(w -> w.like(ProjectChangeOrderDO::getChangeNo, keyword)
                    .or().like(ProjectChangeOrderDO::getTitle, keyword));
        }
        // 部门数据范围：超管不限；普通账号限本部门 + 下级；SELF 无归属人列按安全空集处理
        DeptScopeUtils.applyDeptScope(wrapper, ProjectChangeOrderDO::getDeptId, null);
        wrapper.orderByDesc(ProjectChangeOrderDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 取当天已用的最大单号（生成下一个序号）
     *
     * 前缀匹配 + 倒序 + LIMIT 1，不数总行数（历史单越多越容易撞号）。
     * 表上单号没有唯一索引，Service 层再按短事务 + 重试兜底并发撞号。
     */
    default ProjectChangeOrderDO selectLastByNoPrefix(String prefix) {
        LambdaQueryWrapperX<ProjectChangeOrderDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(ProjectChangeOrderDO::getId, ProjectChangeOrderDO::getChangeNo);
        wrapper.likeRight(ProjectChangeOrderDO::getChangeNo, prefix);
        wrapper.orderByDesc(ProjectChangeOrderDO::getChangeNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<ProjectChangeOrderDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

}
