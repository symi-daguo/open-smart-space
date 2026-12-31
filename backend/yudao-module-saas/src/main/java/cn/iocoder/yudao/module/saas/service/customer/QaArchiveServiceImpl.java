/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchivePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.QaArchiveDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.QaArchiveMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionMapper;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Slf4j
@Service
public class QaArchiveServiceImpl implements QaArchiveService {

    private static final int QUESTION_MAX = 2000;
    private static final int ANSWER_MAX = 20000;
    private static final int DEFAULT_LIST_LIMIT = 50;

    @Resource
    private QaArchiveMapper qaArchiveMapper;
    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private ReceptionMapper receptionMapper;
    @Resource
    private ProjectService projectService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(QaArchiveSaveReqVO reqVO, String source, Long operatorUserId) {
        String question = StrUtil.trim(reqVO.getQuestion());
        String answer = StrUtil.trim(reqVO.getAnswer());
        if (StrUtil.isBlank(question)) throw invalidParamException("问题不能为空");
        if (StrUtil.isBlank(answer)) throw invalidParamException("回答不能为空");
        if (reqVO.getCustomerId() == null && reqVO.getProjectId() == null) {
            throw invalidParamException("客户编号与项目编号至少填一个");
        }
        Long customerId = reqVO.getCustomerId();
        Long projectId = reqVO.getProjectId();
        Long deptId = null;

        ProjectDO project = null;
        if (projectId != null) {
            project = projectService.getProject(projectId);
            if (project == null) throw invalidParamException("关联项目不存在");
            assertDept(project.getDeptId());
            deptId = project.getDeptId();
            if (customerId == null) customerId = project.getCustomerId();
            else if (project.getCustomerId() != null && !project.getCustomerId().equals(customerId)) {
                throw invalidParamException("关联项目与客户不匹配");
            }
        }
        CustomerDO customer = null;
        if (customerId != null) {
            customer = customerMapper.selectById(customerId);
            if (customer == null) throw invalidParamException("关联客户不存在");
            assertDept(customer.getDeptId());
            if (deptId == null) deptId = customer.getDeptId();
        }
        ReceptionDO reception = null;
        if (reqVO.getReceptionId() != null) {
            reception = receptionMapper.selectById(reqVO.getReceptionId());
            if (reception == null) throw invalidParamException("关联接待记录不存在");
            assertDept(reception.getDeptId());
            if (customerId == null && reception.getCustomerId() != null) {
                customerId = reception.getCustomerId();
                customer = customerMapper.selectById(customerId);
            }
            if (projectId == null && reception.getProjectId() != null) projectId = reception.getProjectId();
            if (deptId == null) deptId = reception.getDeptId();
        }
        if (customerId == null) throw invalidParamException("无法确定归档客户，请提供客户编号或关联客户的项目/接待");
        if (customer == null) customer = customerMapper.selectById(customerId);
        if (deptId == null && customer != null) deptId = customer.getDeptId();
        if (deptId == null) deptId = SecurityFrameworkUtils.getLoginUserDeptId();

        QaArchiveDO entity = new QaArchiveDO();
        entity.setCustomerId(customerId);
        entity.setProjectId(projectId);
        entity.setReceptionId(reqVO.getReceptionId());
        entity.setDeptId(deptId);
        entity.setSource(normalizeSource(source));
        entity.setQuestion(StrUtil.maxLength(question, QUESTION_MAX));
        entity.setAnswer(StrUtil.maxLength(answer, ANSWER_MAX));
        entity.setRefs(normalizeRefs(reqVO.getRefs()));
        entity.setCreatorId(operatorUserId != null ? operatorUserId : SecurityFrameworkUtils.getLoginUserId());
        qaArchiveMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public PageResult<QaArchiveRespVO> page(QaArchivePageReqVO reqVO) {
        PageResult<QaArchiveDO> page = qaArchiveMapper.selectPage(reqVO);
        List<QaArchiveRespVO> list = new ArrayList<>(page.getList().size());
        for (QaArchiveDO e : page.getList()) {
            list.add(toResp(e));
        }
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public List<QaArchiveRespVO> listByCustomer(Long customerId, int limit) {
        if (customerId == null) return List.of();
        List<QaArchiveDO> rows = qaArchiveMapper.selectList(new LambdaQueryWrapperX<QaArchiveDO>()
                .eq(QaArchiveDO::getCustomerId, customerId)
                .orderByDesc(QaArchiveDO::getCreateTime).orderByDesc(QaArchiveDO::getId)
                .last("LIMIT " + normalizeLimit(limit)));
        return toRespList(rows);
    }

    @Override
    public List<QaArchiveRespVO> listByProject(Long projectId, int limit) {
        if (projectId == null) return List.of();
        List<QaArchiveDO> rows = qaArchiveMapper.selectList(new LambdaQueryWrapperX<QaArchiveDO>()
                .eq(QaArchiveDO::getProjectId, projectId)
                .orderByDesc(QaArchiveDO::getCreateTime).orderByDesc(QaArchiveDO::getId)
                .last("LIMIT " + normalizeLimit(limit)));
        return toRespList(rows);
    }

    @Override
    public void delete(Long id) {
        QaArchiveDO existing = id == null ? null : qaArchiveMapper.selectById(id);
        if (existing == null) throw invalidParamException("问答归档不存在");
        assertDept(existing.getDeptId());
        qaArchiveMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long archiveQa(Long customerId, Long projectId, Long receptionId, String source,
                          Long sessionId, String question, String answer, String refsJson,
                          Long operatorUserId, Long deptId) {
        if (StrUtil.isBlank(question) || StrUtil.isBlank(answer)) return null;
        Long resolvedCustomer = customerId;
        Long resolvedProject = projectId;
        Long resolvedDept = deptId;
        if (resolvedCustomer == null && resolvedProject != null) {
            ProjectDO p = projectService.getProject(resolvedProject);
            if (p != null) {
                resolvedCustomer = p.getCustomerId();
                if (resolvedDept == null) resolvedDept = p.getDeptId();
            }
        }
        if (resolvedCustomer == null) return null;
        CustomerDO customer = customerMapper.selectById(resolvedCustomer);
        if (customer == null) return null;
        if (resolvedDept == null) resolvedDept = customer.getDeptId();
        QaArchiveDO entity = new QaArchiveDO();
        entity.setCustomerId(resolvedCustomer);
        entity.setProjectId(resolvedProject);
        entity.setReceptionId(receptionId);
        entity.setDeptId(resolvedDept);
        entity.setSource(normalizeSource(source));
        entity.setSessionId(sessionId);
        entity.setQuestion(StrUtil.maxLength(question.trim(), QUESTION_MAX));
        entity.setAnswer(StrUtil.maxLength(answer.trim(), ANSWER_MAX));
        entity.setRefs(normalizeRefs(refsJson));
        entity.setCreatorId(operatorUserId != null ? operatorUserId : SecurityFrameworkUtils.getLoginUserId());
        qaArchiveMapper.insert(entity);
        return entity.getId();
    }

    // ==================== 内部 ====================

    private List<QaArchiveRespVO> toRespList(List<QaArchiveDO> rows) {
        List<QaArchiveRespVO> list = new ArrayList<>(rows.size());
        for (QaArchiveDO row : rows) list.add(toResp(row));
        return list;
    }

    private QaArchiveRespVO toResp(QaArchiveDO e) {
        QaArchiveRespVO vo = new QaArchiveRespVO();
        vo.setId(e.getId());
        vo.setCustomerId(e.getCustomerId());
        vo.setCustomerName(customerNameOf(e.getCustomerId()));
        vo.setProjectId(e.getProjectId());
        ProjectDO p = e.getProjectId() == null ? null : projectService.getProject(e.getProjectId());
        vo.setProjectName(p == null ? null : p.getName());
        vo.setReceptionId(e.getReceptionId());
        vo.setSource(e.getSource());
        vo.setSourceLabel(QaArchiveService.sourceLabel(e.getSource()));
        vo.setSessionId(e.getSessionId());
        vo.setQuestion(e.getQuestion());
        vo.setAnswer(e.getAnswer());
        vo.setRefs(e.getRefs());
        vo.setDeptId(e.getDeptId());
        vo.setCreatorId(e.getCreatorId());
        vo.setCreateTime(e.getCreateTime());
        return vo;
    }

    private String customerNameOf(Long customerId) {
        if (customerId == null) return null;
        CustomerDO customer = customerMapper.selectById(customerId);
        if (customer == null) return null;
        return customer.getName();
    }

    private void assertDept(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException ex) {
            throw invalidParamException(ex.getMessage());
        }
    }

    private static int normalizeLimit(int limit) {
        if (limit <= 0) return DEFAULT_LIST_LIMIT;
        return Math.min(limit, 200);
    }

    private static String normalizeSource(String source) {
        if (SOURCE_CHAT.equals(source) || SOURCE_MCP.equals(source) || SOURCE_MANUAL.equals(source)) return source;
        return SOURCE_MANUAL;
    }

    private static String normalizeRefs(String refs) {
        if (StrUtil.isBlank(refs)) return null;
        try {
            return JSONUtil.toJsonStr(JSONUtil.parse(refs.trim()));
        } catch (Exception e) {
            log.warn("[normalizeRefs] refs 不是合法 JSON，已忽略: {}", e.getMessage());
            return null;
        }
    }
}
