/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanDeliveryRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPageReqVO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 方案交付概览
 *
 * <p>只回答一个问题：<b>这套方案现在走到哪一步了、还差什么才能交给客户</b>。
 *
 * <p>财务视角的数字（金额、毛利、折扣率）归方案列表页，这里只管交付进度 ——
 * 两类信息关注的人不同：财务看钱，设计/施工看「图传了没、点位布了没、设备绑了没」。
 * 混在一张卡片上，两类人都得在一堆无关数字里找自己那一列。
 *
 * @author 优码云
 */
@Slf4j
@Service
public class PlanDeliveryService {

    @Resource
    private PlanMapper planMapper;

    /**
     * 交付概览分页
     *
     * <p>部门范围的处理与成本页一致：超管看全租户，普通账号看「本部门 + 所有下级」，
     * 未挂部门的账号按 dept=0 收束 —— 不能让「没配部门」变成权限最大。
     */
    public PageResult<PlanDeliveryRespVO> getDeliveryPage(PlanPageReqVO reqVO) {
        Long tenantId = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId();
        Long scopeDeptId = DeptScopeUtils.resolveScopeDeptId(null);
        List<Long> deptIds;
        if (scopeDeptId != null) {
            deptIds = DeptScopeUtils.getDescendantIdsCached(scopeDeptId);
        } else {
            deptIds = DeptScopeUtils.isSuperAdmin()
                    ? List.of() : DeptScopeUtils.getDescendantIdsCached(0L);
        }

        // 显式带 tenantId 的聚合查询走 executeIgnore：拦截器改写 + 手写条件同时存在时，
        // 拦截器那一层是「额外保险」，真正的口径由参数决定，避免两边不一致时出现空结果
        Long total = TenantUtils.executeIgnore(() -> planMapper.selectDeliveryCount(
                tenantId, deptIds, reqVO.getCustomerId(),
                reqVO.getName(), reqVO.getPlanNo(), reqVO.getProjectName(), reqVO.getStatus()));
        if (total == null || total == 0) {
            return PageResult.empty();
        }

        int pageNo = reqVO.getPageNo() == null || reqVO.getPageNo() < 1 ? 1 : reqVO.getPageNo();
        int pageSize = reqVO.getPageSize() == null || reqVO.getPageSize() < 1 ? 12 : reqVO.getPageSize();
        int offset = (pageNo - 1) * pageSize;

        List<PlanDeliveryRespVO> rows = TenantUtils.executeIgnore(() -> planMapper.selectDeliveryRows(
                tenantId, deptIds, reqVO.getCustomerId(),
                reqVO.getName(), reqVO.getPlanNo(), reqVO.getProjectName(), reqVO.getStatus(),
                pageSize, offset));
        rows.forEach(this::fillStage);
        return new PageResult<>(rows, total);
    }

    /**
     * 把五个计数压成一个阶段 + 一句「还差什么」
     *
     * <p>前端不自己算这个判断：前后端各写一套，迟早出现
     * 「后端认为已绑定、卡片显示未布点」，而且这种矛盾不会报错，只能靠人发现。
     */
    void fillStage(PlanDeliveryRespVO vo) {
        int room = nz(vo.getRoomCount());
        int item = nz(vo.getItemCount());
        int placed = nz(vo.getPlacedCount());
        int bound = nz(vo.getBoundCount());
        int share = nz(vo.getShareCount());
        boolean hasImage = vo.getFloorplanUrl() != null && !vo.getFloorplanUrl().isBlank();

        int stage;
        String name;
        String todo = null;

        if (!hasImage) {
            stage = 0;
            name = "待传图";
            todo = "还没上传户型图";
        } else if (room == 0 || placed == 0) {
            stage = 1;
            name = "已传图";
            todo = room == 0 ? "还没划分房间" : "房间有了，还没放点位";
        } else if (placed < item) {
            // 有明细但没放到图上：这类点位在分享页与 PDF 里都不会出现，
            // 不点出来，用户会以为「我明明配了 22 个」
            stage = 2;
            name = "已布点";
            todo = (item - placed) + " 个点位还没放到图上";
        } else if (bound < placed) {
            stage = 2;
            name = "已布点";
            todo = (placed - bound) + " 个点位还没绑设备";
        } else {
            // 图、房间、点位、设备都齐了，能不能给客户看就看链接发出去没
            stage = share > 0 ? 4 : 3;
            name = share > 0 ? "已分享" : "已绑设备";
            if (share == 0) {
                todo = "设备齐了，可以生成分享链接发给客户";
            }
        }

        vo.setStage(stage);
        vo.setStageName(name);
        vo.setTodo(todo);
    }

    private static int nz(Integer v) {
        return v == null ? 0 : v;
    }
}
