/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.search;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.search.vo.GlobalSearchItemVO;
import cn.iocoder.yudao.module.saas.controller.admin.search.vo.GlobalSearchRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.search.CustomerSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.search.ProductSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.search.ProjectSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.search.ProjectTaskSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.search.ReceptionSearchMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 全局搜索服务实现。
 *
 * <p>权限与数据范围双保险：类型级权限不通过则完全不查询；部门 / 租户范围在各 Mapper 内收束。
 * 手机号只以掩码形式出参。</p>
 */
@Service
public class GlobalSearchServiceImpl implements GlobalSearchService {

    private static final String PERM_CUSTOMER = "saas:customer:query";
    private static final String PERM_PROJECT = "saas:project:query";
    private static final String PERM_PRODUCT = "saas:product:query";

    private static final int DEFAULT_LIMIT = 10;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 20;

    @Resource
    private CustomerSearchMapper customerSearchMapper;
    @Resource
    private ProductSearchMapper productSearchMapper;
    @Resource
    private ProjectSearchMapper projectSearchMapper;
    @Resource
    private ReceptionSearchMapper receptionSearchMapper;
    @Resource
    private ProjectTaskSearchMapper projectTaskSearchMapper;
    @Resource
    private PermissionApi permissionApi;

    @Override
    public GlobalSearchRespVO globalSearch(String keyword, Integer limit) {
        String kw = keyword == null ? "" : keyword.trim();
        int perTypeLimit = clampLimit(limit);
        List<GlobalSearchItemVO> items = new ArrayList<>();
        boolean[] truncated = {false};

        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null || kw.isEmpty()) {
            return new GlobalSearchRespVO(kw, false, items);
        }

        if (hasPermission(userId, PERM_CUSTOMER)) {
            List<CustomerDO> list = customerSearchMapper.searchByKeyword(kw, perTypeLimit);
            truncated[0] |= list.size() >= perTypeLimit;
            list.forEach(c -> items.add(toCustomerItem(c)));
        }
        if (hasPermission(userId, PERM_PRODUCT)) {
          // 与产品列表一致：关掉租户拦截器，由 SQL 的 (本租户 OR 公开) 控制可见性
          List<ProductDO> list = TenantUtils.executeIgnore(
                  () -> productSearchMapper.searchByKeyword(kw, perTypeLimit));
          truncated[0] |= list.size() >= perTypeLimit;
          list.forEach(p -> items.add(toProductItem(p)));
        }
        if (hasPermission(userId, PERM_PROJECT)) {
            List<ProjectDO> projects = projectSearchMapper.searchByKeyword(kw, perTypeLimit);
            truncated[0] |= projects.size() >= perTypeLimit;
            Map<Long, String> customerNames = loadCustomerNames(
                    projects.stream().map(ProjectDO::getCustomerId).filter(Objects::nonNull).collect(Collectors.toSet()));
            projects.forEach(p -> items.add(toProjectItem(p, customerNames)));

            List<ProjectTaskDO> tasks = projectTaskSearchMapper.searchByKeyword(kw, perTypeLimit);
            truncated[0] |= tasks.size() >= perTypeLimit;
            appendTaskItems(tasks, items);
        }
        if (hasPermission(userId, PERM_CUSTOMER)) {
            List<ReceptionDO> list = receptionSearchMapper.searchByKeyword(kw, perTypeLimit);
            truncated[0] |= list.size() >= perTypeLimit;
            list.forEach(r -> items.add(toReceptionItem(r)));
        }

