/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceBindInstanceReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceProjectOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceTreeRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceInstanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.*;

/**
 * 部署空间树 Service 实现
 *
 * 这棵树只有一个"不变量"要守住：**path 与 level 永远和 parent_id 一致**。
 * 一旦漂移，按 path 前缀查子树就会漏节点或多节点，而这种错不会报错，只会悄悄少查几间房。
 * 所以所有写路径的地方都收在 createSpace / updateSpace 两处，别的地方不许改 path。
 *
 * 层级约定：
 *   根节点 parent_id = 0，level = 1，path = /{自己id}/；
 *   非根节点 level = 父.level + 1，path = 父.path + {自己id}/；
 *   level 上限 5，超过报 SPACE_DEPTH_EXCEEDED。
 */
@Service
@Validated
@Slf4j
public class SpaceServiceImpl implements SpaceService {

    /** 层级上限：城市 → 楼栋 → 楼层 → 房间 → 其他，再深人也不会这么叫 */
    private static final int MAX_LEVEL = 5;
    /** 根节点的 parent_id 约定值（不是 null，唯一索引包含 parent_id，全用 0 更省心） */
    private static final long ROOT_PARENT_ID = 0L;

    /** 空间类型：1 城市 2 楼栋 3 楼层 4 房间 9 其他 */
    private static final Map<Integer, String> SPACE_TYPE_NAMES = Map.of(
            1, "城市",
            2, "楼栋",
            3, "楼层",
            4, "房间",
            9, "其他");

    @Resource
    private SpaceMapper spaceMapper;
    @Resource
    private SpaceInstanceMapper spaceInstanceMapper;

    // ==================== 增删改查 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSpace(SpaceSaveReqVO reqVO) {
        Long projectId = reqVO.getProjectId();
        if (projectId == null) {
            throw exception(SPACE_PROJECT_REQUIRED);
        }
        validateSpaceType(reqVO.getSpaceType());

        long parentId = reqVO.getParentId() == null ? ROOT_PARENT_ID : reqVO.getParentId();
        String parentPath = "";
        int level = 1;
        if (parentId != ROOT_PARENT_ID) {
            SpaceDO parent = validateSpaceExists(parentId);
            // 父级必须是同一个项目：跨项目拼树会让「项目概览」把别人家的房间算进来
            if (!projectId.equals(parent.getProjectId())) {
                throw exception(SPACE_CROSS_PROJECT);
            }
            parentPath = parent.getPath();
            level = parent.getLevel() + 1;
            if (level > MAX_LEVEL) {
                throw exception(SPACE_DEPTH_EXCEEDED, level);
            }
        }

        String name = reqVO.getName().trim();
        validateSiblingNameUnique(projectId, parentId, name, null);

        SpaceDO space = new SpaceDO();
        space.setProjectId(projectId);
        space.setParentId(parentId);
        space.setName(name);
        space.setSpaceType(reqVO.getSpaceType());
        space.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        space.setRemark(reqVO.getRemark());
        // level 可以先算好，path 必须等 id 出来才能拼（id 是插入时 ASSIGN_ID 生成的）
        space.setLevel(level);
        space.setPath("");
        spaceMapper.insert(space);

