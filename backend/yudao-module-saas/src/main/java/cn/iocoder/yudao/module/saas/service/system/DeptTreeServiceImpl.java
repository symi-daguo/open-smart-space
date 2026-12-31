/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptDetailRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptTreeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptUserRespVO;
import cn.iocoder.yudao.module.saas.dal.mysql.system.DeptTreeMapper;
import cn.iocoder.yudao.module.saas.enums.DataScopeEnum;
import cn.iocoder.yudao.module.saas.service.system.dto.DeptNodeDTO;
import cn.iocoder.yudao.module.saas.service.system.dto.DeptOverviewDTO;
import cn.iocoder.yudao.module.saas.service.system.dto.DeptUserDTO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import cn.iocoder.yudao.module.system.dal.redis.RedisKeyConstants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.OrgTreeErrorCode.*;

/**
 * 组织树 Service 实现
 *
 * <h3>写操作为什么要清 system 模块的部门缓存</h3>
 * 底座 {@code DeptServiceImpl} 把「某部门的所有子部门 id」放在 Redis
 * （{@link RedisKeyConstants#DEPT_CHILDREN_ID_LIST}）。这里直接操作 DeptMapper
 * 绕过了它，如果不 Evict，上游的部门管理页会读到旧的下级集合，
 * 表现为「改了上级，用户管理里的部门树还是老的」，只能等缓存过期。
 */
@Service
@Validated
@Slf4j
public class DeptTreeServiceImpl implements DeptTreeService {

    /**
     * 底座 system 模块的 DeptMapper。
     *
     * <p>字段名带业务前缀（orgDeptMapper），不用短名 deptMapper：
     * 本项目曾因两个模块存在同名 Mapper 字段，Spring 按名字注入时撞车导致启动失败。
     * 这里不加 {@code name=}，让它走「按类型」解析 —— 全项目只有一个 {@code DeptMapper}，
     * 按类型比按 bean 名字更不容易因为重命名而失效。
     */
    @Resource
    private DeptMapper orgDeptMapper;

    @Resource
    private DeptTreeMapper deptTreeMapper;

    // ==================== 读 ====================

    @Override
    @DataPermission(enable = false) // v1.1.2：手动按可见子树裁剪，避免框架部门规则二次过滤下级部门
    public List<DeptTreeRespVO> getDeptTree() {
        List<DeptNodeDTO> nodes = deptTreeMapper.selectNodeList();
        if (CollUtil.isEmpty(nodes)) {
            return Collections.emptyList();
        }
        // v1.1.2：对外组织树按当前登录人数据范围裁剪，非超管看不到其他门店节点；
        // 父节点不在范围内的可见节点，在裁剪后的集合里作为根节点重建。
        Set<Long> visible = visibleDeptIds();
        if (visible != null) {
            nodes = nodes.stream().filter(n -> visible.contains(n.getId())).collect(Collectors.toList());
            if (CollUtil.isEmpty(nodes)) {
                return Collections.emptyList();
            }
        }
        Map<Long, String> leaderNames = loadLeaderNames(nodes);

        // 先建 Map，再挂 children：两趟 O(n)，不需要递归函数，也不怕层级深
        Map<Long, DeptTreeRespVO> nodeMap = new LinkedHashMap<>(nodes.size());
        for (DeptNodeDTO node : nodes) {
            nodeMap.put(node.getId(), toTreeNode(node, leaderNames));
        }
        List<DeptTreeRespVO> roots = new ArrayList<>();
        for (DeptNodeDTO node : nodes) {
            DeptTreeRespVO current = nodeMap.get(node.getId());
            Long parentId = node.getParentId();
            DeptTreeRespVO parent = parentId == null ? null : nodeMap.get(parentId);
            if (parent == null) {
                // parent_id 为 0 / null / 指向已删除部门，都按顶层处理
                roots.add(current);
                continue;
            }
            if (parent.getChildren() == null) {
                parent.setChildren(new ArrayList<>());
            }
            parent.getChildren().add(current);
        }
        // 节点已按 sort, id 排序（SQL 里排的），按顺序挂树即得到顺序正确的 children
        if (roots.isEmpty()) {
            // 全员都挂在别人下面却找不到根，说明数据成环了：宁可在日志里喊一声，
            // 也不要静默返回空树让前端显示「暂无数据」
            log.error("[getDeptTree] 组织树无根节点，请检查 system_dept.parent_id 是否成环，共 {} 个部门", nodes.size());
        }
        return roots;
    }