        return new GlobalSearchRespVO(kw, truncated[0], items);
    }

    private int clampLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        return Math.max(MIN_LIMIT, Math.min(MAX_LIMIT, limit));
    }

    private boolean hasPermission(Long userId, String code) {
        try {
            return permissionApi.hasAnyPermissions(userId, code);
        } catch (Exception e) {
            // 无登录上下文 / 权限服务异常时按无权限处理，宁可收窄不越权
            return false;
        }
    }

    private Map<Long, String> loadCustomerNames(Set<Long> customerIds) {
        if (customerIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CustomerDO> customers = customerSearchMapper.selectBatchIds(customerIds);
        // 收窄到可见部门：批量按 id 回查绕过了 Mapper 层的部门过滤，
        // 这里再按数据范围剔出范围外客户，避免在项目副标题里暴露其他门店的客户名称
        return customers.stream()
                .filter(c -> isDeptVisible(c.getDeptId()))
                .collect(Collectors.toMap(CustomerDO::getId,
                        c -> c.getName() != null ? c.getName() : c.getCompanyName(), (a, b) -> a));
    }

    private GlobalSearchItemVO toCustomerItem(CustomerDO c) {
        String title = c.getName() != null && !c.getName().isBlank() ? c.getName() : c.getCompanyName();
        String subtitle = joinNonBlank(c.getCustomerNo(), maskPhone(c.getPhone()));
        String route = "/customer/customer?id=" + c.getId();
        return new GlobalSearchItemVO("customer", String.valueOf(c.getId()), title, subtitle, route, "ep:user-filled");
    }

    private GlobalSearchItemVO toProductItem(ProductDO p) {
        String subtitle = joinNonBlank(p.getModel(), p.getBarcode());
        String route = "/product/product?id=" + p.getId();
        return new GlobalSearchItemVO("product", String.valueOf(p.getId()), p.getName(), subtitle, route, "ep:goods");
    }

    private GlobalSearchItemVO toProjectItem(ProjectDO p, Map<Long, String> customerNames) {
        String customerName = p.getCustomerId() == null ? null : customerNames.get(p.getCustomerId());
        String subtitle = joinNonBlank(p.getProjectNo(), customerName);
        String route = "/project/list?overview=" + p.getId();
        return new GlobalSearchItemVO("project", String.valueOf(p.getId()), p.getName(), subtitle, route, "ep:office-building");
    }

    private GlobalSearchItemVO toReceptionItem(ReceptionDO r) {
        String title = r.getCustomerName();
        String subtitle = joinNonBlank(r.getReceptionNo(), maskPhone(r.getMobile()));
        String route = "/customer/reception?id=" + r.getId();
        return new GlobalSearchItemVO("reception", String.valueOf(r.getId()), title, subtitle, route, "ep:chat-dot-round");
    }

    /**
     * 任务按项目归并：一个项目只出一条，直达项目时间轴，避免任务矩阵刷屏。
     */
    private void appendTaskItems(List<ProjectTaskDO> tasks, List<GlobalSearchItemVO> items) {
        Map<Long, List<ProjectTaskDO>> byProject = tasks.stream()
                .filter(t -> t.getProjectId() != null)
                .collect(Collectors.groupingBy(ProjectTaskDO::getProjectId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, String> projectNames = loadProjectNames(byProject.keySet());
        byProject.forEach((projectId, taskList) -> {
            ProjectTaskDO first = taskList.get(0);
            String stage = first.getStageName();
            String title = joinNonBlank(stage, first.getAction());
            String subtitle = projectNames.get(projectId);
            String route = "/project/list?overview=" + projectId + "&tab=timeline";
            items.add(new GlobalSearchItemVO("task", String.valueOf(first.getId()), title, subtitle, route, "ep:operation"));
        });
    }

    private Map<Long, String> loadProjectNames(Set<Long> projectIds) {
        if (projectIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ProjectDO> projects = projectSearchMapper.selectBatchIds(projectIds);
        // 同 loadCustomerNames：只回填可见部门内的项目名称，范围外项目副标题留空
        return projects.stream()
                .filter(p -> isDeptVisible(p.getDeptId()))
                .collect(Collectors.toMap(ProjectDO::getId, ProjectDO::getName, (a, b) -> a));
    }

    /**
     * 部门可见性判断（读侧口径，与 {@link DeptScopeUtils#resolveRawDeptScope()} 同语义）。
     *
     * <p>不复用写侧 {@code assertSameDept}：写侧在「账号未挂部门」时直接抛异常，
     * 而这里是批量回填名称，需要的是读侧收束判断 —— 不能因为拿不到登录上下文就把
     * 历史空 deptId 数据也误剔掉。规则：</p>
     * <ul>
     *   <li>数据 deptId 为空（历史遗留）→ 仅超管 ALL 放行，非超管不可见（v1.1.2 收紧，与 assertSameDept 同口径）；</li>
     *   <li>超管 ALL（scope=null）→ 不限；</li>
     *   <li>其余 → 落在当前用户可见部门子树内才回填名称。</li>
     * </ul>
     */
    private boolean isDeptVisible(Long deptId) {
        if (deptId == null) {
            // v1.1.2：历史空 dept_id 数据只对超管 ALL 放行；非超管不可见（与 assertSameDept 同口径）
            return DeptScopeUtils.isSuperAdmin();
        }
        try {
            List<Long> scope = DeptScopeUtils.resolveRawDeptScope();
            return scope == null || scope.contains(deptId);
        } catch (Exception e) {
            // 读取范围失败：宁可收窄，不暴露其他门店名称
            return false;
        }
    }

    /**
     * 手机号脱敏：11 位保留前 3 后 4，中间 4 位掩码；其它长度只保留前 3 位；空值返回 null。
     */
    static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String p = phone.trim();
        if (p.length() == 11) {
            return p.substring(0, 3) + "****" + p.substring(7);
        }
        if (p.length() > 4) {
            return p.substring(0, 3) + "****";
        }
        return "****";
    }

    private static String joinNonBlank(String... parts) {
        List<String> list = new ArrayList<>();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                list.add(part.trim());
            }
        }
        return String.join(" · ", list);
    }
}
