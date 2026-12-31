/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantBatchReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantSaveReqVO;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Set;

/**
 * HA 实例的账号级授权 Service
 *
 * 除了授权管理本身，另外提供三个**权限判定**方法给别的模块调（设备 / 实例 / 场景 / 看板）。
 * 判权限这件事必须只有一个实现，否则「设备列表过滤用一套、开关设备校验用另一套」，
 * 迟早出现「看不到但能开关」这种自相矛盾的状态。
 */
public interface InstanceGrantService {

    /** 1 查看：看设备列表、看板、状态 */
    int LEVEL_VIEW = 1;
    /** 2 控制：额外能开关设备、下发场景 */
    int LEVEL_CONTROL = 2;
    /** 3 管理：额外能同步设备、改实例配置、生成 frp */
    int LEVEL_MANAGE = 3;

    // ==================== 授权管理 ====================

    Long createGrant(@Valid GrantSaveReqVO reqVO);

    void updateGrant(@Valid GrantSaveReqVO reqVO);

    void deleteGrant(Long id);

    PageResult<GrantRespVO> getGrantPage(GrantPageReqVO reqVO);

    /** 某实例的授权列表（含已过期，用 expired 标记） */
    List<GrantRespVO> getGrantListByInstance(Long instanceId);

    /** 某账号的授权列表（含已过期） */
    List<GrantRespVO> getGrantListByUser(Long userId);

    /**
     * 批量授权，返回新增 + 更新的条数（= 实例数 × 账号数）
     *
     * 幂等：已存在的 (实例, 账号) 更新级别而不是报错，
     * 否则「给 5 个人授 3 台实例」只要有一条历史授权整批就失败，管理员得先删再建。
     */
    Integer batchGrant(@Valid GrantBatchReqVO reqVO);

    /** 当前登录用户对某实例的权限探测，给前端隐藏按钮用 */
    GrantCheckRespVO check(Long instanceId);

    // ==================== 权限判定（给别的模块调） ====================

    /**
     * 当前用户能看见的实例 id 集合。
     *
     * 三态，调用方必须都处理：
     *   - null     不限权：超管，或该租户还没配过任何授权（升级前的老行为）；
     *   - 空集合   一个都看不见：配过授权，但这个账号一条有效的都没有；
     *   - 非空集合 只能看这些。
     *
     * 别把 null 当空集合处理 —— 那会让升级后所有数据一夜之间消失；
     * 也别把空集合当 null —— 那等于授权完全失效。
     */
    Set<Long> getAccessibleInstanceIds(Long userId);

    /** 能否访问（查看级及以上） */
    boolean canAccess(Long userId, Long instanceId);

    /** 能否控制（2 控制 或 3 管理） */
    boolean canControl(Long userId, Long instanceId);

    /**
     * 能否管理（仅 3 管理）
     *
     * 用于改实例配置、更新访问令牌、生成 frp 明文配置、删除实例这类操作。
     * 与 canControl 的区别：只有查看/控制授权的账号不能碰实例本身。
     */
    boolean canManage(Long userId, Long instanceId);

}
