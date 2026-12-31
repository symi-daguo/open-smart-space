/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceBindReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DevicePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceSyncRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceUpdateReqVO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface DeviceService {

    /**
     * 从 HA 同步设备实体到本地影子表
     *
     * @param instanceId HA 实例编号
     * @return 本次同步统计
     */
    DeviceSyncRespVO syncDevices(Long instanceId);

    PageResult<DeviceRespVO> getDevicePage(DevicePageReqVO reqVO);

    DeviceRespVO getDevice(Long id);

    /** 修改本地维护字段（产品/项目/房间/备注/显示名），HA 侧字段不在这里改 */
    void updateDevice(DeviceUpdateReqVO reqVO);

    /**
     * 回源刷新单个实体的状态快照
     *
     * @param instanceId HA 实例编号
     * @param entityId   HA 实体 ID
     */
    void refreshState(Long instanceId, String entityId);

    /**
     * 拉一台实例的全部实体状态，返回 {entityId -> state 原始字符串}，**不写库**
     *
     * 给「场景自动触发」和「告警扫描」用：这两个场景要的是「现在到底是不是 30 度」，
     * 而 iot_device.state 只是快照（HA 变了不会通知我们），拿旧值判断会一直不触发。
     *
     * 为什么返回整张 map 而不是按实体逐个查：
     *   一个实例几千个实体，逐个 GET /api/states/{entityId} 就是几千次 HTTP；
     *   一次拉全量再在内存里挑，是一台实例一次请求。定时任务按实例分组、每组只调一次。
     *
     * 内部复用同步用的 fetchStateList（同一个 URL、同一个超时、同一条 Accept-Encoding: identity 的坑），
     * 区别只是不落库、不做域白名单过滤。
     *
     * 不做实例授权校验：授权是「人」的维度，定时任务没有登录人。
     * 调用方只能是系统任务，或者已经做过权限校验的接口。
     *
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 实例不存在 / 没令牌 / 地址为空 / HA 不可达
     */
    Map<String, String> fetchStateSnapshot(Long instanceId);

    /** 批量关联到项目/房间 */
    void batchBind(DeviceBindReqVO reqVO);

    DeviceStatisticsRespVO getStatistics();

    /**
     * 控制单个设备（卡片上的开关/亮度/档位等）
     *
     * 和场景下发的区别：这里是「人点了一下」，要求即时反馈，
     * 所以执行完会回读一次状态，让卡片上的显示立刻更新。
     */
    cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlRespVO controlDevice(
            cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlReqVO reqVO);

    /**
     * 控制设备（可跳过实例授权）
     *
     * @param skipGrant true 时不做「当前用户对该实例有没有控制权」的校验。
     *                  只给分享页用 —— 那场景没有登录用户，授权由分享 token 承担。
     */
    cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlRespVO controlDevice(
            cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlReqVO reqVO,
            boolean skipGrant);

    // ==================== 供列表填充用 ====================

    Map<Long, String> getProductNameMap(Collection<Long> productIds);

    Map<Long, String> getProjectNameMap(Collection<Long> projectIds);

    Map<Long, String> getInstanceNameMap(Collection<Long> instanceIds);

    // ==================== 下拉选项 ====================

    /**
     * 设备下拉选项（给告警规则等选择器用）
     *
     * 只返回 id / friendlyName / entityId / domain / instanceId。
     * keyword 为空时返回前 limit 条，limit 上限 200 —— 库里有 1.2 万台设备，
     * 不设上限的下拉会把浏览器卡死。同样带实例级授权过滤。
     */
    List<cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceSimpleRespVO> getSimpleList(
            String keyword, Integer limit);
}
