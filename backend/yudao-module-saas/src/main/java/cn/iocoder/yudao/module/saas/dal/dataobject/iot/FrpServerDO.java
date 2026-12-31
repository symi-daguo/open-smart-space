/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * frp 服务端（frps）配置 DO
 *
 * 现场每台 HA 都跑一个 frpc，连到这里登记的服务端；
 * 服务端按 remote_port 把内网 HA 映射出来，我们访问的是 http://{server_addr}:{remote_port}。
 *
 * 为什么服务端要建表而不是写死在配置文件里：
 *   - 小客户一套 frps 就够，大客户/不同区域可能要各一套（多个区域分机器），
 *     换机器不该改代码重启；
 *   - 端口池按服务端划分（remote_port_start ~ remote_port_end），
 *     不同 frps 的同一端口互不影响，硬编码就没法表达这个隔离。
 *
 * auth_token 与实例的 access_token 同一个规矩：
 *   **明文落库**（frpc 必须拿到原文才能连上），但所有查询接口只返回掩码，
 *   见 FrpServiceImpl#toRespVO。别在这里做加密 —— 加密了生成配置时还得解密，
 *   多一层只会多一个出错的地方，真正的边界在「接口不返回明文」。
 */
@TableName("iot_frp_server")
@Data
@EqualsAndHashCode(callSuper = true)
public class FrpServerDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 服务端名，同租户内不可重复，如「示例 frps」 */
    private String name;

    /** 客户端要连的地址：公网 IP 或域名，**不带协议头**，如 frp.example.com */
    private String serverAddr;

    /** frps 的 bind_port，默认 7000 */
    private Integer serverPort;

    /** frps dashboard 端口，可选（填了才能人工去面板查隧道） */
    private Integer dashboardPort;

    /** 客户端与服务端必须一致的认证 token；接口只回掩码 */
    private String authToken;

    /** HTTP 类型隧道的 vhost 端口；本项目走 tcp 模式，可为空 */
    private Integer vhostHttpPort;

    /** 端口池起始（含） */
    private Integer remotePortStart;

    /** 端口池结束（含） */
    private Integer remotePortEnd;

    /** 1 启用 0 停用 —— 停用的服务端不允许再分配端口 */
    private Integer status;

    private String remark;

}
