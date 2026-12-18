package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDispatchDO;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.List;

@Mapper
public interface ProjectDispatchMapper extends BaseMapperX<ProjectDispatchDO> {

    default PageResult<ProjectDispatchDO> selectPage(ProjectDispatchPageReqVO reqVO) {
        LambdaQueryWrapperX<ProjectDispatchDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(ProjectDispatchDO::getDispatchNo,
                        StringUtils.hasText(reqVO.getDispatchNo()) ? reqVO.getDispatchNo().trim() : null)
                .eqIfPresent(ProjectDispatchDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectDispatchDO::getStageName, reqVO.getStageName())
                .eqIfPresent(ProjectDispatchDO::getWorkerUserId, reqVO.getWorkerUserId())
                .eqIfPresent(ProjectDispatchDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ProjectDispatchDO::getCreateTime, reqVO.getCreateTime());
        wrapper.orderByDesc(ProjectDispatchDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 该阶段「未作废」的派工单（与唯一索引 uk_biz_dispatch_slot 的 WHERE 一致：status &lt;&gt; 6）
     *
     * 同一项目同一阶段只能有一张：现场两个人同时在一个阶段干活，工费和责任都说不清。
     */
    default List<ProjectDispatchDO> selectActiveList(Long projectId, String stageName, Long excludeId) {
        LambdaQueryWrapperX<ProjectDispatchDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(ProjectDispatchDO::getId, ProjectDispatchDO::getDispatchNo,
                ProjectDispatchDO::getStatus, ProjectDispatchDO::getWorkerName);
        wrapper.eq(ProjectDispatchDO::getProjectId, projectId)
                .eq(ProjectDispatchDO::getStageName, stageName)
                .ne(ProjectDispatchDO::getStatus, 6);
        if (excludeId != null) {
            wrapper.ne(ProjectDispatchDO::getId, excludeId);
        }
        return selectList(wrapper);
    }

    default ProjectDispatchDO selectLastByNoPrefix(String prefix) {
        LambdaQueryWrapperX<ProjectDispatchDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(ProjectDispatchDO::getId, ProjectDispatchDO::getDispatchNo);
        wrapper.likeRight(ProjectDispatchDO::getDispatchNo, prefix);
        wrapper.orderByDesc(ProjectDispatchDO::getDispatchNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<ProjectDispatchDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

}
