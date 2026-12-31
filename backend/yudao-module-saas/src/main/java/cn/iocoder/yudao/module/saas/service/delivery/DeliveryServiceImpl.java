/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.delivery;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.delivery.vo.DeliveryCheckSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.delivery.DeliveryCheckDO;
import cn.iocoder.yudao.module.saas.dal.mysql.delivery.DeliveryCheckMapper;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;

@Service
public class DeliveryServiceImpl implements DeliveryService {

    @Resource private DeliveryCheckMapper mapper;
    @Resource private ProjectService projectService;

    @Override
    public PageResult<DeliveryCheckDO> page(PageParam page, Long projectId, Integer phase, Integer status, String keyword, Long deptId) {
        return mapper.selectScopedPage(page, projectId, phase, status, keyword, deptId);
    }

    @Override
    public DeliveryCheckDO get(Long id) {
        DeliveryCheckDO row = require(id);
        DeptScopeUtils.assertSameDept(row.getDeptId());
        return row;
    }

    @Override
    public Long save(DeliveryCheckSaveReqVO reqVO) {
        if (reqVO.getPhase() != null && (reqVO.getPhase() < 1 || reqVO.getPhase() > 4)) {
            throw exception0(400, "阶段只能是水电交底、调试、验收或交付资料");
        }
        DeliveryCheckDO row;
        if (reqVO.getId() != null) {
            row = require(reqVO.getId());
            DeptScopeUtils.assertSameDept(row.getDeptId());
        } else {
            row = new DeliveryCheckDO();
            row.setStatus(0);
            row.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        }
        Integer phase = reqVO.getPhase() == null ? (row.getPhase() == null ? 1 : row.getPhase()) : reqVO.getPhase();
        row.setPhase(phase);
        row.setProjectId(reqVO.getProjectId());
        row.setProjectName(reqVO.getProjectName());
        row.setTitle(reqVO.getTitle().trim());
        row.setOwnerUserId(reqVO.getOwnerUserId());
        row.setDueDate(reqVO.getDueDate());
        row.setFileUrls(reqVO.getFileUrls());
        row.setResult(reqVO.getResult());
        row.setRemark(reqVO.getRemark());
        if (reqVO.getChecklistJson() != null && !reqVO.getChecklistJson().isBlank()) {
            row.setChecklistJson(reqVO.getChecklistJson());
        } else if (row.getChecklistJson() == null || row.getChecklistJson().isBlank()) {
            row.setChecklistJson(defaultChecklist(phase));
        }
        if (reqVO.getDeptId() != null) {
            row.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        }
        if (reqVO.getId() == null) {
            mapper.insert(row);
        } else {
            mapper.updateById(row);
        }
        return row.getId();
    }

    @Override
    public void complete(Long id) {
        DeliveryCheckDO row = require(id);
        DeptScopeUtils.assertSameDept(row.getDeptId());
        if (row.getStatus() != null && row.getStatus() == 1) {
            return;
        }
        row.setStatus(1);
        row.setCompletedTime(LocalDateTime.now());
        mapper.updateById(row);
    }

    @Override
    public void delete(Long id) {
        DeliveryCheckDO row = require(id);
        DeptScopeUtils.assertSameDept(row.getDeptId());
        mapper.deleteById(id);
    }

    @Override
    public Map<String, Object> stats(Long projectId) {
        List<DeliveryCheckDO> rows = mapper.selectScopedPage(new PageParam() {{ setPageNo(1); setPageSize(200); }}, projectId, null, null, null, null).getList();
        int total = rows.size();
        int done = 0;
        int blocked = 0;
        long[] byPhase = new long[5];
        for (DeliveryCheckDO row : rows) {
            int p = row.getPhase() == null ? 1 : row.getPhase();
            if (p >= 1 && p <= 4) byPhase[p]++;
            if (row.getStatus() != null && row.getStatus() == 1) done++;
            else if (row.getDueDate() != null && row.getDueDate().isBefore(LocalDateTime.now())) blocked++;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", total);
        out.put("done", done);
        out.put("pending", total - done);
        out.put("overdue", blocked);
        out.put("phase1", byPhase[1]);
        out.put("phase2", byPhase[2]);
        out.put("phase3", byPhase[3]);
        out.put("phase4", byPhase[4]);
        return out;
    }

    private static String defaultChecklist(int phase) {
        String[][] map = {
                {"点位图确认", "强弱电分离", "底盒与回路验收"},
                {"设备上电检查", "网络连通测试", "场景联动调试"},
                {"功能逐项验收", "现场问题整改", "业主签字确认"},
                {"竣工图纸归档", "设备说明书", "验收单与合同资料"}
        };
        int idx = Math.max(0, Math.min(3, phase - 1));
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < map[idx].length; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"label\":\"").append(map[idx][i]).append("\",\"done\":false}");
        }
        return sb.append(']').toString();
    }

    private DeliveryCheckDO require(Long id) {
        DeliveryCheckDO row = mapper.selectById(id);
        if (row == null) {
            throw exception0(404, "交付清单不存在");
        }
        return row;
    }
}
