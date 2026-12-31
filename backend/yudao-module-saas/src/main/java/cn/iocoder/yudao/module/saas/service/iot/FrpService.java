/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpPortUsageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerSaveReqVO;

import java.util.List;

/**
 * frp 组网 Service
 *
 * 一条链路：注册服务端 → 给实例分配端口 → 生成客户端配置 → 现场装 frpc → 探活看隧道。
 * 每一步的坑写在实现类对应方法上。
 */
public interface FrpService {

    // ==================== 服务端管理 ====================

    Long createFrpServer(FrpServerSaveReqVO reqVO);

    void updateFrpServer(FrpServerSaveReqVO reqVO);

    /** 删除守卫：还有实例在用（frp_enabled=true）时拒绝 */
    void deleteFrpServer(Long id);

    FrpServerRespVO getFrpServer(Long id);

    PageResult<FrpServerRespVO> getFrpServerPage(FrpServerPageReqVO reqVO);

    List<FrpServerRespVO> getFrpServerList();

    /** 端口池使用情况：已用 / 总量 / 使用率 / 已用端口列表 */
    FrpPortUsageRespVO getPortUsage(Long serverId);

    /**
     * 在服务端的端口池里挑第一个空闲端口
     *
     * 刻意不用 MAX(remote_port)+1：删掉中间某个实例会留空洞，
     * MAX+1 一路往上爬，空洞永远补不回来，最后撞到区间上限就报「端口用尽」——
     * 明明池子里还有几百个空位。
     */
    Integer allocatePort(Long serverId);

    // ==================== 实例隧道 ====================

    /** 启用隧道：分配端口 + 回填 access_url，返回生成的客户端配置 */
    FrpConfigRespVO enableFrp(Long instanceId, Long serverId);

    /** 停用隧道：释放端口，access_url 退回内网地址 */
    void disableFrp(Long instanceId);

    /** 生成配置文本（不落库）。content 里有明文 token，调用方不要打日志 */
    FrpConfigRespVO getConfig(Long instanceId, String format);

    /** 探活 access_url，回填 frp_status / frp_last_seen */
    FrpOverviewRespVO.Tunnel refreshStatus(Long instanceId);

    /** 组网总览：按状态分组统计 + 逐条隧道明细 */
    FrpOverviewRespVO getOverview();

}
