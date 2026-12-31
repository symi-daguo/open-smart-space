/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpConfigReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceTestRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO;
import jakarta.validation.Valid;

import java.util.List;

public interface HaInstanceService {

    Long createInstance(@Valid HaInstanceSaveReqVO reqVO);

    /** 修改实例；accessToken 在这里被强制忽略，改令牌走 updateAccessToken */
    void updateInstance(@Valid HaInstanceSaveReqVO reqVO);

    void deleteInstance(Long id);

    /**
     * 强制删除实例：连带清掉它的镜像设备。
     *
     * 普通 {@link #deleteInstance} 在还有设备时会拒绝，防止误删。
     * 但设备没有单删入口（镜像删了下一次同步又回来），
     * 所以「同步过设备的实例」用普通方式永远删不掉 —— 需要这个方法。
     */
    void deleteInstanceForce(Long id);

    /** 详情，accessToken 为掩码 */
    HaInstanceRespVO getInstance(Long id);

    PageResult<HaInstanceRespVO> getInstancePage(HaInstancePageReqVO reqVO);

    /** 全部实例（精简，供设备表单下拉） */
    List<HaInstanceRespVO> getInstanceSimpleList();

    /** 只写令牌，不碰其它字段 */
    void updateAccessToken(Long id, String accessToken);

    /**
     * 连接测试：探活 → 回填版本 → 落库 status/last_heartbeat/last_error
     *
     * 连不上不抛异常，返回 success=false 的结果对象（异常会把落库回滚掉）。
     */
    HaInstanceTestRespVO testConnection(Long id);

    /** 批量连接测试，逐个落库 */
    List<HaInstanceTestRespVO> healthCheck();

    /** 生成 frpc 配置并存进 frp_config，返回体里带配置文本 */
    HaInstanceRespVO generateFrpConfig(Long id, @Valid FrpConfigReqVO reqVO);

    /** 校验存在并返回 DO（内部用，含真实令牌） */
    HaInstanceDO validateInstanceExists(Long id);

    /**
     * 取真实令牌，给设备模块调 HA 服务用
     *
     * 单独开一个方法而不是直接暴露 DO，是为了让「谁在用明文令牌」这件事可检索。
     */
    String getAccessToken(Long id);

}
