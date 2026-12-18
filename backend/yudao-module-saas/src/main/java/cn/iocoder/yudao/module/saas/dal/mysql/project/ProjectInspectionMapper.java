package cn.iocoder.yudao.module.saas.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectInspectionDO;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.util.StringUtils;

import java.util.List;

@Mapper
public interface ProjectInspectionMapper extends BaseMapperX<ProjectInspectionDO> {

    default PageResult<ProjectInspectionDO> selectPage(ProjectInspectionPageReqVO reqVO) {
        LambdaQueryWrapperX<ProjectInspectionDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(ProjectInspectionDO::getInspectionNo,
                        StringUtils.hasText(reqVO.getInspectionNo()) ? reqVO.getInspectionNo().trim() : null)
                .eqIfPresent(ProjectInspectionDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectInspectionDO::getType, reqVO.getType())
                .eqIfPresent(ProjectInspectionDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ProjectInspectionDO::getCreateTime, reqVO.getCreateTime());
        wrapper.orderByDesc(ProjectInspectionDO::getId);
        return selectPage(reqVO, wrapper);
    }

    default ProjectInspectionDO selectLastByNoPrefix(String prefix) {
        LambdaQueryWrapperX<ProjectInspectionDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(ProjectInspectionDO::getId, ProjectInspectionDO::getInspectionNo);
        wrapper.likeRight(ProjectInspectionDO::getInspectionNo, prefix);
        wrapper.orderByDesc(ProjectInspectionDO::getInspectionNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<ProjectInspectionDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

}
