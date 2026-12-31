/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.campaign;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.CampaignPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.CampaignSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.campaign.vo.OperatingMapRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.campaign.CampaignDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.campaign.CampaignMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class CampaignServiceImpl implements CampaignService {

    @Resource private CampaignMapper campaignMapper;
    @Resource private CustomerMapper customerMapper;
    @Resource private ProjectMapper projectMapper;
    @Resource private DeptMapper deptMapper;

    @Override
    public PageResult<CampaignDO> getPage(CampaignPageReqVO reqVO) {
        return campaignMapper.selectPage(reqVO);
    }

    @Override
    public CampaignDO get(Long id) {
        return campaignMapper.selectById(id);
    }

    @Override
    public Long save(CampaignSaveReqVO reqVO) {
        if (reqVO.getStatus() != null && (reqVO.getStatus() < 0 || reqVO.getStatus() > 2)) {
            throw new ServiceException(400, "活动状态不合法");
        }
        if (reqVO.getStartDate() != null && reqVO.getEndDate() != null && reqVO.getEndDate().isBefore(reqVO.getStartDate())) {
            throw new ServiceException(400, "结束日期不能早于开始日期");
        }
        CampaignDO entity = new CampaignDO();
        BeanUtils.copyProperties(reqVO, entity);
        if (entity.getStatus() == null) entity.setStatus(0);
        if (entity.getLeadCount() == null) entity.setLeadCount(0);
        if (reqVO.getId() == null) {
            campaignMapper.insert(entity);
            return entity.getId();
        }
        CampaignDO db = campaignMapper.selectById(reqVO.getId());
        if (db == null) throw new ServiceException(400, "活动不存在");
        DeptScopeUtils.assertSameDept(db.getDeptId());
        campaignMapper.updateById(entity);
        return entity.getId();
    }

    @Override
    public void delete(Long id) {
        CampaignDO db = campaignMapper.selectById(id);
        if (db == null) return;
        DeptScopeUtils.assertSameDept(db.getDeptId());
        campaignMapper.deleteById(id);
    }

    @Override
    public List<OperatingMapRespVO> getOperatingMap(Long requestDeptId) {
        LambdaQueryWrapperX<DeptDO> dw = new LambdaQueryWrapperX<>();
        if (requestDeptId != null) {
            List<Long> ids = new ArrayList<>(DeptScopeUtils.getDescendantIdsCached(requestDeptId));
            if (!ids.isEmpty()) dw.in(DeptDO::getId, ids);
        }
        List<DeptDO> depts = deptMapper.selectList(dw);
        List<OperatingMapRespVO> list = new ArrayList<>();
        for (DeptDO d : depts) {
            long customers = customerMapper.selectCount(new LambdaQueryWrapperX<CustomerDO>().eq(CustomerDO::getDeptId, d.getId()));
            long projects = projectMapper.selectCount(new LambdaQueryWrapperX<ProjectDO>().eq(ProjectDO::getDeptId, d.getId()));
            LambdaQueryWrapperX<CampaignDO> cw = new LambdaQueryWrapperX<CampaignDO>().eq(CampaignDO::getDeptId, d.getId());
            List<CampaignDO> campaigns = campaignMapper.selectList(cw);
            long leads = campaigns.stream().mapToLong(c -> c.getLeadCount() == null ? 0 : c.getLeadCount()).sum();
            list.add(new OperatingMapRespVO(d.getId(), d.getName(), customers, projects, (long) campaigns.size(), leads));
        }
        return list;
    }
}