        // 第二笔 update 补 path：插入前拿不到雪花 id，只能这样。
        // 同一事务里，外部读不到中间那个 path 为空的状态。
        space.setPath(buildPath(parentPath, space.getId()));
        SpaceDO pathUpdate = new SpaceDO();
        pathUpdate.setId(space.getId());
        pathUpdate.setPath(space.getPath());
        spaceMapper.updateById(pathUpdate);
        return space.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSpace(SpaceSaveReqVO reqVO) {
        SpaceDO old = validateSpaceExists(reqVO.getId());
        Long projectId = reqVO.getProjectId() == null ? old.getProjectId() : reqVO.getProjectId();
        // 不改允许换项目：换项目等于把这棵子树搬到别人家，实例归属、统计口径全要重算，
        // 目前没有这个业务场景，直接拒掉比做一半更安全。
        if (!projectId.equals(old.getProjectId())) {
            throw exception(SPACE_CROSS_PROJECT);
        }
        validateSpaceType(reqVO.getSpaceType());

        long newParentId = reqVO.getParentId() == null ? ROOT_PARENT_ID : reqVO.getParentId();
        String name = reqVO.getName().trim();
        validateSiblingNameUnique(projectId, newParentId, name, old.getId());

        int oldLevel = old.getLevel() == null ? 1 : old.getLevel();
        String oldPath = old.getPath() == null ? "" : old.getPath();

        // 位置没变：只更新展示字段，不碰 path / level
        if (newParentId == old.getParentId()) {
            SpaceDO updateObj = new SpaceDO();
            updateObj.setId(old.getId());
            updateObj.setName(name);
            updateObj.setSpaceType(reqVO.getSpaceType());
            updateObj.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
            updateObj.setRemark(reqVO.getRemark());
            spaceMapper.updateById(updateObj);
            return;
        }

        // ---- 换父级 ----
        String newParentPath = "";
        int newLevel = 1;
        if (newParentId != ROOT_PARENT_ID) {
            SpaceDO newParent = validateSpaceExists(newParentId);
            if (!projectId.equals(newParent.getProjectId())) {
                throw exception(SPACE_CROSS_PROJECT);
            }
            // 不能挂到自己身上，也不能挂到自己的子孙下面（会形成环，树就永远遍历不完）
            if (newParentId == old.getId() || newParent.getPath().startsWith(oldPath)) {
                throw exception(SPACE_PARENT_INVALID);
            }
            newParentPath = newParent.getPath();
            newLevel = newParent.getLevel() + 1;
        }
        if (newLevel > MAX_LEVEL) {
            throw exception(SPACE_DEPTH_EXCEEDED, newLevel);
        }
        String newPath = buildPath(newParentPath, old.getId());

        SpaceDO updateObj = new SpaceDO();
        updateObj.setId(old.getId());
        updateObj.setParentId(newParentId);
        updateObj.setName(name);
        updateObj.setSpaceType(reqVO.getSpaceType());
        updateObj.setSort(reqVO.getSort() == null ? 0 : reqVO.getSort());
        updateObj.setRemark(reqVO.getRemark());
        updateObj.setPath(newPath);
        updateObj.setLevel(newLevel);
        spaceMapper.updateById(updateObj);

        // ---- 递归更新子孙的 path / level ----
        // 这一步最容易漏：只改自己的 path，子孙还带着旧前缀，
        // 之后按新 path 前缀查子树就一个子节点都查不到（而且不报错）。
        //
        // 做法：把「自己旧 path」当本子树的前缀，一次性捞出所有子孙（含自己），
        // 子孙的新 path = 自己的新 path + 子孙 path 去掉旧前缀剩下的那段。
        // 例：自己 /1/5/ 搬到 /1/9/ 下 → 新 path /1/9/5/，
        //     子孙 /1/5/7/ 的剩余段是 7/ → 新 path /1/9/5/7/。
        //
        // oldPath 为空说明这一行是手工塞进库的脏数据（正常写入一定有 path）：
        // 此时前缀是空串，LIKE '%' 会匹配全表，一搬就改坏整棵树 —— 直接跳过子孙更新。
        int levelDelta = newLevel - oldLevel;
        int moved = 0;
        if (oldPath.isEmpty()) {
            log.warn("[updateSpace] 空间 {} 的 path 为空，跳过子孙 path 更新，请检查这条脏数据", old.getId());
        } else {
            List<SpaceDO> subtree = spaceMapper.selectListByPathPrefix(oldPath);
            for (SpaceDO descendant : subtree) {
                if (descendant.getId().equals(old.getId())) {
                    continue; // 自己已经更新过
                }
                int descendantLevel = (descendant.getLevel() == null ? oldLevel : descendant.getLevel()) + levelDelta;
                if (descendantLevel > MAX_LEVEL) {
                    // 整棵子树一起搬，任何一层超限都不能搬，否则树里会出现第 6 层
                    throw exception(SPACE_DEPTH_EXCEEDED, descendantLevel);
                }
                SpaceDO descendantUpdate = new SpaceDO();
                descendantUpdate.setId(descendant.getId());
                descendantUpdate.setPath(newPath + descendant.getPath().substring(oldPath.length()));
                descendantUpdate.setLevel(descendantLevel);
                spaceMapper.updateById(descendantUpdate);
                moved++;
            }
        }
        log.info("[updateSpace] 空间 {} 从 parent={} 移到 parent={}，同步更新 {} 个子孙的 path",
                old.getId(), old.getParentId(), newParentId, moved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSpace(Long id) {
        validateSpaceExists(id);
        // 守卫一：还有子空间。物理删父级会把子节点变成孤儿（parent_id 指向不存在的行），
        // 树页面上直接消失，用户会以为数据丢了。
        Long children = spaceMapper.selectCountByParentId(id);
        if (children != null && children > 0) {
            throw exception(SPACE_HAS_CHILDREN, children);
        }
        // 守卫二：还挂着 HA 实例。删了空间，实例的 space_id 就指向不存在的行，
        // 那台 HA 从此在树上看不见，但还在跑 —— 比报错难查得多。
        Long instances = spaceInstanceMapper.selectInstanceCountBySpaceId(id);
        if (instances != null && instances > 0) {
            throw exception(SPACE_HAS_INSTANCES, instances);
        }
        spaceMapper.deleteById(id);
    }

    @Override
    public SpaceRespVO getSpace(Long id) {
        SpaceDO space = validateSpaceExists(id);
        Map<Long, Integer> instanceCount = new HashMap<>();
        Map<Long, Integer> deviceCount = new HashMap<>();
        fillDirectCounts(space.getProjectId(), instanceCount, deviceCount);
        return toRespVO(space, instanceCount, deviceCount);
    }

    @Override
    public List<SpaceRespVO> getSpaceList(Long projectId) {
        requireProjectId(projectId);
        List<SpaceDO> spaces = spaceMapper.selectListByProjectId(projectId);
        Map<Long, Integer> instanceCount = new HashMap<>();
        Map<Long, Integer> deviceCount = new HashMap<>();
        fillDirectCounts(projectId, instanceCount, deviceCount);
        List<SpaceRespVO> result = new ArrayList<>(spaces.size());
        for (SpaceDO space : spaces) {
            result.add(toRespVO(space, instanceCount, deviceCount));
        }
        return result;
    }

    @Override
    public List<SpaceTreeRespVO> getSpaceTree(Long projectId) {
        requireProjectId(projectId);
        List<SpaceDO> spaces = spaceMapper.selectListByProjectId(projectId);
        Map<Long, Integer> instanceCount = new HashMap<>();
        Map<Long, Integer> deviceCount = new HashMap<>();
        fillDirectCounts(projectId, instanceCount, deviceCount);
        return buildTree(spaces, instanceCount, deviceCount);
    }

    // ==================== 实例归属 ====================

    @Override
    public List<SpaceRespVO> getInstanceSummary(Long projectId) {
        requireProjectId(projectId);
        List<SpaceDO> spaces = spaceMapper.selectListByProjectId(projectId);
        List<Map<String, Object>> instances = spaceInstanceMapper.selectInstanceListByProjectId(projectId);

        // 实例 → 它挂在哪个空间；再按实例分组数设备，最后按空间汇总
        Map<Long, Long> instanceSpace = new HashMap<>();
        List<Long> instanceIds = new ArrayList<>(instances.size());
        for (Map<String, Object> row : instances) {
            Long instanceId = toLong(row.get("id"));
            instanceIds.add(instanceId);
            instanceSpace.put(instanceId, toLong(row.get("spaceId")));
        }
        Map<Long, Integer> deviceCountByInstance = loadDeviceCountByInstance(instanceIds, false);

        List<SpaceRespVO> result = new ArrayList<>(spaces.size());
        for (SpaceDO space : spaces) {
            int instanceTotal = 0;
            int deviceTotal = 0;
            // 含子孙：点「1 楼」时想知道这一层一共几台 HA、几台设备，
            // 而不是只算直接挂在楼层节点上的那台。
            for (Map.Entry<Long, Long> entry : instanceSpace.entrySet()) {
                Long spaceId = entry.getValue();
                if (spaceId == null) {
                    continue; // 项目级实例不属于任何空间
                }
                SpaceDO owner = findById(spaces, spaceId);
                if (owner == null || owner.getPath() == null) {
                    continue;
                }
                if (owner.getPath().startsWith(space.getPath())) {
                    instanceTotal++;
                    deviceTotal += deviceCountByInstance.getOrDefault(entry.getKey(), 0);
                }
            }
            SpaceRespVO vo = toRespVO(space, null, null);
            vo.setInstanceCount(instanceTotal);
            vo.setDeviceCount(deviceTotal);
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> getSpaceInstances(Long spaceId, Long projectId) {
        List<Map<String, Object>> rows;
        Map<Long, String> spaceNames = new HashMap<>();
        if (spaceId != null) {
            SpaceDO space = validateSpaceExists(spaceId);
            // path 前缀匹配自带「含自己」，不用再单独加 spaceId
            List<SpaceDO> subtree = spaceMapper.selectListByPathPrefix(space.getPath());
            Set<Long> spaceIds = new LinkedHashSet<>();
            for (SpaceDO node : subtree) {
                spaceIds.add(node.getId());
                spaceNames.put(node.getId(), node.getName());
            }
            rows = spaceIds.isEmpty()
                    ? new ArrayList<>()
                    : spaceInstanceMapper.selectInstanceListBySpaceIds(spaceIds);
        } else if (projectId != null) {
            rows = spaceInstanceMapper.selectInstanceListByProjectId(projectId);
            for (Map<String, Object> row : rows) {
                Long ownerId = toLong(row.get("spaceId"));
                if (ownerId != null && !spaceNames.containsKey(ownerId)) {
                    SpaceDO owner = spaceMapper.selectById(ownerId);
                    spaceNames.put(ownerId, owner == null ? null : owner.getName());
                }
            }
        } else {
            throw invalidParamException("spaceId 与 projectId 至少要传一个");
        }

        // 补上空间名，前端列表不用再拿 id 去查一次（项目级实例 spaceName 为空）
        for (Map<String, Object> row : rows) {
            Long ownerId = toLong(row.get("spaceId"));
            row.put("spaceName", ownerId == null ? null : spaceNames.get(ownerId));
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindInstance(SpaceBindInstanceReqVO reqVO) {
        Long instanceId = reqVO.getInstanceId();
        Long projectId = reqVO.getProjectId();
        if (projectId == null) {
            throw exception(SPACE_PROJECT_REQUIRED);
        }
        Long exists = spaceInstanceMapper.selectInstanceCountById(instanceId);
        if (exists == null || exists == 0) {
            throw exception(INSTANCE_NOT_EXISTS);
        }
        if (reqVO.getSpaceId() != null) {
            SpaceDO space = validateSpaceExists(reqVO.getSpaceId());
            // 空间必须属于入参项目：否则会出现「实例挂在 A 项目，空间是 B 项目的」，
            // 两个项目的概览都会算错
            if (!projectId.equals(space.getProjectId())) {
                throw exception(SPACE_CROSS_PROJECT);
            }
        }
        int updated = spaceInstanceMapper.updateInstanceBinding(instanceId, projectId, reqVO.getSpaceId());
        if (updated == 0) {
            // 查得到但改不动：要么被别的租户挡了，要么刚好被删，按不存在处理
            throw exception(INSTANCE_NOT_EXISTS);
        }
    }

    // ==================== 项目概览 ====================

    @Override
    public SpaceProjectOverviewRespVO getProjectOverview(Long projectId) {
        requireProjectId(projectId);
        List<SpaceDO> spaces = spaceMapper.selectListByProjectId(projectId);
        List<Map<String, Object>> instances = spaceInstanceMapper.selectInstanceListByProjectId(projectId);

        SpaceProjectOverviewRespVO vo = new SpaceProjectOverviewRespVO();
        vo.setProjectId(projectId);
        vo.setSpaceCount(spaces.size());
        int city = 0, building = 0, floor = 0, room = 0, other = 0;
        for (SpaceDO space : spaces) {
            Integer type = space.getSpaceType();
            switch (type == null ? -1 : type) {
                case 1 -> city++;
                case 2 -> building++;
                case 3 -> floor++;
                case 4 -> room++;
                default -> other++;
            }
        }
        vo.setCityCount(city);
        vo.setBuildingCount(building);
        vo.setFloorCount(floor);
        vo.setRoomCount(room);
        vo.setOtherCount(other);

        // 实例：总数 / 在线 / 项目级
        int projectLevel = 0, online = 0;
        List<Long> instanceIds = new ArrayList<>(instances.size());
        Set<Long> instanceSpaceIds = new LinkedHashSet<>();
        for (Map<String, Object> row : instances) {
            instanceIds.add(toLong(row.get("id")));
            Long ownerId = toLong(row.get("spaceId"));
            if (ownerId == null) {
                projectLevel++;
            } else {
                instanceSpaceIds.add(ownerId);
            }
            if (toInt(row.get("status")) == 1) {
                online++;
            }
        }
        vo.setInstanceCount(instances.size());
        vo.setOnlineInstanceCount(online);
        vo.setProjectLevelInstanceCount(projectLevel);

        // 设备：按实例归属统计，不看 iot_device.project_id（那是早期手工关联留下的，可能不准）
        Map<Long, Integer> deviceCountByInstance = loadDeviceCountByInstance(instanceIds, false);
        Map<Long, Integer> onlineDeviceByInstance = loadDeviceCountByInstance(instanceIds, true);
        int deviceTotal = 0, onlineDeviceTotal = 0;
        for (Long instanceId : instanceIds) {
            deviceTotal += deviceCountByInstance.getOrDefault(instanceId, 0);
            onlineDeviceTotal += onlineDeviceByInstance.getOrDefault(instanceId, 0);
        }
        vo.setDeviceCount(deviceTotal);
        vo.setOnlineDeviceCount(onlineDeviceTotal);

        // 没被任何实例覆盖的房间：有项目级实例时整店都被覆盖，直接 0
        int uncovered = 0;
        if (projectLevel == 0) {
            Map<Long, SpaceDO> spaceMap = new HashMap<>();
            for (SpaceDO space : spaces) {
                spaceMap.put(space.getId(), space);
            }
            List<String> coverPrefixes = new ArrayList<>();
            for (Long spaceId : instanceSpaceIds) {
                SpaceDO owner = spaceMap.get(spaceId);
                if (owner != null && owner.getPath() != null) {
                    coverPrefixes.add(owner.getPath());
                }
            }
            for (SpaceDO space : spaces) {
                if (space.getSpaceType() == null || space.getSpaceType() != 4 || space.getPath() == null) {
                    continue;
                }
                boolean covered = false;
                for (String prefix : coverPrefixes) {
                    if (space.getPath().startsWith(prefix)) {
                        covered = true;
                        break;
                    }
                }
                if (!covered) {
                    uncovered++;
                }
            }
        }
        vo.setUncoveredRoomCount(uncovered);
        return vo;
    }

    @Override
    public SpaceDO validateSpaceExists(Long id) {
        if (id == null) {
            throw exception(SPACE_NOT_EXISTS);
        }
        SpaceDO space = spaceMapper.selectById(id);
        if (space == null) {
            throw exception(SPACE_NOT_EXISTS);
        }
        return space;
    }

    // ==================== 内部工具 ====================

    /**
     * 拼物化路径
     *
     * parentPath 为空 → /{id}/；否则父.path 已经以 / 结尾，直接接上 id 和结尾斜杠。
     * 结尾斜杠不能省：前缀查询要用 /1/5/ 去匹配，否则 /1/50/ 会被 /1/5 误伤。
     */
    private static String buildPath(String parentPath, Long id) {
        String prefix = parentPath == null ? "" : parentPath;
        if (prefix.isEmpty() || !prefix.endsWith("/")) {
            prefix = prefix + "/";
        }
        return prefix + id + "/";
    }

    private void validateSpaceType(Integer spaceType) {
        if (spaceType == null || !SPACE_TYPE_NAMES.containsKey(spaceType)) {
            throw exception(SPACE_TYPE_INVALID);
        }
    }

    /** Map.of 是不可变集合，get(null) 会 NPE，所以先挡掉 null */
    private static String spaceTypeName(Integer spaceType) {
        return spaceType == null ? "其他" : SPACE_TYPE_NAMES.getOrDefault(spaceType, "其他");
    }

    private void validateSiblingNameUnique(Long projectId, Long parentId, String name, Long excludeId) {
        SpaceDO exists = spaceMapper.selectBySiblingName(projectId, parentId, name, excludeId);
        if (exists != null) {
            throw exception(SPACE_NAME_DUPLICATE, name);
        }
    }

    private static void requireProjectId(Long projectId) {
        if (projectId == null) {
            throw exception(SPACE_PROJECT_REQUIRED);
        }
    }

    /**
     * 每个空间**直属**的实例数 / 设备数
     *
     * 一次把项目下所有实例捞回来在内存里分组，不要每个节点查一次库 ——
     * 一棵几十个节点的树就是几十次往返，页面会明显卡。
     */
    private void fillDirectCounts(Long projectId,
                                  Map<Long, Integer> instanceCountBySpace,
                                  Map<Long, Integer> deviceCountBySpace) {
        List<Map<String, Object>> instances = spaceInstanceMapper.selectInstanceListByProjectId(projectId);
        List<Long> instanceIds = new ArrayList<>(instances.size());
        Map<Long, Long> instanceSpace = new HashMap<>();
        for (Map<String, Object> row : instances) {
            Long instanceId = toLong(row.get("id"));
            Long spaceId = toLong(row.get("spaceId"));
            instanceIds.add(instanceId);
            instanceSpace.put(instanceId, spaceId);
            if (spaceId != null) {
                instanceCountBySpace.merge(spaceId, 1, Integer::sum);
            }
        }
        Map<Long, Integer> deviceCountByInstance = loadDeviceCountByInstance(instanceIds, false);
        for (Map.Entry<Long, Long> entry : instanceSpace.entrySet()) {
            if (entry.getValue() == null) {
                continue; // 项目级实例不记在某个空间头上
            }
            deviceCountBySpace.merge(entry.getValue(),
                    deviceCountByInstance.getOrDefault(entry.getKey(), 0), Integer::sum);
        }
    }

    /** 按实例数设备；onlineOnly=true 时只数 available = true 的 */
    private Map<Long, Integer> loadDeviceCountByInstance(List<Long> instanceIds, boolean onlineOnly) {
        Map<Long, Integer> result = new HashMap<>();
        if (instanceIds == null || instanceIds.isEmpty()) {
            return result;
        }
        List<Map<String, Object>> rows = onlineOnly
                ? spaceInstanceMapper.selectOnlineDeviceCountGroupByInstance(instanceIds)
                : spaceInstanceMapper.selectDeviceCountGroupByInstance(instanceIds);
        for (Map<String, Object> row : rows) {
            result.put(toLong(row.get("instanceId")), toInt(row.get("deviceCount")));
        }
        return result;
    }

    private static SpaceDO findById(List<SpaceDO> spaces, Long id) {
        for (SpaceDO space : spaces) {
            if (space.getId().equals(id)) {
                return space;
            }
        }
        return null;
    }

    private SpaceRespVO toRespVO(SpaceDO space,
                                 Map<Long, Integer> instanceCountBySpace,
                                 Map<Long, Integer> deviceCountBySpace) {
        SpaceRespVO vo = BeanUtils.toBean(space, SpaceRespVO.class);
        vo.setSpaceTypeName(spaceTypeName(space.getSpaceType()));
        vo.setInstanceCount(instanceCountBySpace == null ? 0
                : instanceCountBySpace.getOrDefault(space.getId(), 0));
        vo.setDeviceCount(deviceCountBySpace == null ? 0
                : deviceCountBySpace.getOrDefault(space.getId(), 0));
        return vo;
    }

    /**
     * 扁平列表 → 树
     *
     * 入参已经按 level / sort / id 排好序，用 LinkedHashMap 保住顺序，
     * 一次遍历按 parentId 挂到父节点上，不做递归查询。
     * parentId 指向不存在的行（父级被误删的脏数据）时按根节点处理，
     * 宁可多显示一个根，也不要让整棵子树「人间蒸发」。
     */
    private List<SpaceTreeRespVO> buildTree(List<SpaceDO> spaces,
                                            Map<Long, Integer> instanceCountBySpace,
                                            Map<Long, Integer> deviceCountBySpace) {
        Map<Long, SpaceTreeRespVO> nodeMap = new LinkedHashMap<>();
        for (SpaceDO space : spaces) {
            SpaceTreeRespVO node = BeanUtils.toBean(space, SpaceTreeRespVO.class);
            node.setSpaceTypeName(spaceTypeName(space.getSpaceType()));
            node.setInstanceCount(instanceCountBySpace.getOrDefault(space.getId(), 0));
            node.setDeviceCount(deviceCountBySpace.getOrDefault(space.getId(), 0));
            node.setChildren(new ArrayList<>());
            nodeMap.put(node.getId(), node);
        }
        List<SpaceTreeRespVO> roots = new ArrayList<>();
        for (SpaceTreeRespVO node : nodeMap.values()) {
            SpaceTreeRespVO parent = node.getParentId() == null ? null : nodeMap.get(node.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    /** PG 的 count(*) 回来是 Long，宽松转一下，别直接强转 (Long) */
    private static Long toLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static int toInt(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

}