    @Override
    @DataPermission(enable = false) // v1.1.2：手动按可见子树裁剪，避免框架部门规则二次过滤下级部门
    public DeptOverviewRespVO getOverview() {
        DeptOverviewRespVO vo = new DeptOverviewRespVO();
        Set<Long> visible = visibleDeptIds();
        if (visible == null) {
            // 超管 ALL：全量口径不变
            DeptOverviewDTO dto = deptTreeMapper.selectOverview();
            if (dto != null) {
                vo.setDeptCount(dto.getDeptCount());
                vo.setUserCount(dto.getUserCount());
                vo.setUnassignedUserCount(dto.getUnassignedUserCount());
            }
            return vo;
        }
        if (visible.isEmpty()) {
            // SELF / 未挂部门等无可见部门子树的安全口径：三项指标均为 0，不报全租户规模
            vo.setDeptCount(0L);
            vo.setUserCount(0L);
            vo.setUnassignedUserCount(0L);
            return vo;
        }
        // 非超管：部门数 / 员工数按可见部门子树收束；未分配人数属全局配置信息，不下发
        DeptOverviewDTO dto = deptTreeMapper.selectOverviewScoped(visible);
        if (dto != null) {
            vo.setDeptCount(dto.getDeptCount());
            vo.setUserCount(dto.getUserCount());
        }
        vo.setUnassignedUserCount(0L);
        return vo;
    }

    @Override
    @DataPermission(enable = false) // v1.1.2：手动按可见子树裁剪，避免框架部门规则二次过滤下级部门
    public DeptDetailRespVO getDeptDetail(Long deptId) {
        DeptDO dept = validateDeptExists(deptId);
        assertDeptVisible(dept.getId());
        DeptDetailRespVO vo = BeanUtils.toBean(dept, DeptDetailRespVO.class);
        vo.setAncestorPath(getAncestorPath(deptId));

        Long parentId = normalizeParentId(dept.getParentId());
        if (!DeptDO.PARENT_ID_ROOT.equals(parentId)) {
            DeptDO parent = orgDeptMapper.selectById(parentId);
            if (parent != null) {
                vo.setParentName(parent.getName());
                vo.setParentId(parent.getId());
            }
        } else {
            vo.setParentId(DeptDO.PARENT_ID_ROOT);
        }
        vo.setUserCount(deptTreeMapper.selectUserCountByDeptId(deptId));
        vo.setChildCount(orgDeptMapper.selectCountByParentId(deptId));
        // 递归下级数 = 集合大小 - 自己
        vo.setDescendantCount(Math.max(0, getDescendantIds(deptId).size() - 1));
        vo.setBusinessRefCount(deptTreeMapper.selectBusinessRefCount(deptId));
        if (dept.getLeaderUserId() != null) {
            vo.setLeaderName(loadNickname(dept.getLeaderUserId()));
        }
        return vo;
    }

    @Override
    @DataPermission(enable = false) // v1.1.2：手动按可见子树裁剪，避免框架部门规则二次过滤下级部门
    public List<DeptUserRespVO> getDeptUserList(Long deptId) {
        validateDeptExists(deptId);
        assertDeptVisible(deptId);
        List<DeptUserDTO> users = deptTreeMapper.selectUserListByDeptId(deptId);
        if (CollUtil.isEmpty(users)) {
            return Collections.emptyList();
        }
        return users.stream().map(u -> BeanUtils.toBean(u, DeptUserRespVO.class)).collect(Collectors.toList());
    }

    @Override
    @DataPermission(enable = false) // 数据范围解析依赖完整组织树，不能被框架部门规则二次裁剪，否则永远算不出下级
    public Set<Long> getDescendantIds(Long deptId) {
        if (deptId == null) {
            return Collections.emptySet();
        }
        List<Long> ids = deptTreeMapper.selectSelfAndDescendantIds(deptId);
        if (CollUtil.isEmpty(ids)) {
            // 部门不存在 / 已删除：仍然把自身还回去。
            // 调用方会拼 IN (...)，空列表会变成 IN () —— PG 直接语法错误，
            // 一个不该出现的脏数据不该把整个列表页打成 500。
            return Collections.singleton(deptId);
        }
        return new LinkedHashSet<>(ids);
    }

    @Override
    @DataPermission(enable = false) // v1.1.2：手动按可见子树裁剪，避免框架部门规则二次过滤下级部门
    public List<String> getAncestorPath(Long deptId) {
        if (deptId == null) {
            return Collections.emptyList();
        }
        assertDeptVisible(deptId);
        List<String> path = deptTreeMapper.selectAncestorNames(deptId);
        return path == null ? Collections.emptyList() : path;
    }

    /**
     * 对外（Controller）视角的部门及下级 id：再与当前用户可见部门集合取交集，
     * 防止借 descendant-ids 接口探测范围外部门。内部成环校验仍用 {@link #getDescendantIds} 全量集合。
     */
    @Override
    @DataPermission(enable = false) // v1.1.2：手动按可见子树裁剪，避免框架部门规则二次过滤下级部门
    public Set<Long> getScopedDescendantIds(Long deptId) {
        Set<Long> full = getDescendantIds(deptId);
        Set<Long> visible = visibleDeptIds();
        if (visible == null) {
            return full;
        }
        Set<Long> scoped = new LinkedHashSet<>(full);
        scoped.retainAll(visible);
        return scoped;
    }

    /** 可见部门 id 集合；返回 null 表示不限（超管 ALL） */
    private Set<Long> visibleDeptIds() {
        DataScopeEnum scope = DeptScopeUtils.getCurrentScope();
        if (scope == DataScopeEnum.ALL) {
            return null;
        }
        if (scope == DataScopeEnum.SELF) {
            // SELF 无可见部门子树：组织规模属部门级信息，不下发；与 getOverview 空口径一致
            return Collections.emptySet();
        }
        List<Long> scopeIds = DeptScopeUtils.resolveRawDeptScope();
        return scopeIds == null ? Collections.emptySet() : new LinkedHashSet<>(scopeIds);
    }

    /** 部门直读可见性校验：范围外部门走业务错误码 DEPT_NOT_IN_SCOPE */
    private void assertDeptVisible(Long deptId) {
        Set<Long> visible = visibleDeptIds();
        if (visible == null) {
            return;
        }
        if (deptId == null || !visible.contains(deptId)) {
            throw exception(DEPT_NOT_IN_SCOPE);
        }
    }

    // ==================== 写 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = RedisKeyConstants.DEPT_CHILDREN_ID_LIST, allEntries = true)
    public Long createDept(DeptSaveReqVO reqVO) {
        Long parentId = normalizeParentId(reqVO.getParentId());
        validateParentExists(parentId);
        String name = reqVO.getName().trim();
        validateNameUnique(null, parentId, name);

        DeptDO dept = new DeptDO();
        dept.setName(name);
        dept.setParentId(parentId);
        dept.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        dept.setLeaderUserId(reqVO.getLeaderUserId());
        dept.setPhone(reqVO.getPhone());
        dept.setEmail(reqVO.getEmail());
        // 默认启用：新建出来就停用，用户会以为没建成功
        dept.setStatus(reqVO.getStatus() == null ? 0 : reqVO.getStatus());
        orgDeptMapper.insert(dept);
        return dept.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = RedisKeyConstants.DEPT_CHILDREN_ID_LIST, allEntries = true)
    public void updateDept(DeptSaveReqVO reqVO) {
        if (reqVO.getId() == null) {
            throw exception(DEPT_ID_INVALID);
        }
        DeptDO exist = validateDeptExists(reqVO.getId());
        Long parentId = normalizeParentId(reqVO.getParentId());
        // 即使前端从 update 里夹带上父级变更，也要过防成环校验
        if (!parentId.equals(normalizeParentId(exist.getParentId()))) {
            validateMove(reqVO.getId(), parentId);
        }
        String name = reqVO.getName().trim();
        validateNameUnique(reqVO.getId(), parentId, name);

        DeptDO updateObj = new DeptDO();
        updateObj.setId(reqVO.getId());
        updateObj.setName(name);
        updateObj.setParentId(parentId);
        updateObj.setSort(reqVO.getSort());
        // 负责人允许清空。前端清空时提交 0（不是 null），这里归一为空；
        // 且不能只靠 updateById —— MyBatis-Plus 默认跳过 null 列，
        // 那样「清空负责人」会提示成功但库里仍是原值。所以清空走下面那条显式 set。
        boolean clearLeader = reqVO.getLeaderUserId() == null || reqVO.getLeaderUserId() == 0L;
        if (!clearLeader) {
            updateObj.setLeaderUserId(reqVO.getLeaderUserId());
        }
        updateObj.setPhone(reqVO.getPhone());
        updateObj.setEmail(reqVO.getEmail());
        updateObj.setStatus(reqVO.getStatus());
        orgDeptMapper.updateById(updateObj);
        if (clearLeader) {
            orgDeptMapper.update(null, new LambdaUpdateWrapper<DeptDO>()
                    .eq(DeptDO::getId, reqVO.getId())
                    .set(DeptDO::getLeaderUserId, null));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = RedisKeyConstants.DEPT_CHILDREN_ID_LIST, allEntries = true)
    public void deleteDept(Long deptId) {
        validateDeptExists(deptId);
        // 闸一：还有下级。先断子树，否则删掉父部门会让子部门 parent_id 指向不存在的行
        Long childCount = orgDeptMapper.selectCountByParentId(deptId);
        if (childCount != null && childCount > 0) {
            throw exception(DEPT_HAS_CHILDREN, childCount);
        }
        // 闸二：还有人挂在这个部门下。删了员工的 dept_id 会变成悬空值，
        // 数据范围解析时按「未挂部门」放行，等于给这些人开了全租户可见
        Long userCount = deptTreeMapper.selectUserCountByDeptId(deptId);
        if (userCount != null && userCount > 0) {
            throw exception(DEPT_HAS_USERS, userCount);
        }
        // 闸三：还有业务数据。删了部门，这些数据任何账号都查不到，也改不了
        Long businessRefCount = deptTreeMapper.selectBusinessRefCount(deptId);
        if (businessRefCount != null && businessRefCount > 0) {
            throw exception(DEPT_HAS_BUSINESS, businessRefCount);
        }
        orgDeptMapper.deleteById(deptId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = RedisKeyConstants.DEPT_CHILDREN_ID_LIST, allEntries = true)
    public void moveDept(Long deptId, Long newParentId) {
        validateDeptExists(deptId);
        Long parentId = normalizeParentId(newParentId);
        validateMove(deptId, parentId);

        DeptDO updateObj = new DeptDO();
        updateObj.setId(deptId);
        updateObj.setParentId(parentId);
        orgDeptMapper.updateById(updateObj);
    }

    // ==================== 校验 ====================

    /**
     * 防成环：新上级不能是自己，也不能是自己的下级
     *
     * <p>只判「自己」是不够的。A→B→C 的链上把 A 的上级改成 C，
     * 递归取下级就会在 A、B、C 之间转圈，任何按部门取数的接口都会挂住。
     *
     * @param parentId 已归一化（0 表示顶层）
     */
    private void validateMove(Long deptId, Long parentId) {
        if (DeptDO.PARENT_ID_ROOT.equals(parentId)) {
            return;
        }
        if (deptId.equals(parentId)) {
            throw exception(DEPT_MOVE_TO_SELF);
        }
        DeptDO parent = orgDeptMapper.selectById(parentId);
        if (parent == null) {
            throw exception(DEPT_PARENT_NOT_EXISTS);
        }
        if (getDescendantIds(deptId).contains(parentId)) {
            DeptDO self = orgDeptMapper.selectById(deptId);
            throw exception(DEPT_MOVE_TO_DESCENDANT, self == null ? String.valueOf(deptId) : self.getName(),
                    parent.getName());
        }
    }

    private void validateParentExists(Long parentId) {
        if (DeptDO.PARENT_ID_ROOT.equals(parentId)) {
            return;
        }
        if (orgDeptMapper.selectById(parentId) == null) {
            throw exception(DEPT_PARENT_NOT_EXISTS);
        }
    }

    private void validateNameUnique(Long id, Long parentId, String name) {
        // 不用 selectOne：MP 3.5 的 selectOne 走 selectCursor，PG 下偶发 statement 已关闭
        List<DeptDO> list = orgDeptMapper.selectList(new LambdaQueryWrapperX<DeptDO>()
                .eq(DeptDO::getParentId, parentId)
                .eq(DeptDO::getName, name)
                .last("LIMIT 1"));
        if (!list.isEmpty() && !Objects.equals(list.get(0).getId(), id)) {
            throw exception(DEPT_NAME_DUPLICATE, name);
        }
    }

    private DeptDO validateDeptExists(Long deptId) {
        if (deptId == null || deptId <= 0) {
            throw exception(DEPT_ID_INVALID);
        }
        DeptDO dept = orgDeptMapper.selectById(deptId);
        if (dept == null) {
            throw exception(DEPT_NOT_EXISTS);
        }
        return dept;
    }

    // ==================== 组装 ====================

    private DeptTreeRespVO toTreeNode(DeptNodeDTO node, Map<Long, String> leaderNames) {
        DeptTreeRespVO vo = BeanUtils.toBean(node, DeptTreeRespVO.class);
        if (node.getLeaderUserId() != null) {
            vo.setLeaderName(leaderNames.get(node.getLeaderUserId()));
        }
        // 库里可能是 NULL，前端 el-tree 的父级判断按 0 处理，统一抹平
        vo.setParentId(normalizeParentId(node.getParentId()));
        return vo;
    }

    private Map<Long, String> loadLeaderNames(List<DeptNodeDTO> nodes) {
        Set<Long> leaderIds = nodes.stream()
                .map(DeptNodeDTO::getLeaderUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (leaderIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<DeptUserDTO> users = deptTreeMapper.selectNicknamesByIds(leaderIds);
        if (CollUtil.isEmpty(users)) {
            return Collections.emptyMap();
        }
        return users.stream()
                .filter(u -> u.getId() != null)
                .collect(Collectors.toMap(DeptUserDTO::getId,
                        u -> u.getNickname() == null ? "" : u.getNickname(), (a, b) -> a));
    }

    private String loadNickname(Long userId) {
        List<DeptUserDTO> users = deptTreeMapper.selectNicknamesByIds(Collections.singleton(userId));
        return CollUtil.isEmpty(users) ? null : users.get(0).getNickname();
    }

    private static Long normalizeParentId(Long parentId) {
        return parentId == null || parentId < 0 ? DeptDO.PARENT_ID_ROOT : parentId;
    }
}
